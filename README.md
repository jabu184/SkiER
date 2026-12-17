# SkiER — Offline Ski Tracking & Turn-by-Turn Mountain Navigation

Native **Android** + **Wear OS 6** ski tracking, live resort status, and offline turn-by-turn navigation monorepo, prototyped on **Val Thorens / Orelle (Les 3 Vallées, France)**.

## Repository Structure

```text
SkiER/
├── data-pipeline/                 # Python OSM Overpass + DEM enrichment + SQLite/GeoJSON builder
│   ├── build_resort_graph.py
│   ├── requirements.txt
│   └── output/
│       ├── val_thorens.geojson
│       ├── val_thorens_graph.db
│       └── resort_status_sample.json
├── android-app/                   # Native Kotlin + Jetpack Compose phone app (:android-app:app)
│   └── app/
│       └── src/main/
│           ├── assets/            # Bundled GeoJSON, SQLite routing graph, and status sample
│           └── java/com/skier/app/
│               ├── data/db/       # Room entities, DAO, and offline tracking database
│               ├── routing/       # SQLite graph loader, A* router, cue generator, status repo
│               ├── tracking/      # Foreground TrackingService, barometer filter, state machine
│               ├── ui/            # MapScreen (MapLibre Native), ResortStatusScreen, Sessions
│               └── wear/          # Wearable Data Layer publisher + watch command listener
├── wear-app/                      # Native Kotlin + Compose for Wear OS 6 companion (:wear-app:app)
│   └── app/
│       └── src/main/java/com/skier/app/wear/
│           ├── sync/              # Data Layer telemetry/cue listener, haptics, command client
│           └── ui/                # High-contrast glove-friendly WearTelemetryScreen
├── gradle/
│   ├── libs.versions.toml         # Shared Gradle version catalog
│   └── wrapper/gradle-wrapper.properties
├── build.gradle.kts
└── settings.gradle.kts
```

## 1. Data Pipeline (`/data-pipeline/`)

Rebuild the Val Thorens / Orelle map and routing graph from OpenStreetMap + Copernicus 30m DEM:

```bash
pip install -r data-pipeline/requirements.txt
python data-pipeline/build_resort_graph.py --verify --copy-to-android-assets
```

Optional flags:
- `--refresh` — bypass `.cache/overpass_val_thorens.json` and query Overpass API fresh.
- `--offline-elevation` — skip online DEM requests and fall back to OSM way order.

### Verified Val Thorens / Orelle Graph Snapshot
- **Bounding box:** `45.22, 6.50, 45.35, 6.65`
- **GeoJSON features:** 592 (525 downhill piste ways + 67 lift ways)
- **Routing graph (`val_thorens_graph.db`):** 1,346 nodes (100% DEM elevation enriched) and 5,807 directed edges (`131 LIFT`, `1,524 PISTE`, `4,152 CONNECTOR` within 35m)
- **Connectivity:** 99.4% of nodes (1,338 / 1,346) in the primary connected component

## 2. Cloud Build via GitHub Actions (Zero Local Disk Needed)

A GitHub Actions workflow is included at `.github/workflows/build-apks.yml`. Pushing to `main` (or triggering manually via **Actions → Build Android & Wear OS APKs → Run workflow**) will:
1. Verify `val_thorens.geojson`, `val_thorens_graph.db`, and `resort_status_sample.json`.
2. Compile both `:android-app:app` and `:wear-app:app` with JDK 17 + Gradle 8.11.1 using the same debug keystore (so Wearable Data Layer pairing works out of the box).
3. Upload a single `skier-debug-apks` artifact containing:
   - `skier-phone-debug.apk` (install on Android phone)
   - `skier-wear-debug.apk` (install on Wear OS 6 watch via ADB / Wireless Debugging / Wear Installer)

## 3. Opening & Running in Android Studio

1. **Prerequisites:** Install **Android Studio Ladybug/Meerkat (or newer)** with **JDK 17** and **Android SDK 35** (plus Wear OS 6 emulator image if testing without physical watch hardware).
2. **Open Project:** Open the repository root (`SkiER/`) in Android Studio so both `:android-app:app` and `:wear-app:app` sync together under the shared Gradle version catalog.
3. **Gradle Wrapper:** On first sync in Android Studio, allow the IDE to download/generate the Gradle wrapper (`8.11.1`) or run `gradle wrapper` if Gradle is installed locally.
4. **Shared Application ID & Signing:** Both `:android-app:app` and `:wear-app:app` share `applicationId = "com.skier.app"` and use the same debug keystore by default so Google Play Services Wearable Data Layer pairs automatically.
5. **Run on Emulator / Device:**
   - Run `:android-app:app` on an Android phone or emulator (grant Location + Notification permissions).
   - Pair a Wear OS emulator (Android Studio **Device Manager -> Pair Wearable**) or physical Wear OS 6 watch, then run `:wear-app:app`.
   - Use the **Status** tab to toggle any lift/piste `CLOSED` and verify live offline rerouting on the **Map & Nav** tab.
