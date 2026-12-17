package com.skier.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.skier.app.ui.theme.GlacierCyan
import com.skier.app.update.AppUpdateManager
import com.skier.app.update.UpdateUiState
import kotlin.math.roundToInt

@Composable
fun InAppUpdateDialog(
    state: UpdateUiState,
    updateManager: AppUpdateManager,
    onStartDownload: (com.skier.app.update.RemoteReleaseInfo) -> Unit
) {
    when (state) {
        is UpdateUiState.Idle,
        is UpdateUiState.Checking -> Unit

        is UpdateUiState.UpToDate -> {
            AlertDialog(
                onDismissRequest = { updateManager.dismiss() },
                title = { Text("You're Up to Date", fontWeight = FontWeight.Bold) },
                text = { Text("SkiER v${state.currentVersion} is the latest build.") },
                confirmButton = {
                    TextButton(onClick = { updateManager.dismiss() }) { Text("OK") }
                }
            )
        }

        is UpdateUiState.Available -> {
            val rel = state.release
            AlertDialog(
                onDismissRequest = { updateManager.dismiss() },
                title = { Text("Update Available: v${rel.versionName}", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Installed: v${updateManager.installedVersionName} (#${updateManager.installedVersionCode}) → New: v${rel.versionName} (#${rel.versionCode})",
                            style = MaterialTheme.typography.labelMedium,
                            color = GlacierCyan
                        )
                        if (rel.notes.isNotBlank()) {
                            Text(rel.notes, style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { onStartDownload(rel) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Download & Install Update", fontWeight = FontWeight.Bold)
                        }
                        if (rel.wearApkUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { updateManager.openWatchApkDownload(rel.wearApkUrl) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Download Matching Watch APK")
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { updateManager.dismiss() }) { Text("Later") }
                }
            )
        }

        is UpdateUiState.Downloading -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Downloading v${state.release.versionName}", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("${(state.progress * 100f).roundToInt()}% downloaded...")
                    }
                },
                confirmButton = {}
            )
        }

        is UpdateUiState.NeedsInstallPermission -> {
            AlertDialog(
                onDismissRequest = { updateManager.dismiss() },
                title = { Text("Allow App Updates", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "Enable 'Allow from this source' for SkiER once in Android Settings, " +
                            "then tap Install Now to finish updating to v${state.release.versionName}."
                    )
                },
                confirmButton = {
                    Button(onClick = { updateManager.retryInstallAfterPermission(state.apkFile) }) {
                        Text("Install Now")
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = { updateManager.openInstallPermissionSettings() }) {
                        Text("Open Settings")
                    }
                }
            )
        }

        is UpdateUiState.Error -> {
            AlertDialog(
                onDismissRequest = { updateManager.dismiss() },
                title = { Text("Update Check", fontWeight = FontWeight.Bold) },
                text = { Text(state.message) },
                confirmButton = {
                    TextButton(onClick = { updateManager.dismiss() }) { Text("Close") }
                }
            )
        }
    }
}
