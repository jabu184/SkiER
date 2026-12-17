package com.skier.app.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import com.skier.app.wear.sync.WatchNavCueState
import com.skier.app.wear.sync.WatchRouteStep

private val NavBlack = Color(0xFF000000)
private val NavCyan = Color(0xFF38BDF8)
private val NavRed = Color(0xFFEF4444)

/**
 * Full-screen glove-friendly Turn-by-Turn Mountain Navigation view for Wear OS 6.
 * Displays active cue countdown, difficulty/lift badge, "Next Up" preview, step controls,
 * and a scrollable full route itinerary synced from the phone.
 */
@Composable
fun WearNavigationScreen(
    navCue: WatchNavCueState,
    onPrevStep: () -> Unit,
    onNextStep: () -> Unit,
    onClearRoute: () -> Unit,
    onBackToTelemetry: () -> Unit
) {
    val listState = rememberScalingLazyListState()

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
        modifier = Modifier
            .fillMaxSize()
            .background(NavBlack)
    ) {
        ScalingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .background(NavBlack)
        ) {
            if (!navCue.active) {
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        Text(
                            text = "NO ACTIVE ROUTE",
                            color = NavCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "Pick a piste, lift, or summit on your phone to start turn-by-turn guidance.",
                            color = Color(0xFFCBD5E1),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                // 1. Mode / Difficulty Badge + Step Counter
                item {
                    val (badgeLabel, badgeBg, badgeFg) = styleForEdge(navCue.edgeType, navCue.difficulty, navCue.liftType)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .background(badgeBg, RoundedCornerShape(50))
                                .border(
                                    width = if (badgeBg == NavBlack) 1.5.dp else 0.dp,
                                    color = Color.White,
                                    shape = RoundedCornerShape(50)
                                )
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = badgeLabel,
                                color = badgeFg,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Text(
                            text = "${navCue.stepIndex + 1}/${navCue.totalSteps.coerceAtLeast(1)}",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 2. Giant Distance-to-Turn Countdown
                item {
                    Text(
                        text = formatWatchDistance(navCue.distanceMeters),
                        color = NavCyan,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 36.sp
                    )
                }

                // 3. Primary Turn Instruction
                item {
                    Text(
                        text = navCue.instruction,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }

                // 4. ETA & Destination line
                item {
                    Text(
                        text = "~${navCue.etaMinutes} min • ${formatWatchDistance(navCue.remainingMeters)} → ${navCue.destinationName}",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 5. "Next Up" preview card
                if (navCue.nextInstruction.isNotBlank()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF111C2E), RoundedCornerShape(12.dp))
                                .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "THEN",
                                    color = Color(0xFFF59E0B),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = navCue.nextInstruction,
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 6. Glove-friendly Prev / Next Step buttons
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onPrevStep,
                            enabled = navCue.stepIndex > 0,
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = Color(0xFF1E293B),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Text("PREV", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Button(
                            onClick = onNextStep,
                            enabled = navCue.stepIndex < navCue.totalSteps - 1,
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = NavCyan,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Text("NEXT", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                // 7. Full Route Step Itinerary
                if (navCue.steps.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "ROUTE STEPS",
                            color = Color(0xFF94A3B8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(navCue.steps, key = { it.index }) { step ->
                        RouteItineraryRow(step = step, isActive = step.index == navCue.stepIndex)
                    }
                }

                // 8. End Route button
                item {
                    Button(
                        onClick = onClearRoute,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = NavRed,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Text("END ROUTE", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            // Back to Telemetry button
            item {
                Button(
                    onClick = onBackToTelemetry,
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = Color(0xFF1E293B),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("BACK TO STATS", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun RouteItineraryRow(step: WatchRouteStep, isActive: Boolean) {
    val borderColor = if (isActive) NavCyan else Color(0xFF1E293B)
    val bgColor = if (isActive) Color(0xFF0F2942) else Color(0xFF0A111D)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor, RoundedCornerShape(10.dp))
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Column {
            Text(
                text = "${step.index + 1}. ${step.edgeName} (${formatWatchDistance(step.lengthM)})",
                color = if (isActive) Color.White else Color(0xFFCBD5E1),
                fontSize = 11.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (step.edgeType == "LIFT") "LIFT" else "PISTE • ${step.difficulty.uppercase()}",
                color = if (isActive) NavCyan else Color(0xFF64748B),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun styleForEdge(edgeType: String, difficulty: String, liftType: String): Triple<String, Color, Color> {
    if (edgeType == "LIFT") {
        val label = liftType.replace("_", " ").ifBlank { "LIFT" }.uppercase()
        return Triple(label, NavCyan, Color.Black)
    }
    return when (difficulty.lowercase()) {
        "novice" -> Triple("GREEN RUN", Color(0xFF2ECC71), Color.Black)
        "easy" -> Triple("BLUE RUN", Color(0xFF3498DB), Color.White)
        "intermediate" -> Triple("RED RUN", Color(0xFFE74C3C), Color.White)
        "advanced", "expert" -> Triple("BLACK RUN", NavBlack, Color.White)
        else -> Triple("PISTE", Color(0xFFE74C3C), Color.White)
    }
}

private fun formatWatchDistance(meters: Int): String =
    if (meters >= 1000) String.format("%.1f km", meters / 1000.0) else "${meters}m"
