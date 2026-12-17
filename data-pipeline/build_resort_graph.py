#!/usr/bin/env python3
"""
SkiER Data Pipeline — Build Val Thorens / Orelle Routing Graph & Map GeoJSON.

Fetches OpenStreetMap piste and aerialway data via Overpass API, enriches node
elevations using Open-Meteo / Open-Elevation DEM APIs (with graceful offline
fallback), enforces downhill piste & uphill lift directionality, inserts 35m
CONNECTOR edges via cKDTree / Haversine fallback, and exports:
  - val_thorens.geojson
  - val_thorens_graph.db
  - resort_status_sample.json
"""

from __future__ import annotations

import argparse
import heapq
import json
import math
import os
import shutil
import sqlite3
import sys
import time
from collections import defaultdict, deque
from pathlib import Path
from typing import Any, Dict, Iterable, List, Optional, Set, Tuple

import requests

try:
    import numpy as np
    from scipy.spatial import cKDTree

    HAS_SCIPY = True
except ImportError:
    HAS_SCIPY = False

# Val Thorens + Orelle bounding box (south, west, north, east)
BBOX = (45.22, 6.50, 45.35, 6.65)

OVERPASS_ENDPOINTS = [
    "https://overpass-api.de/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://overpass.private.coffee/api/interpreter",
]

OPEN_METEO_ELEVATION_URL = "https://api.open-meteo.com/v1/elevation"
OPEN_ELEVATION_URL = "https://api.open-elevation.com/api/v1/lookup"

CONNECTOR_MAX_DIST_M = 35.0
EARTH_RADIUS_M = 6371000.0

DIFFICULTY_NORMALIZE = {
    "novice": "novice",
    "easy": "easy",
    "intermediate": "intermediate",
    "advanced": "advanced",
    "expert": "expert",
    "freeride": "expert",
    "extreme": "expert",
}

PISTE_SPEED_MPS = {
    "novice": 5.5,
    "easy": 7.5,
    "intermediate": 9.5,
    "advanced": 11.0,
    "expert": 10.0,
}

LIFT_SPEED_MPS = {
    "cable_car": 6.5,
    "gondola": 5.5,
    "mixed_lift": 5.0,
    "chair_lift": 4.2,
    "drag_lift": 2.8,
    "t-bar": 2.8,
    "j-bar": 2.5,
    "platter": 2.8,
    "rope_tow": 2.0,
    "magic_carpet": 0.9,
}

CONNECTOR_SPEED_MPS = 1.2
CONNECTOR_OVERHEAD_S = 10.0
LIFT_BOARDING_OVERHEAD_S = 20.0


