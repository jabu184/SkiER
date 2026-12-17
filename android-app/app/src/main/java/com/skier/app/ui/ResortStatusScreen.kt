package com.skier.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skier.app.routing.FacilityLiveStatus
import com.skier.app.routing.ResortFacilityStatus
import com.skier.app.routing.ResortStatusRepository
import com.skier.app.ui.theme.GlacierCyan
import com.skier.app.ui.theme.PisteBlack
import com.skier.app.ui.theme.PisteBlue
import com.skier.app.ui.theme.PisteGreen
import com.skier.app.ui.theme.PisteRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Live pull-to-refresh operational status view for Val Thorens / Orelle lifts & pistes,
 * showing real-time OPEN/CLOSED/FORECAST status, opening/closing hours, closing-soon alerts,
 * and queue time availability. Tap any lift or piste to view it on the map.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResortStatusScreen(
    viewModel: MapViewModel,
    onJumpToMap: () -> Unit
) {
    val facilities by viewModel.facilities.collectAsStateWithLifecycle()
    val meta by viewModel.statusMeta.collectAsStateWithLifecycle()

    var filterMode by remember { mutableStateOf("LIFTS") } // LIFTS | PISTES | CLOSED | ALL
    var query by remember { mutableStateOf("") }

    val filtered = remember(facilities, filterMode, query) {
        facilities.filter { item ->
            val matchesType = when (filterMode) {
                "LIFTS" -> item.type == "LIFT"
                "PISTES" -> item.type == "PISTE"
                "CLOSED" -> item.status != FacilityLiveStatus.OPEN
                else -> true
            }
            val matchesQuery = query.isBlank() || item.name.contains(query.trim(), ignoreCase = true)
            matchesType && matchesQuery
        }
    }

    val openLifts = facilities.count { it.type == "LIFT" && it.isOpen }
    val totalLifts = facilities.count { it.type == "LIFT" }
    val openPistes = facilities.count { it.type == "PISTE" && it.isOpen }
    val totalPistes = facilities.count { it.type == "PISTE" }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    PullToRefreshBox(
        isRefreshing = meta.isRefreshing,
        onRefresh = { viewModel.refreshLiveResortStatus() },
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = meta.resortName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val updatedStr = if (meta.lastUpdatedMs > 0L) {
                        "Updated ${timeFmt.format(Date(meta.lastUpdatedMs))}"
                    } else {
                        "Pull down to fetch live status"
                    }
                    Text(
                        text = "${meta.sourceLabel} • $updatedStr",
                        color = GlacierCyan,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                IconButton(onClick = { viewModel.refreshLiveResortStatus() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh live status", tint = GlacierCyan)
                }
            }

            Spacer(Modifier.height(6.dp))

            // Live open summary cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryCounterCard(
                    title = "LIFTS OPEN",
                    value = "$openLifts / $totalLifts",
                    accent = Color(0xFF22C55E),
                    modifier = Modifier.weight(1f)
                )
                SummaryCounterCard(
                    title = "PISTES OPEN",
                    value = "$openPistes / $totalPistes",
                    accent = GlacierCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            meta.errorMessage?.let { err ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = err,
                    color = Color(0xFFF59E0B),
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "Pull down to refresh • Live queue times are not published in the public 3 Vallées feed",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall
            )

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Filter lifts or pistes...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("LIFTS", "PISTES", "CLOSED", "ALL").forEach { mode ->
                    FilterChip(
                        selected = filterMode == mode,
                        onClick = { filterMode = mode },
                        label = { Text(mode) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { "${it.type}_${it.normalizedKey}_${it.name}" }) { item ->
                    LiveFacilityRow(
                        item = item,
                        onClick = {
                            if (viewModel.focusFacilityByName(item.name, item.type)) {
                                onJumpToMap()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryCounterCard(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = accent)
        }
    }
}

@Composable
private fun LiveFacilityRow(
    item: ResortFacilityStatus,
    onClick: () -> Unit
) {
    val statusBg = when (item.status) {
        FacilityLiveStatus.OPEN -> Color(0xFF15803D)
        FacilityLiveStatus.FORECAST -> Color(0xFFD97706)
        FacilityLiveStatus.CLOSED -> Color(0xFFB91C1C)
    }
    val statusLabel = when (item.status) {
        FacilityLiveStatus.OPEN -> "OPEN"
        FacilityLiveStatus.FORECAST -> "FORECAST"
        FacilityLiveStatus.CLOSED -> "CLOSED"
    }
    val minsToClose = remember(item.closeTime, item.status) {
        if (item.status == FacilityLiveStatus.OPEN) {
            ResortStatusRepository.minutesUntilClose(item.closeTime)
        } else {
            null
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (item.type == "PISTE") {
                        val diffColor = when (item.subType.lowercase(Locale.ROOT)) {
                            "novice" -> PisteGreen
                            "easy" -> PisteBlue
                            "intermediate" -> PisteRed
                            "advanced", "expert" -> PisteBlack
                            else -> GlacierCyan
                        }
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .background(diffColor, CircleShape)
                        )
                    }
                    Text(item.name, fontWeight = FontWeight.Bold)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.AccessTime,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = item.openingHours,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (minsToClose != null && minsToClose <= 60) {
                        Surface(
                            color = Color(0xFFD97706),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Closes in ${minsToClose}m",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (item.type == "LIFT" && item.queueMinutes != null) {
                        val qColor = when {
                            item.queueMinutes <= 5 -> Color(0xFF15803D)
                            item.queueMinutes <= 12 -> Color(0xFFD97706)
                            else -> Color(0xFFB91C1C)
                        }
                        Surface(color = qColor, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "${item.queueMinutes}m wait",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            Surface(
                color = statusBg,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = statusLabel,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}
