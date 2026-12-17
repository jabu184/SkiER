package com.skier.app.ui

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skier.app.routing.ResortFacilityStatus

@Composable
fun ResortStatusScreen(viewModel: MapViewModel) {
    val facilities by viewModel.facilities.collectAsStateWithLifecycle()
    val resortName by viewModel.resortName.collectAsStateWithLifecycle()

    var filterMode by remember { mutableStateOf("LIFTS") } // ALL | LIFTS | PISTES | CLOSED
    var query by remember { mutableStateOf("") }

    val filtered = remember(facilities, filterMode, query) {
        facilities.filter { item ->
            val matchesType = when (filterMode) {
                "LIFTS" -> item.type == "LIFT"
                "PISTES" -> item.type == "PISTE"
                "CLOSED" -> !item.isOpen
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(resortName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            text = "Lifts: $openLifts/$totalLifts open  •  Pistes: $openPistes/$totalPistes open",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = "Toggle any lift or piste below to test live offline rerouting.",
            color = MaterialTheme.colorScheme.primary,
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

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { "${it.type}_${it.name}_${it.osmId}" }) { item ->
                FacilityStatusRow(
                    item = item,
                    onToggle = { viewModel.toggleFacilityStatus(item.name, item.type) }
                )
            }
        }
    }
}

@Composable
private fun FacilityStatusRow(
    item: ResortFacilityStatus,
    onToggle: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(item.name, fontWeight = FontWeight.Bold)
                    Surface(
                        color = if (item.isOpen) Color(0xFF15803D) else Color(0xFFB91C1C),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (item.isOpen) "OPEN" else "CLOSED",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "${item.type} (${item.subType}) • ${item.openingHours} • ${item.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = item.isOpen, onCheckedChange = { onToggle() })
        }
    }
}
