package io.github.novimaksim.neopods.data.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.novimaksim.neopods.BuildConfig
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed interface UpdateState {
    data object Idle : UpdateState
    data class Checking(val manual: Boolean) : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val progress: Int) : UpdateState
    data class InstallPermissionRequired(val info: UpdateInfo) : UpdateState
    data class Error(val message: String) : UpdateState
}

data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val apkUrl: String,
    val sha256: String,
    val changelog: String
)

object UpdateManager {
    private const val MANIFEST_URL =
        "https://github.com/novimaksim/neopods/releases/latest/download/update.json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun dismiss() {
        _state.value = UpdateState.Idle
    }

    fun checkForUpdates(manual: Boolean = false) {
        val current = _state.value
        if (current is UpdateState.Checking || current is UpdateState.Downloading) return

        scope.launch {
            _state.value = UpdateState.Checking(manual)
            val result = withContext(Dispatchers.IO) { runCatching { fetchManifest() } }
            result.onSuccess { info ->
                if (info.versionCode > BuildConfig.VERSION_CODE) {
                    _state.value = UpdateState.Available(info)
                } else {
                    _state.value = if (manual) UpdateState.UpToDate else UpdateState.Idle
                }
            }.onFailure { error ->
                _state.value = if (manual) {
                    UpdateState.Error(error.message ?: "Network error")
                } else {
                    UpdateState.Idle
                }
            }
        }
    }

    fun startUpdate(context: Context) {
        val info = when (val current = _state.value) {
            is UpdateState.Available -> current.info
            is UpdateState.InstallPermissionRequired -> current.info
            else -> return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
            _state.value = UpdateState.InstallPermissionRequired(info)
            return
        }

        scope.launch {
            _state.value = UpdateState.Downloading(0)
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    downloadApk(context, info) { progress ->
                        _state.value = UpdateState.Downloading(progress)
                    }
                }
            }
            result.onSuccess { apkFile ->
                runCatching { installApk(context, apkFile) }
                    .onSuccess { _state.value = UpdateState.Idle }
                    .onFailure {
                        _state.value = UpdateState.Error(it.message ?: "Install error")
                    }
            }.onFailure {
                _state.value = UpdateState.Error(it.message ?: "Download error")
            }
        }
    }

    private fun fetchManifest(): UpdateInfo {
        val connection = openConnection(MANIFEST_URL)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val versionName = json.optString("versionName")
            if (versionName.isBlank()) throw IOException("Invalid update manifest")
            val versionCode = json.optInt("versionCode", 0)
            val apkUrl = json.optString("apkUrl")
            if (!apkUrl.startsWith("https://")) throw IOException("Insecure APK URL")
            return UpdateInfo(
                versionName = versionName,
                versionCode = versionCode,
                apkUrl = apkUrl,
                sha256 = json.optString("sha256"),
                changelog = json.optString("changelog")
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadApk(
        context: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit
    ): File {
        val updatesDir = File(context.filesDir, "updates").apply { mkdirs() }
        val apkFile = File(updatesDir, "neopods-${info.versionCode}.apk")
        if (apkFile.exists()) apkFile.delete()

        val connection = openConnection(info.apkUrl)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            val total = connection.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastProgress = -1

            connection.inputStream.use { input ->
                apkFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            val progress = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                            if (progress != lastProgress) {
                                lastProgress = progress
                                onProgress(progress)
                            }
                        }
                    }
                }
            }

            if (info.sha256.isNotBlank()) {
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(info.sha256, ignoreCase = true)) {
                    apkFile.delete()
                    throw IOException("SHA-256 mismatch")
                }
            }
            onProgress(100)
            return apkFile
        } catch (e: Exception) {
            apkFile.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    private fun installApk(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            apkFile
        )
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }

    private fun openConnection(url: String): HttpURLConnection {
        var current = URL(url)
        repeat(5) {
            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "NeoPods-Updater")
            }
            val code = connection.responseCode
            if (code in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (!location.isNullOrBlank()) {
                    current = URL(current, location)
                    return@repeat
                }
            }
            return connection
        }
        throw IOException("Too many redirects")
    }
}
