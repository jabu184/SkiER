package com.skier.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.skier.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class RemoteReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val commitSha: String,
    val notes: String,
    val phoneApkUrl: String,
    val wearApkUrl: String
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val currentVersion: String) : UpdateUiState
    data class Available(val release: RemoteReleaseInfo) : UpdateUiState
    data class Downloading(val release: RemoteReleaseInfo, val progress: Float) : UpdateUiState
    data class NeedsInstallPermission(val release: RemoteReleaseInfo, val apkFile: File) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

/**
 * Checks GitHub Releases (`releases/latest/download/version.json`) for newer builds pushed to `main`,
 * downloads the phone APK with live progress, and triggers Android's in-place package installer.
 * Fails silently on launch when offline on the mountain.
 */
class AppUpdateManager(context: Context) {

    private val appContext = context.applicationContext

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    val installedVersionName: String
        get() = BuildConfig.VERSION_NAME

    val installedVersionCode: Int
        get() = BuildConfig.VERSION_CODE

    suspend fun checkForUpdates(silent: Boolean = false) {
        if (!silent) {
            _state.value = UpdateUiState.Checking
        }

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val conn = openFollowingRedirects(VERSION_JSON_URL)
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                        error("HTTP ${conn.responseCode}")
                    }
                    val raw = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(raw)
                    RemoteReleaseInfo(
                        versionCode = json.getInt("versionCode"),
                        versionName = json.optString("versionName", "0.1.${json.getInt("versionCode")}"),
                        commitSha = json.optString("commitSha", ""),
                        notes = json.optString("notes", "Latest SkiER build"),
                        phoneApkUrl = json.getString("phoneApkUrl"),
                        wearApkUrl = json.optString("wearApkUrl", "")
                    )
                } finally {
                    conn.disconnect()
                }
            }
        }

        result.onSuccess { remote ->
            if (remote.versionCode > installedVersionCode) {
                _state.value = UpdateUiState.Available(remote)
            } else if (!silent) {
                _state.value = UpdateUiState.UpToDate(installedVersionName)
            }
        }.onFailure { err ->
            if (!silent) {
                _state.value = UpdateUiState.Error("Could not check updates: ${err.message ?: "offline"}")
            }
        }
    }

    suspend fun downloadAndInstall(release: RemoteReleaseInfo) {
        _state.value = UpdateUiState.Downloading(release, 0f)

        val downloadResult = withContext(Dispatchers.IO) {
            runCatching {
                val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
                val targetFile = File(updatesDir, "skier-phone-${release.versionCode}.apk")
                if (targetFile.exists()) targetFile.delete()

                val conn = openFollowingRedirects(release.phoneApkUrl)
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                        error("Download failed (HTTP ${conn.responseCode})")
                    }
                    val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: -1L
                    var downloaded = 0L
                    conn.inputStream.use { input ->
                        targetFile.outputStream().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var read = input.read(buffer)
                            while (read >= 0) {
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (totalBytes > 0L) {
                                    _state.value = UpdateUiState.Downloading(
                                        release = release,
                                        progress = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    )
                                }
                                read = input.read(buffer)
                            }
                        }
                    }
                    targetFile
                } finally {
                    conn.disconnect()
                }
            }
        }

        downloadResult.onSuccess { apkFile ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !appContext.packageManager.canRequestPackageInstalls()
            ) {
                _state.value = UpdateUiState.NeedsInstallPermission(release, apkFile)
            } else {
                launchApkInstaller(apkFile)
                _state.value = UpdateUiState.Idle
            }
        }.onFailure { err ->
            _state.value = UpdateUiState.Error("Download failed: ${err.message ?: "network error"}")
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
        }
    }

    fun retryInstallAfterPermission(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            openInstallPermissionSettings()
            return
        }
        launchApkInstaller(apkFile)
        _state.value = UpdateUiState.Idle
    }

    fun openWatchApkDownload(url: String) {
        if (url.isBlank()) return
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
    }

    fun dismiss() {
        _state.value = UpdateUiState.Idle
    }

    private fun launchApkInstaller(apkFile: File) {
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(installIntent)
    }

    private fun openFollowingRedirects(urlString: String): HttpURLConnection {
        var currentUrl = urlString
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 25_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "SkiER-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location") ?: return conn
                conn.disconnect()
                currentUrl = URL(URL(currentUrl), loc).toString()
            } else {
                return conn
            }
        }
        error("Too many redirects")
    }

    companion object {
        const val VERSION_JSON_URL =
            "https://github.com/jabu184/SkiER/releases/latest/download/version.json"
    }
}
