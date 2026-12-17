package com.skier.app.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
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
import com.skier.app.wear.sync.WatchTelemetryState
import kotlin.math.roundToInt

private val PureBlack = Color(0xFF000000)
private val BrightCyan = Color(0xFF38BDF8)
private val HighContrastGreen = Color(0xFF22C55E)
private val HighContrastAmber = Color(0xFFF59E0B)
private val HighContrastRed = Color(0xFFEF4444)

/**
 * High-contrast Wear OS 6 ski telemetry screen designed for bright snow glare and ski gloves.
 * Tap the active Navigation Cue Banner (or the NAV button) to open full Turn-by-Turn Navigation.
 */
@Composable
fun WearTelemetryScreen(
    telemetry: WatchTelemetryState,
    navCue: WatchNavCueState,
    onStart: () -> Unit,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
    onOpenNavigation: () -> Unit
) {
    val listState = rememberScalingLazyListState()

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        ScalingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .background(PureBlack)
        ) {
            // 1. Active Turn-by-Turn Navigation Cue Banner (tap to open full nav screen)
            if (navCue.active && navCue.instruction.isNotBlank()) {
                item {
                    NavCueBanner(navCue = navCue, onClick = onOpenNavigation)
                }
            }

            // 2. High-contrast Activity State Badge (RUN / LIFT / PAUSED / READY)
            item {
                StatePill(
                    state = when {
                        !telemetry.isTracking -> "READY"
                        telemetry.isPaused -> "PAUSED"
                        else -> telemetry.activityState
                    }
                )
            }

            // 3. Giant Speed Readout
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${telemetry.speedKmh.roundToInt()}",
                        color = Color.White,
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 46.sp
                    )
                    Text(
                        text = "KM/H  •  MAX ${telemetry.maxSpeedKmh.roundToInt()}",
                        color = BrightCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 4. Elevation & Vertical Drop Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CompactStat(
                        label = "ELEV",
                        value = "${telemetry.elevationM.roundToInt()}m"
                    )
                    CompactStat(
                        label = "VERT DROP",
                        value = "${telemetry.verticalDropM.roundToInt()}m",
                        valueColor = HighContrastGreen
                    )
                }
            }

            // 5. Turn-by-Turn Navigation Quick Launcher (always reachable with gloves)
            item {
                Button(
                    onClick = onOpenNavigation,
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = if (navCue.active) Color(0xFF0F2942) else Color(0xFF1E293B),
                        contentColor = BrightCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = if (navCue.active) {
                            "NAV • STEP ${navCue.stepIndex + 1}/${navCue.totalSteps.coerceAtLeast(1)}"
                        } else {
                            "TURN-BY-TURN NAV"
                        },
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }
            }

            // 6. Glove-friendly Oversized Controls
            item {
                Spacer(Modifier.height(2.dp))
                if (!telemetry.isTracking) {
                    Button(
                        onClick = onStart,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = HighContrastGreen,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text(
                            text = "START SKI",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onPauseResume,
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = if (telemetry.isPaused) HighContrastGreen else HighContrastAmber,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            Text(
                                text = if (telemetry.isPaused) "RESUME" else "PAUSE",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                        }

                        Button(
                            onClick = onStop,
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = HighContrastRed,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text(
                                text = "STOP",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }

            // 7. Phone GPS battery-saving indicator + Runs/Lifts tally
            item {
                Text(
                    text = if (telemetry.isConnected) {
                        "${telemetry.runCount} runs • ${telemetry.liftCount} lifts • Phone GPS"
                    } else {
                        "Waiting for Phone"
                    },
                    color = Color(0xFF94A3B8),
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun NavCueBanner(navCue: WatchNavCueState, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0F2942), RoundedCornerShape(14.dp))
            .border(1.5.dp, BrightCyan, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            val distText = if (navCue.distanceMeters >= 1000) {
                String.format("%.1f km", navCue.distanceMeters / 1000.0)
            } else {
                "${navCue.distanceMeters}m"
            }
            Text(
                text = "${if (navCue.edgeType == "LIFT") "LIFT" else "PISTE"} • $distText • TAP FOR NAV",
                color = BrightCyan,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = navCue.instruction,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatePill(state: String) {
    val bg = when (state) {
        "RUN" -> HighContrastGreen
        "LIFT" -> BrightCyan
        "PAUSED" -> HighContrastAmber
        else -> Color(0xFF334155)
    }
    val fg = if (state in listOf("RUN", "LIFT", "PAUSED")) Color.Black else Color.White

    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
        Text(
            text = state,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black
        )
    }
}

@Composable
private fun CompactStat(
    label: String,
    value: String,
    valueColor: Color = Color.White
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color(0xFF94A3B8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(2.dp))
        Text(value, color = valueColor, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
    }
}
