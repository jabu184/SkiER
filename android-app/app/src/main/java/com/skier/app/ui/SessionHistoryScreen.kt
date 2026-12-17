package com.skier.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skier.app.data.db.ActivitySegmentEntity
import com.skier.app.data.db.SkiSessionEntity
import com.skier.app.ui.theme.GlacierCyan
import com.skier.app.ui.theme.PisteGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Slopes / Glidr-inspired season stats summary + expandable run-by-run / lift timeline.
 */
@Composable
fun SessionHistoryScreen(
    viewModel: MapViewModel,
    installedVersion: String = "0.1.0",
    onCheckForUpdates: () -> Unit = {}
) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle(initialValue = emptyList())
    var expandedSessionId by remember { mutableStateOf<Long?>(null) }

    val seasonVert = sessions.sumOf { it.totalVerticalDropM }
    val seasonDistKm = sessions.sumOf { it.totalDistanceM } / 1000.0
    val seasonRuns = sessions.sumOf { it.runCount }
    val topSpeed = sessions.maxOfOrNull { it.maxSpeedKmh } ?: 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Season Stats", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = onCheckForUpdates) {
                Text("v$installedVersion • Check Update", style = MaterialTheme.typography.labelSmall)
            }
        }

        // Season overview banner (Slopes-style KPI card)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SeasonStat("VERTICAL", "${seasonVert.roundToInt()}m", PisteGreen)
                SeasonStat("TOP SPEED", "${topSpeed.roundToInt()} km/h", GlacierCyan)
                SeasonStat("DISTANCE", "${String.format("%.1f", seasonDistKm)} km", Color.White)
                SeasonStat("RUNS", "$seasonRuns", Color.White)
            }
        }

        if (sessions.isEmpty()) {
            Text(
                text = "No recorded sessions yet. Start GPS tracking or tap the Mountain button on the Map tab to run the Val Thorens Demo Simulator.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(sessions, key = { it.id }) { session ->
                    val isExpanded = expandedSessionId == session.id
                    SessionTimelineCard(
                        session = session,
                        expanded = isExpanded,
                        viewModel = viewModel,
                        onToggleExpand = {
                            expandedSessionId = if (isExpanded) null else session.id
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SeasonStat(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8))
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = color)
    }
}

@Composable
private fun SessionTimelineCard(
    session: SkiSessionEntity,
    expanded: Boolean,
    viewModel: MapViewModel,
    onToggleExpand: () -> Unit
) {
    val fmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }
    val segments by viewModel.observeSegments(session.id).collectAsStateWithLifecycle(initialValue = emptyList())

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Val Thorens • ${fmt.format(Date(session.startedAtMs))}",
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    color = if (session.status == "ACTIVE") Color(0xFF0E7490) else Color(0xFF334155),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = session.status,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "Vert: ${session.totalVerticalDropM.roundToInt()}m  •  " +
                    "Dist: ${String.format("%.1f", session.totalDistanceM / 1000.0)} km  •  " +
                    "Max: ${session.maxSpeedKmh.roundToInt()} km/h  •  " +
                    "${session.runCount} runs / ${session.liftCount} lifts",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = if (expanded) "Hide run-by-run timeline ▲" else "View run-by-run timeline ▼",
                color = GlacierCyan,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 6.dp)
            )

            if (expanded) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                val meaningful = segments.filter { it.segmentType != "IDLE" }.reversed()
                if (meaningful.isEmpty()) {
                    Text(
                        text = "No RUN or LIFT segments recorded in this session yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        meaningful.forEach { seg ->
                            SegmentRow(seg)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentRow(seg: ActivitySegmentEntity) {
    val isRun = seg.segmentType == "RUN"
    val pillColor = if (isRun) Color(0xFF15803D) else Color(0xFF0284C7)
    val deltaPrefix = if (seg.verticalDeltaM >= 0) "+" else "-"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Surface(color = pillColor, shape = RoundedCornerShape(6.dp)) {
                Text(
                    text = seg.segmentType,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Text(
                text = seg.matchedName ?: if (isRun) "Downhill Run" else "Ski Lift",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }

        Text(
            text = "$deltaPrefix${abs(seg.verticalDeltaM).roundToInt()}m • ${seg.maxSpeedKmh.roundToInt()} km/h",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