def haversine_m(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    """Great-circle distance between two WGS84 coordinates in meters."""
    phi1 = math.radians(lat1)
    phi2 = math.radians(lat2)
    dphi = math.radians(lat2 - lat1)
    dlam = math.radians(lon2 - lon1)
    a = (
        math.sin(dphi / 2.0) ** 2
        + math.cos(phi1) * math.cos(phi2) * math.sin(dlam / 2.0) ** 2
    )
    return 2.0 * EARTH_RADIUS_M * math.asin(min(1.0, math.sqrt(a)))


def polyline_length_m(coords: List[Tuple[float, float]]) -> float:
    """Total geodesic length in meters for a list of (lat, lon) points."""
    total = 0.0
    for i in range(len(coords) - 1):
        total += haversine_m(coords[i][0], coords[i][1], coords[i + 1][0], coords[i + 1][1])
    return total


def build_overpass_query(bbox: Tuple[float, float, float, float]) -> str:
    s, w, n, e = bbox
    bb = f"{s},{w},{n},{e}"
    return f"""
[out:json][timeout:120];
(
  way["piste:type"="downhill"]({bb});
  relation["piste:type"="downhill"]({bb});
  way["aerialway"]["aerialway"!="station"]["aerialway"!="pylon"]["aerialway"!="goods"]({bb});
  node["aerialway"="station"]({bb});
  node["natural"="peak"]({bb});
  node["amenity"~"^(restaurant|cafe|fast_food|toilets|shelter)$"]({bb});
  node["tourism"~"^(alpine_hut|viewpoint)$"]({bb});
);
(._;>;);
out body;
""".strip()


def fetch_overpass_data(
    bbox: Tuple[float, float, float, float],
    cache_path: Path,
    force_refresh: bool = False,
) -> Dict[str, Any]:
    if cache_path.exists() and not force_refresh:
        print(f"[overpass] Using cached OSM payload: {cache_path}")
        return json.loads(cache_path.read_text(encoding="utf-8"))

    query = build_overpass_query(bbox)
    headers = {
        "User-Agent": "SkiER-DataPipeline/1.0 (Offline Ski Navigation Prototype)",
        "Accept": "application/json",
    }

    last_err: Optional[Exception] = None
    for endpoint in OVERPASS_ENDPOINTS:
        for attempt in range(1, 3):
            try:
                print(f"[overpass] Querying {endpoint} (attempt {attempt})...")
                resp = requests.post(
                    endpoint,
                    data={"data": query},
                    headers=headers,
                    timeout=130,
                )
                resp.raise_for_status()
                data = resp.json()
                if "elements" not in data:
                    raise ValueError("Missing 'elements' in Overpass response")
                cache_path.parent.mkdir(parents=True, exist_ok=True)
                cache_path.write_text(json.dumps(data), encoding="utf-8")
                print(f"[overpass] Fetched {len(data['elements'])} elements -> {cache_path}")
                return data
            except Exception as exc:
                last_err = exc
                print(f"[overpass] Error from {endpoint}: {exc}")
                time.sleep(2 * attempt)

    raise RuntimeError(f"All Overpass endpoints failed. Last error: {last_err}")


def parse_float_ele(val: Optional[str]) -> Optional[float]:
    if not val:
        return None
    cleaned = str(val).strip().lower().replace("m", "").replace(",", ".").strip()
    try:
        return float(cleaned)
    except ValueError:
        return None


def enrich_elevations(
    node_coords: Dict[int, Tuple[float, float]],
    existing_ele: Dict[int, float],
    cache_path: Path,
    skip_api: bool = False,
) -> Dict[int, float]:
    """
    Enrich node elevations using Open-Meteo Elevation API (Copernicus DEM 30m)
    with fallback to Open-Elevation API and local cache. Falls back gracefully
    if offline.
    """
    cache: Dict[str, float] = {}
    if cache_path.exists():
        try:
            cache = json.loads(cache_path.read_text(encoding="utf-8"))
        except Exception:
            cache = {}

    result: Dict[int, float] = {}
    missing_ids: List[int] = []

    for nid, (lat, lon) in node_coords.items():
        if nid in existing_ele:
            result[nid] = existing_ele[nid]
            continue
        key = f"{lat:.5f},{lon:.5f}"
        if key in cache:
            result[nid] = float(cache[key])
        else:
            missing_ids.append(nid)

    if not missing_ids or skip_api:
        if missing_ids and skip_api:
            print(f"[elevation] Skipping API lookup for {len(missing_ids)} nodes (--offline).")
        else:
            print(f"[elevation] Resolved all {len(result)} node elevations from cache/OSM tags.")
        return result

    print(f"[elevation] Fetching DEM elevation for {len(missing_ids)} nodes...")
    batch_size = 100
    fetched = 0
    failed_batches = 0

    for i in range(0, len(missing_ids), batch_size):
        batch = missing_ids[i : i + batch_size]
        lats = [node_coords[nid][0] for nid in batch]
        lons = [node_coords[nid][1] for nid in batch]

        elevs: Optional[List[float]] = None

        # Primary: Open-Meteo Elevation API (with polite retry on 429)
        for attempt in range(3):
            try:
                resp = requests.get(
                    OPEN_METEO_ELEVATION_URL,
                    params={
                        "latitude": ",".join(f"{x:.6f}" for x in lats),
                        "longitude": ",".join(f"{x:.6f}" for x in lons),
                    },
                    timeout=20,
                )
                if resp.status_code == 200:
                    payload = resp.json()
                    if isinstance(payload.get("elevation"), list) and len(payload["elevation"]) == len(batch):
                        elevs = [float(v) for v in payload["elevation"]]
                        break
                elif resp.status_code == 429:
                    time.sleep(2.0 * (attempt + 1))
                    continue
                else:
                    break
            except Exception as exc:
                if i == 0 and attempt == 0:
                    print(f"[elevation] Open-Meteo warning: {exc}")
                time.sleep(1.0)

        # Fallback: Open-Elevation API
        if elevs is None:
            try:
                locs = [{"latitude": lat, "longitude": lon} for lat, lon in zip(lats, lons)]
                resp = requests.post(
                    OPEN_ELEVATION_URL,
                    json={"locations": locs},
                    timeout=25,
                )
                if resp.status_code == 200:
                    payload = resp.json()
                    results_list = payload.get("results", [])
                    if len(results_list) == len(batch):
                        elevs = [float(r["elevation"]) for r in results_list]
            except Exception as exc:
                if i == 0:
                    print(f"[elevation] Open-Elevation warning: {exc}")

        if elevs is not None:
            for nid, elev in zip(batch, elevs):
                lat, lon = node_coords[nid]
                key = f"{lat:.5f},{lon:.5f}"
                cache[key] = round(elev, 1)
                result[nid] = round(elev, 1)
                fetched += 1
        else:
            failed_batches += 1
            if failed_batches >= 3:
                print("[elevation] Elevation APIs unreachable; falling back gracefully to OSM order.")
                break

        # Gentle rate limiting to respect Open-Meteo free tier
        time.sleep(0.55)

    if fetched > 0:
        cache_path.parent.mkdir(parents=True, exist_ok=True)
        cache_path.write_text(json.dumps(cache), encoding="utf-8")
        print(f"[elevation] Enriched {fetched} nodes via DEM API (total resolved: {len(result)}/{len(node_coords)}).")

    return result


def normalize_difficulty(raw: Optional[str]) -> Optional[str]:
    if not raw:
        return None
    low = raw.strip().lower()
    if low in DIFFICULTY_NORMALIZE:
        return DIFFICULTY_NORMALIZE[low]
    for k, v in DIFFICULTY_NORMALIZE.items():
        if k in low:
            return v
    return None


def project_to_meters(lat: float, lon: float, ref_lat: float, ref_lon: float) -> Tuple[float, float]:
    """Local equirectangular projection in meters relative to reference point."""
    x = math.radians(lon - ref_lon) * EARTH_RADIUS_M * math.cos(math.radians(ref_lat))
    y = math.radians(lat - ref_lat) * EARTH_RADIUS_M
    return x, y


def find_close_pairs(
    node_ids: List[int],
    node_coords: Dict[int, Tuple[float, float]],
    max_dist_m: float,
) -> List[Tuple[int, int, float]]:
    """
    Return all unordered pairs (u, v, dist_m) with dist_m <= max_dist_m
    using scipy cKDTree if available, otherwise grid-bucketed Haversine fallback.
    """
    if len(node_ids) < 2:
        return []

    ref_lat = sum(node_coords[nid][0] for nid in node_ids) / len(node_ids)
    ref_lon = sum(node_coords[nid][1] for nid in node_ids) / len(node_ids)

    pairs: List[Tuple[int, int, float]] = []

    if HAS_SCIPY:
        pts = np.array(
            [project_to_meters(node_coords[nid][0], node_coords[nid][1], ref_lat, ref_lon) for nid in node_ids],
            dtype=np.float64,
        )
        tree = cKDTree(pts)
        # Slightly generous radius in planar projection, then exact Haversine check
        for i, j in tree.query_pairs(r=max_dist_m * 1.05):
            u, v = node_ids[i], node_ids[j]
            d = haversine_m(node_coords[u][0], node_coords[u][1], node_coords[v][0], node_coords[v][1])
            if d <= max_dist_m:
                pairs.append((u, v, d))
    else:
        # Spatial grid bucket fallback (cell size = max_dist_m)
        buckets: Dict[Tuple[int, int], List[int]] = defaultdict(list)
        xy_map: Dict[int, Tuple[float, float]] = {}
        for nid in node_ids:
            x, y = project_to_meters(node_coords[nid][0], node_coords[nid][1], ref_lat, ref_lon)
            xy_map[nid] = (x, y)
            cx = int(math.floor(x / max_dist_m))
            cy = int(math.floor(y / max_dist_m))
            buckets[(cx, cy)].append(nid)

        seen: Set[Tuple[int, int]] = set()
        for (cx, cy), nids in buckets.items():
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    nbrs = buckets.get((cx + dx, cy + dy))
                    if not nbrs:
                        continue
                    for u in nids:
                        for v in nbrs:
                            if u >= v:
                                continue
                            if (u, v) in seen:
                                continue
                            seen.add((u, v))
                            d = haversine_m(
                                node_coords[u][0],
                                node_coords[u][1],
                                node_coords[v][0],
                                node_coords[v][1],
                            )
                            if d <= max_dist_m:
                                pairs.append((u, v, d))

    return pairs


def build_graph_and_export(
    osm_data: Dict[str, Any],
    output_dir: Path,
    skip_elevation_api: bool = False,
) -> Dict[str, Any]:
    elements = osm_data.get("elements", [])

    osm_nodes: Dict[int, Tuple[float, float]] = {}
    osm_node_tags: Dict[int, Dict[str, str]] = {}
    osm_ways: Dict[int, Dict[str, Any]] = {}
    osm_relations: List[Dict[str, Any]] = []

    for el in elements:
        etype = el.get("type")
        if etype == "node":
            osm_nodes[el["id"]] = (float(el["lat"]), float(el["lon"]))
            if "tags" in el:
                osm_node_tags[el["id"]] = el["tags"]
        elif etype == "way":
            osm_ways[el["id"]] = el
        elif etype == "relation":
            osm_relations.append(el)

    # Propagate relation piste metadata (name, ref, piste:difficulty) onto member ways
    rel_tags_by_way: Dict[int, Dict[str, str]] = {}
    for rel in osm_relations:
        rtags = rel.get("tags", {})
        if rtags.get("piste:type") != "downhill":
            continue
        for member in rel.get("members", []):
            if member.get("type") == "way":
                wid = member["ref"]
                merged = rel_tags_by_way.setdefault(wid, {})
                for key in ("name", "piste:name", "piste:difficulty", "ref"):
                    if key in rtags and key not in merged:
                        merged[key] = rtags[key]

    # Collect valid piste & lift ways
    # Each entry: dict(osm_id, edge_type, name, difficulty, lift_type, node_ids, tags)
    features: List[Dict[str, Any]] = []
    station_node_ids: Set[int] = {
        nid for nid, tags in osm_node_tags.items() if tags.get("aerialway") == "station"
    }

    for wid, way in osm_ways.items():
        raw_nodes = [nid for nid in way.get("nodes", []) if nid in osm_nodes]
        if len(raw_nodes) < 2:
            continue

        tags = dict(rel_tags_by_way.get(wid, {}))
        tags.update(way.get("tags", {}))

        aerialway = tags.get("aerialway")
        piste_type = tags.get("piste:type")

        is_lift = aerialway is not None and aerialway not in ("station", "pylon", "goods", "zip_line")
        is_piste = piste_type == "downhill" and not is_lift

        if not is_lift and not is_piste:
            continue

        # Skip closed area polygons (e.g. area=yes) unless explicitly a linear track
        if tags.get("area") == "yes" and raw_nodes[0] == raw_nodes[-1]:
            continue

        if is_lift:
            name = (
                tags.get("name")
                or tags.get("ref")
                or f"Lift {wid}"
            ).strip()
            features.append(
                {
                    "osm_id": wid,
                    "edge_type": "LIFT",
                    "name": name,
                    "difficulty": None,
                    "lift_type": aerialway,
                    "node_ids": raw_nodes,
                    "tags": tags,
                }
            )
        else:
            name = (
                tags.get("name")
                or tags.get("piste:name")
                or tags.get("ref")
                or f"Piste {wid}"
            ).strip()
            difficulty = normalize_difficulty(tags.get("piste:difficulty")) or "intermediate"
            features.append(
                {
                    "osm_id": wid,
                    "edge_type": "PISTE",
                    "name": name,
                    "difficulty": difficulty,
                    "lift_type": None,
                    "node_ids": raw_nodes,
                    "tags": tags,
                }
            )

    print(
        f"[parse] Found {sum(1 for f in features if f['edge_type'] == 'PISTE')} piste ways, "
        f"{sum(1 for f in features if f['edge_type'] == 'LIFT')} lift ways, "
        f"{len(station_node_ids)} aerialway station nodes."
    )

    # Identify junction / anchor nodes so edges split at intersections AND near-endpoint snap points.
    # 1. Way usage count for every OSM node
    node_way_count: Dict[int, int] = defaultdict(int)
    endpoint_nodes: Set[int] = set()
    all_way_node_ids: Set[int] = set()
    node_to_ways: Dict[int, Set[int]] = defaultdict(set)

    for feat in features:
        nids = feat["node_ids"]
        wid = feat["osm_id"]
        endpoint_nodes.add(nids[0])
        endpoint_nodes.add(nids[-1])
        for nid in set(nids):
            node_way_count[nid] += 1
            all_way_node_ids.add(nid)
            node_to_ways[nid].add(wid)

    # Include station nodes as snapping targets too
    snap_targets = set(endpoint_nodes) | (station_node_ids & set(osm_nodes.keys()))

    # Find all OSM nodes on ways that lie within CONNECTOR_MAX_DIST_M of any endpoint/station
    # from a *different* way so mid-piste joins near lift exits become graph nodes!
    relevant_nodes = sorted(all_way_node_ids | snap_targets)
    proximity_anchors: Set[int] = set()
    close_all = find_close_pairs(relevant_nodes, osm_nodes, CONNECTOR_MAX_DIST_M)
    for u, v, _dist in close_all:
        # Only promote a mid-way node if the other node is an endpoint/station on a different way
        u_ways = node_to_ways.get(u, set())
        v_ways = node_to_ways.get(v, set())
        if u in snap_targets and (not u_ways or not (u_ways & v_ways)):
            proximity_anchors.add(u)
            proximity_anchors.add(v)
        elif v in snap_targets and (not v_ways or not (u_ways & v_ways)):
            proximity_anchors.add(u)
            proximity_anchors.add(v)

    anchor_nodes: Set[int] = set(endpoint_nodes) | proximity_anchors
    for nid, cnt in node_way_count.items():
        if cnt >= 2:
            anchor_nodes.add(nid)

    # Keep only anchor nodes that actually belong to a piste or lift way
    graph_node_ids: Set[int] = anchor_nodes & all_way_node_ids
    print(
        f"[topology] Contracted {len(all_way_node_ids)} raw OSM way nodes -> "
        f"{len(graph_node_ids)} topological graph nodes."
    )

    # Enrich elevations for all graph nodes
    existing_ele: Dict[int, float] = {}
    for nid in graph_node_ids:
        ele = parse_float_ele(osm_node_tags.get(nid, {}).get("ele"))
        if ele is not None:
            existing_ele[nid] = ele

    graph_node_coords = {nid: osm_nodes[nid] for nid in graph_node_ids}
    elev_cache_path = output_dir / ".cache" / "elevation_cache.json"
    node_ele = enrich_elevations(
        graph_node_coords,
        existing_ele,
        elev_cache_path,
        skip_api=skip_elevation_api,
    )

    # Enforce directionality on each way:
    # - LIFT: one-way uphill (ele_end >= ele_start)
    # - PISTE: one-way downhill (ele_end <= ele_start)
    reversed_lifts = 0
    reversed_pistes = 0

    for feat in features:
        nids = feat["node_ids"]
        start_ele = node_ele.get(nids[0])
        end_ele = node_ele.get(nids[-1])

        if start_ele is not None and end_ele is not None:
            if feat["edge_type"] == "LIFT":
                # Reverse only if clearly drawn downhill (> 5m drop overall)
                if end_ele < start_ele - 5.0:
                    feat["node_ids"] = list(reversed(nids))
                    reversed_lifts += 1
            elif feat["edge_type"] == "PISTE":
                # Reverse if clearly drawn uphill (> 3m climb overall)
                if end_ele > start_ele + 3.0:
                    feat["node_ids"] = list(reversed(nids))
                    reversed_pistes += 1

    print(
        f"[direction] Orientation check complete: reversed {reversed_lifts} lifts (uphill), "
        f"{reversed_pistes} pistes (downhill)."
    )

    # Split each way at anchor nodes into directed graph edges
    nav_edges: List[Dict[str, Any]] = []
    direct_pairs: Set[Tuple[int, int]] = set()
    geojson_features: List[Dict[str, Any]] = []

    for feat in features:
        nids = feat["node_ids"]
        etype = feat["edge_type"]
        name = feat["name"]
        difficulty = feat["difficulty"]
        lift_type = feat["lift_type"]
        wid = feat["osm_id"]

        # Full way GeoJSON feature (clean rendering in MapLibre)
        way_latlon = [osm_nodes[nid] for nid in nids]
        way_length_m = round(polyline_length_m(way_latlon), 1)
        way_lonlat = [[round(lon, 6), round(lat, 6)] for (lat, lon) in way_latlon]

        geojson_features.append(
            {
                "type": "Feature",
                "properties": {
                    "osm_id": wid,
                    "edge_type": etype,
                    "name": name,
                    "difficulty": difficulty or "",
                    "lift_type": lift_type or "",
                    "length_m": way_length_m,
                },
                "geometry": {
                    "type": "LineString",
                    "coordinates": way_lonlat,
                },
            }
        )

        # Split into routing edges between consecutive anchor nodes
        split_indices = [idx for idx, nid in enumerate(nids) if nid in graph_node_ids]
        if split_indices[0] != 0:
            split_indices.insert(0, 0)
        if split_indices[-1] != len(nids) - 1:
            split_indices.append(len(nids) - 1)

        for seg_idx in range(len(split_indices) - 1):
            i0 = split_indices[seg_idx]
            i1 = split_indices[seg_idx + 1]
            seg_nids = nids[i0 : i1 + 1]
            u, v = seg_nids[0], seg_nids[-1]
            if u == v:
                continue

            seg_latlon = [osm_nodes[nid] for nid in seg_nids]
            seg_len = round(polyline_length_m(seg_latlon), 2)
            if seg_len < 0.5:
                continue

            u_ele = node_ele.get(u)
            v_ele = node_ele.get(v)
            ele_delta = round(v_ele - u_ele, 1) if (u_ele is not None and v_ele is not None) else 0.0

            if etype == "LIFT":
                speed = LIFT_SPEED_MPS.get(lift_type or "", 3.5)
                overhead = LIFT_BOARDING_OVERHEAD_S if seg_idx == 0 else 0.0
                est_time = round(seg_len / speed + overhead, 1)
            else:
                speed = PISTE_SPEED_MPS.get(difficulty or "", 8.0)
                est_time = round(seg_len / speed, 1)

            geom_lonlat = [[round(lon, 6), round(lat, 6)] for (lat, lon) in seg_latlon]

            nav_edges.append(
                {
                    "from_node": u,
                    "to_node": v,
                    "edge_type": etype,
                    "name": name,
                    "difficulty": difficulty,
                    "lift_type": lift_type,
                    "length_m": seg_len,
                    "ele_delta_m": ele_delta,
                    "est_time_s": est_time,
                    "geometry_json": json.dumps(geom_lonlat, separators=(",", ":")),
                }
            )
            direct_pairs.add((min(u, v), max(u, v)))

    # Insert synthetic bidirectional CONNECTOR edges between any two graph nodes
    # within 35 meters that aren't already directly connected by a PISTE/LIFT edge.
    sorted_graph_nodes = sorted(graph_node_ids)
    close_graph_pairs = find_close_pairs(sorted_graph_nodes, graph_node_coords, CONNECTOR_MAX_DIST_M)

    connector_count = 0
    for u, v, dist_m in close_graph_pairs:
        if (min(u, v), max(u, v)) in direct_pairs:
            continue
        u_lat, u_lon = graph_node_coords[u]
        v_lat, v_lon = graph_node_coords[v]
        u_ele = node_ele.get(u)
        v_ele = node_ele.get(v)
        delta_uv = round(v_ele - u_ele, 1) if (u_ele is not None and v_ele is not None) else 0.0
        est_time = round(dist_m / CONNECTOR_SPEED_MPS + CONNECTOR_OVERHEAD_S, 1)

        geom_uv = [[round(u_lon, 6), round(u_lat, 6)], [round(v_lon, 6), round(v_lat, 6)]]
        geom_vu = [[round(v_lon, 6), round(v_lat, 6)], [round(u_lon, 6), round(u_lat, 6)]]

        nav_edges.append(
            {
                "from_node": u,
                "to_node": v,
                "edge_type": "CONNECTOR",
                "name": "Connector",
                "difficulty": None,
                "lift_type": None,
                "length_m": round(dist_m, 2),
                "ele_delta_m": delta_uv,
                "est_time_s": est_time,
                "geometry_json": json.dumps(geom_uv, separators=(",", ":")),
            }
        )
        nav_edges.append(
            {
                "from_node": v,
                "to_node": u,
                "edge_type": "CONNECTOR",
                "name": "Connector",
                "difficulty": None,
                "lift_type": None,
                "length_m": round(dist_m, 2),
                "ele_delta_m": -delta_uv,
                "est_time_s": est_time,
                "geometry_json": json.dumps(geom_vu, separators=(",", ":")),
            }
        )
        connector_count += 2

    print(
        f"[connectors] Inserted {connector_count} directed CONNECTOR edges "
        f"({connector_count // 2} pairs within {CONNECTOR_MAX_DIST_M:.0f}m)."
    )

    # Add alpine Point features (lift stations, peaks, mountain restaurants/chalets/POIs)
    poi_count = 0
    seen_poi_keys: Set[Tuple[str, str]] = set()
    for nid, tags in osm_node_tags.items():
        if nid not in osm_nodes:
            continue
        lat, lon = osm_nodes[nid]
        ele = parse_float_ele(tags.get("ele")) or node_ele.get(nid)

        edge_type: Optional[str] = None
        poi_type = ""
        name = (tags.get("name") or "").strip()

        if tags.get("natural") == "peak" and name:
            edge_type = "PEAK"
            poi_type = "peak"
        elif tags.get("aerialway") == "station" and name:
            edge_type = "STATION"
            poi_type = "station"
        elif tags.get("amenity") in ("restaurant", "cafe", "fast_food", "toilets", "shelter"):
            if name or tags.get("amenity") in ("toilets", "shelter"):
                edge_type = "AMENITY"
                poi_type = tags["amenity"]
                if not name:
                    name = poi_type.replace("_", " ").title()
        elif tags.get("tourism") in ("alpine_hut", "viewpoint") and name:
            edge_type = "AMENITY"
            poi_type = tags["tourism"]

        if edge_type is None:
            continue

        dedup_key = (edge_type, f"{name.lower()}@{lat:.3f},{lon:.3f}")
        if dedup_key in seen_poi_keys:
            continue
        seen_poi_keys.add(dedup_key)

        label = f"{name} ({int(round(ele))}m)" if (edge_type in ("PEAK", "STATION") and ele is not None) else name

        geojson_features.append(
            {
                "type": "Feature",
                "properties": {
                    "osm_id": nid,
                    "edge_type": edge_type,
                    "name": name,
                    "label": label,
                    "difficulty": "",
                    "lift_type": "",
                    "length_m": 0.0,
                    "ele_m": round(ele, 1) if ele is not None else None,
                    "poi_type": poi_type,
                },
                "geometry": {
                    "type": "Point",
                    "coordinates": [round(lon, 6), round(lat, 6)],
                },
            }
        )
        poi_count += 1

    print(f"[poi] Added {poi_count} alpine Point features (peaks, lift stations, chalets/amenities).")

    # Export val_thorens.geojson
    output_dir.mkdir(parents=True, exist_ok=True)
    geojson_path = output_dir / "val_thorens.geojson"
    geojson_obj = {
        "type": "FeatureCollection",
        "name": "val_thorens_orelle",
        "bbox": [BBOX[1], BBOX[0], BBOX[3], BBOX[2]],
        "features": geojson_features,
    }
    geojson_path.write_text(json.dumps(geojson_obj, separators=(",", ":")), encoding="utf-8")
    print(f"[export] Wrote {len(geojson_features)} GeoJSON features -> {geojson_path}")

    # Export val_thorens_graph.db
    db_path = output_dir / "val_thorens_graph.db"
    if db_path.exists():
        db_path.unlink()

    conn = sqlite3.connect(str(db_path))
    cur = conn.cursor()
    cur.executescript(
        """
        PRAGMA journal_mode=OFF;
        PRAGMA synchronous=OFF;

        CREATE TABLE nav_nodes (
            id INTEGER PRIMARY KEY,
            lat REAL NOT NULL,
            lon REAL NOT NULL,
            ele REAL
        );

        CREATE TABLE nav_edges (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            from_node INTEGER NOT NULL,
            to_node INTEGER NOT NULL,
            edge_type TEXT NOT NULL,
            name TEXT,
            difficulty TEXT,
            lift_type TEXT,
            length_m REAL NOT NULL,
            ele_delta_m REAL,
            est_time_s REAL NOT NULL,
            geometry_json TEXT NOT NULL,
            FOREIGN KEY (from_node) REFERENCES nav_nodes(id),
            FOREIGN KEY (to_node) REFERENCES nav_nodes(id)
        );

        CREATE INDEX idx_nav_edges_from ON nav_edges(from_node);
        CREATE INDEX idx_nav_edges_to ON nav_edges(to_node);
        CREATE INDEX idx_nav_edges_type ON nav_edges(edge_type);
        CREATE INDEX idx_nav_edges_name ON nav_edges(name);
        """
    )

    cur.executemany(
        "INSERT INTO nav_nodes (id, lat, lon, ele) VALUES (?, ?, ?, ?)",
        [
            (nid, graph_node_coords[nid][0], graph_node_coords[nid][1], node_ele.get(nid))
            for nid in sorted_graph_nodes
        ],
    )

    cur.executemany(
        """
        INSERT INTO nav_edges (
            from_node, to_node, edge_type, name, difficulty,
            lift_type, length_m, ele_delta_m, est_time_s, geometry_json
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        [
            (
                e["from_node"],
                e["to_node"],
                e["edge_type"],
                e["name"],
                e["difficulty"],
                e["lift_type"],
                e["length_m"],
                e["ele_delta_m"],
                e["est_time_s"],
                e["geometry_json"],
            )
            for e in nav_edges
        ],
    )

    conn.commit()
    cur.execute("VACUUM")
    conn.close()
    print(
        f"[export] Wrote SQLite graph ({len(sorted_graph_nodes)} nodes, {len(nav_edges)} edges) "
        f"-> {db_path} ({db_path.stat().st_size / 1024:.1f} KB)"
    )

    # Export resort_status_sample.json using real discovered lift & piste names
    status_path = output_dir / "resort_status_sample.json"
    export_sample_status(features, status_path)

    return {
        "nodes": len(sorted_graph_nodes),
        "edges": len(nav_edges),
        "piste_edges": sum(1 for e in nav_edges if e["edge_type"] == "PISTE"),
        "lift_edges": sum(1 for e in nav_edges if e["edge_type"] == "LIFT"),
        "connector_edges": connector_count,
        "geojson_path": str(geojson_path),
        "db_path": str(db_path),
        "status_path": str(status_path),
    }


def export_sample_status(features: List[Dict[str, Any]], status_path: Path) -> None:
    """
    Create a realistic live status override sample JSON keyed by lift/piste name
    so the app can immediately prototype OPEN/CLOSED filtering and hours.
    """
    unique_lifts: Dict[str, Dict[str, Any]] = {}
    unique_pistes: Dict[str, Dict[str, Any]] = {}

    for feat in features:
        name = feat["name"]
        if feat["edge_type"] == "LIFT" and name not in unique_lifts:
            unique_lifts[name] = feat
        elif feat["edge_type"] == "PISTE" and name not in unique_pistes:
            unique_pistes[name] = feat

    # Pick a couple of high-altitude / challenging items to simulate realistic weather closures
    simulated_closed_keywords = ("cime caron", "boismint", "combe de caron", "col")

    lifts_out = []
    closed_lift_assigned = 0
    for name in sorted(unique_lifts.keys()):
        feat = unique_lifts[name]
        low = name.lower()
        is_closed = False
        reason = None
        if any(k in low for k in ("boismint", "glacier")) and closed_lift_assigned < 2:
            is_closed = True
            reason = "High wind at summit"
            closed_lift_assigned += 1

        lifts_out.append(
            {
                "name": name,
                "osm_id": feat["osm_id"],
                "lift_type": feat["lift_type"],
                "status": "CLOSED" if is_closed else "OPEN",
                "opening_hours": "09:00-16:45",
                "note": reason or "Normal operations",
            }
        )

    pistes_out = []
    closed_piste_assigned = 0
    for name in sorted(unique_pistes.keys()):
        feat = unique_pistes[name]
        low = name.lower()
        is_closed = False
        reason = None
        if (
            feat["difficulty"] in ("advanced", "expert")
            and any(k in low for k in simulated_closed_keywords)
            and closed_piste_assigned < 3
        ):
            is_closed = True
            reason = "Avalanche control"
            closed_piste_assigned += 1

        pistes_out.append(
            {
                "name": name,
                "osm_id": feat["osm_id"],
                "difficulty": feat["difficulty"],
                "status": "CLOSED" if is_closed else "OPEN",
                "opening_hours": "09:00-16:45",
                "groomed": feat["difficulty"] in ("novice", "easy", "intermediate"),
                "note": reason or "Groomed overnight",
            }
        )

    payload = {
        "resort_id": "val_thorens_orelle",
        "resort_name": "Val Thorens / Orelle (Les 3 Vallées)",
        "updated_at_iso": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        "source": "sample_override",
        "lifts": lifts_out,
        "pistes": pistes_out,
    }
    status_path.write_text(json.dumps(payload, indent=2, ensure_ascii=False), encoding="utf-8")
    print(
        f"[export] Wrote sample resort status ({len(lifts_out)} lifts, {len(pistes_out)} pistes) "
        f"-> {status_path}"
    )


def verify_graph(db_path: Path) -> None:
    """Inspect node/edge counts, connected components, and run a sample Dijkstra route."""
    conn = sqlite3.connect(str(db_path))
    cur = conn.cursor()

    nodes: Dict[int, Tuple[float, float, Optional[float]]] = {}
    for nid, lat, lon, ele in cur.execute("SELECT id, lat, lon, ele FROM nav_nodes"):
        nodes[nid] = (lat, lon, ele)

    adj: Dict[int, List[Dict[str, Any]]] = defaultdict(list)
    undirected: Dict[int, Set[int]] = defaultdict(set)
    edge_counts: Dict[str, int] = defaultdict(int)
    named_edges: Dict[str, List[Dict[str, Any]]] = defaultdict(list)

    for row in cur.execute(
        "SELECT id, from_node, to_node, edge_type, name, difficulty, lift_type, length_m, ele_delta_m, est_time_s "
        "FROM nav_edges"
    ):
        e = {
            "id": row[0],
            "from_node": row[1],
            "to_node": row[2],
            "edge_type": row[3],
            "name": row[4],
            "difficulty": row[5],
            "lift_type": row[6],
            "length_m": row[7],
            "ele_delta_m": row[8],
            "est_time_s": row[9],
        }
        adj[e["from_node"]].append(e)
        undirected[e["from_node"]].add(e["to_node"])
        undirected[e["to_node"]].add(e["from_node"])
        edge_counts[e["edge_type"]] += 1
        if e["name"]:
            named_edges[e["name"].lower()].append(e)

    conn.close()

    # Weakly connected components
    visited: Set[int] = set()
    wcc_sizes: List[int] = []
    for nid in nodes:
        if nid in visited:
            continue
        q = deque([nid])
        visited.add(nid)
        size = 0
        while q:
            u = q.popleft()
            size += 1
            for v in undirected[u]:
                if v not in visited:
                    visited.add(v)
                    q.append(v)
        wcc_sizes.append(size)
    wcc_sizes.sort(reverse=True)

    print("\n=== Graph Verification Report ===")
    print(f"Total nodes: {len(nodes)}")
    print(f"Total directed edges: {sum(edge_counts.values())} -> {dict(edge_counts)}")
    print(
        f"Weakly connected components: {len(wcc_sizes)} "
        f"(largest: {wcc_sizes[0]} nodes = {100.0 * wcc_sizes[0] / max(1, len(nodes)):.1f}%, "
        f"top 5: {wcc_sizes[:5]})"
    )

    def dijkstra(start: int, goal: int) -> Optional[Tuple[float, List[Dict[str, Any]]]]:
        pq: List[Tuple[float, int]] = [(0.0, start)]
        dist: Dict[int, float] = {start: 0.0}
        prev: Dict[int, Tuple[int, Dict[str, Any]]] = {}

        while pq:
            d, u = heapq.heappop(pq)
            if d > dist.get(u, float("inf")):
                continue
            if u == goal:
                path = []
                cur_n = goal
                while cur_n in prev:
                    p_n, edge = prev[cur_n]
                    path.append(edge)
                    cur_n = p_n
                path.reverse()
                return d, path
            for e in adj[u]:
                v = e["to_node"]
                nd = d + e["est_time_s"]
                if nd < dist.get(v, float("inf")):
                    dist[v] = nd
                    prev[v] = (u, e)
                    heapq.heappush(pq, (nd, v))
        return None

    def find_node_by_name_substring(substr: str, prefer_type: Optional[str] = None, end: str = "from") -> Optional[Tuple[int, str]]:
        substr_l = substr.lower()
        for ename, elist in sorted(named_edges.items()):
            if substr_l in ename:
                candidates = [e for e in elist if prefer_type is None or e["edge_type"] == prefer_type]
                if not candidates:
                    continue
                chosen = candidates[0] if end == "from" else candidates[-1]
                nid = chosen["from_node"] if end == "from" else chosen["to_node"]
                return nid, f"{chosen['name']} ({chosen['edge_type']})"
        return None

    # Test routing between well-known Val Thorens / Orelle landmarks
    test_pairs = [
        ("plein sud", "LIFT", "from", "cime caron", "LIFT", "to"),
        ("funitel de péclet", "LIFT", "from", "plein sud", "LIFT", "from"),
        ("cascades", "LIFT", "from", "moutière", "LIFT", "to"),
    ]

    routed_any = False
    for s_kw, s_type, s_end, g_kw, g_type, g_end in test_pairs:
        s_hit = find_node_by_name_substring(s_kw, s_type, s_end)
        g_hit = find_node_by_name_substring(g_kw, g_type, g_end)
        if not s_hit or not g_hit:
            continue
        res = dijkstra(s_hit[0], g_hit[0])
        if res:
            routed_any = True
            total_s, path = res
            total_m = sum(e["length_m"] for e in path)
            steps: List[str] = []
            for e in path:
                label = f"{e['edge_type']}:{e['name']}"
                if not steps or steps[-1] != label:
                    steps.append(label)
            print(f"\nRoute [{s_hit[1]}] -> [{g_hit[1]}]:")
            print(f"  Duration: {total_s / 60.0:.1f} min | Distance: {total_m:.0f} m | Edges: {len(path)}")
            print(f"  Sequence: {' -> '.join(steps)}")
        else:
            print(f"\nRoute [{s_hit[1]}] -> [{g_hit[1]}]: NO DIRECTED PATH FOUND")

    if not routed_any:
        print("\n[warn] Landmark keywords did not all match; listing first 15 lifts for inspection:")
        lifts = sorted({e["name"] for elist in named_edges.values() for e in elist if e["edge_type"] == "LIFT"})
        for l in lifts[:15]:
            print(f"  - {l}")


def main() -> int:
    parser = argparse.ArgumentParser(description="Build Val Thorens / Orelle ski routing graph.")
    parser.add_argument(
        "--output-dir",
        type=Path,
        default=Path(__file__).resolve().parent / "output",
        help="Directory to write GeoJSON, SQLite DB, and sample status JSON.",
    )
    parser.add_argument(
        "--copy-to-android-assets",
        action="store_true",
        help="Also copy generated artifacts into ../android-app/app/src/main/assets/",
    )
    parser.add_argument(
        "--refresh",
        action="store_true",
        help="Force fresh Overpass API fetch instead of using cache.",
    )
    parser.add_argument(
        "--offline-elevation",
        action="store_true",
        help="Skip online DEM elevation API calls.",
    )
    parser.add_argument(
        "--verify",
        action="store_true",
        help="Run connectivity and sample routing verification after building.",
    )
    args = parser.parse_args()

    cache_path = args.output_dir / ".cache" / "overpass_val_thorens.json"
    osm_data = fetch_overpass_data(BBOX, cache_path, force_refresh=args.refresh)
    stats = build_graph_and_export(
        osm_data,
        args.output_dir,
        skip_elevation_api=args.offline_elevation,
    )

    if args.copy_to_android_assets:
        repo_root = Path(__file__).resolve().parent.parent
        assets_dir = repo_root / "android-app" / "app" / "src" / "main" / "assets"
        assets_dir.mkdir(parents=True, exist_ok=True)
        for key in ("geojson_path", "db_path", "status_path"):
            src = Path(stats[key])
            dst = assets_dir / src.name
            shutil.copy2(src, dst)
            print(f"[assets] Copied {src.name} -> {dst}")

    if args.verify:
        verify_graph(Path(stats["db_path"]))

    return 0


if __name__ == "__main__":
    sys.exit(main())
