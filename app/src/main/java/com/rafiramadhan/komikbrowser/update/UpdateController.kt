package com.rafiramadhan.komikbrowser.update

import com.rafiramadhan.komikbrowser.settings.KeyValueStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

class UpdateController(
    private val scope: CoroutineScope,
    private val httpClient: OkHttpClient,
    private val store: KeyValueStore,
    private val installer: UpdateInstaller,
    private val downloadDir: File?,
    val currentVersionName: String,
    private val clockMs: () -> Long = System::currentTimeMillis,
    apiBaseUrl: String = UpdateRepository.DEFAULT_API_BASE_URL,
    repo: String = UpdateRepository.DEFAULT_REPO,
    private val autoCheckEnabled: Boolean = true,
) {
    private val repository = UpdateRepository(httpClient, apiBaseUrl, repo)
    private val _state = MutableStateFlow(UpdateState(currentVersionName = currentVersionName))
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var downloadJob: Job? = null
    private var downloadCall: Call? = null

    fun checkAutomatically() {
        if (!autoCheckEnabled) return
        val current = _state.value
        if (current.phase != UpdatePhase.IDLE && current.phase != UpdatePhase.UP_TO_DATE && current.phase != UpdatePhase.FAILED) return
        val now = clockMs()
        val last = store.getString(KEY_LAST_CHECK_MS)?.toLongOrNull() ?: 0L
        if (now - last in 0 until CHECK_INTERVAL_MS) return
        checkInternal(manual = false)
    }

    fun checkManually() {
        val current = _state.value
        if (current.phase == UpdatePhase.CHECKING) return
        if (current.phase == UpdatePhase.DOWNLOADING) {
            _state.update { it.copy(dialogVisible = true) }
            return
        }
        if (current.release != null && current.phase != UpdatePhase.UP_TO_DATE) {
            _state.update { it.copy(dialogVisible = true, message = null) }
            return
        }
        checkInternal(manual = true)
    }

    private fun checkInternal(manual: Boolean) {
        _state.value = UpdateState(
            phase = UpdatePhase.CHECKING,
            currentVersionName = currentVersionName,
        )
        scope.launch {
            try {
                val release = withContext(Dispatchers.IO) { repository.fetchLatest() }
                store.putString(KEY_LAST_CHECK_MS, clockMs().toString())
                if (UpdateVersions.isNewer(release.versionName, currentVersionName)) {
                    _state.value = UpdateState(
                        phase = UpdatePhase.AVAILABLE,
                        currentVersionName = currentVersionName,
                        release = release,
                        dialogVisible = true,
                    )
                } else {
                    _state.value = UpdateState(
                        phase = UpdatePhase.UP_TO_DATE,
                        currentVersionName = currentVersionName,
                        message = if (manual) "Kamu sudah memakai versi terbaru ($currentVersionName)." else null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = (e as? UpdateException)?.message ?: "Gagal memeriksa pembaruan."
                _state.value = UpdateState(
                    phase = UpdatePhase.FAILED,
                    currentVersionName = currentVersionName,
                    message = if (manual) message else null,
                    dialogVisible = manual,
                )
            }
        }
    }

    fun confirmAction() {
        val current = _state.value
        when (current.phase) {
            UpdatePhase.AVAILABLE -> downloadUpdate()
            UpdatePhase.READY_TO_INSTALL -> installDownloaded()
            UpdatePhase.FAILED -> if (current.release == null) checkManually() else downloadUpdate()
            else -> Unit
        }
    }

    fun dismissDialog() {
        _state.update { it.copy(dialogVisible = false) }
    }

    fun consumeMessage() {
        _state.update { if (it.message != null) it.copy(message = null) else it }
    }

    fun downloadUpdate() {
        val current = _state.value
        val release = current.release ?: return
        if (current.phase == UpdatePhase.DOWNLOADING) return
        val dir = downloadDir
        if (dir == null) {
            _state.update {
                it.copy(
                    phase = UpdatePhase.FAILED,
                    message = "Tidak dapat menyimpan berkas pembaruan.",
                    dialogVisible = true,
                    apkPath = null,
                )
            }
            return
        }
        val checksumUrl = release.sha256Url
        if (checksumUrl.isNullOrBlank()) {
            _state.update {
                it.copy(
                    phase = UpdatePhase.FAILED,
                    message = "Rilis tidak menyertakan checksum SHA-256.",
                    dialogVisible = true,
                    apkPath = null,
                )
            }
            return
        }
        _state.update {
            it.copy(
                phase = UpdatePhase.DOWNLOADING,
                downloadedBytes = 0L,
                totalBytes = release.apkSizeBytes,
                apkPath = null,
                message = null,
                dialogVisible = true,
            )
        }
        downloadJob = scope.launch {
            try {
                val path = withContext(Dispatchers.IO) { downloadToFile(release, checksumUrl, dir) }
                currentCoroutineContext().ensureActive()
                _state.update {
                    it.copy(
                        phase = UpdatePhase.READY_TO_INSTALL,
                        apkPath = path,
                        downloadedBytes = it.totalBytes,
                        message = null,
                        dialogVisible = true,
                    )
                }
                installDownloaded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = (e as? UpdateException)?.message ?: "Gagal mengunduh pembaruan. Periksa koneksi internet."
                _state.update {
                    it.copy(
                        phase = UpdatePhase.FAILED,
                        message = message,
                        dialogVisible = true,
                        apkPath = null,
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        val job = downloadJob
        downloadJob = null
        downloadCall?.cancel()
        downloadCall = null
        job?.cancel()
        val dir = downloadDir
        if (dir != null) {
            runCatching { dir.listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() } }
        }
        _state.update {
            if (it.phase == UpdatePhase.DOWNLOADING) {
                it.copy(phase = UpdatePhase.AVAILABLE, downloadedBytes = 0L, totalBytes = 0L, message = null, dialogVisible = true)
            } else {
                it
            }
        }
    }

    fun installDownloaded() {
        val current = _state.value
        val path = current.apkPath ?: return
        val apk = File(path)
        if (!apk.isFile) {
            _state.update {
                it.copy(
                    phase = UpdatePhase.FAILED,
                    message = "Berkas pembaruan tidak ditemukan. Unduh ulang.",
                    dialogVisible = true,
                    apkPath = null,
                )
            }
            return
        }
        if (!installer.canInstallPackages()) {
            installer.openInstallPermissionSettings()
            _state.update { it.copy(message = "Izinkan pemasangan aplikasi dari sumber ini, lalu tekan Install lagi.") }
            return
        }
        if (!installer.install(apk)) {
            _state.update {
                it.copy(
                    phase = UpdatePhase.FAILED,
                    message = "Tidak dapat membuka layar pemasangan.",
                    dialogVisible = true,
                )
            }
        } else {
            _state.update { it.copy(dialogVisible = false, message = null) }
        }
    }

    private suspend fun downloadToFile(release: UpdateRelease, checksumUrl: String, dir: File): String {
        currentCoroutineContext().ensureActive()
        if (!dir.exists() && !dir.mkdirs()) throw UpdateException("Tidak dapat menyimpan berkas pembaruan.")
        val expected = parseSha256(repository.fetchText(checksumUrl)) ?: throw UpdateException("Checksum pembaruan tidak valid.")
        val safeVersion = release.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(dir, "komik-browser-$safeVersion.apk")
        val part = File(dir, "komik-browser-$safeVersion.apk.part")
        dir.listFiles()?.forEach { file ->
            if ((file.name.endsWith(".apk") || file.name.endsWith(".part")) && file != target) file.delete()
        }
        part.delete()
        val call = httpClient.newCall(
            Request.Builder()
                .url(release.apkUrl)
                .header("User-Agent", UpdateRepository.USER_AGENT)
                .build(),
        )
        downloadCall = call
        try {
            val response = try {
                call.execute()
            } catch (e: IOException) {
                throw UpdateException("Gagal mengunduh pembaruan. Periksa koneksi internet.")
            }
            response.use { resp ->
                if (resp.code !in 200..299) throw UpdateException("Gagal mengunduh pembaruan (HTTP ${resp.code}).")
                val body = resp.body ?: throw UpdateException("Berkas pembaruan kosong.")
                val total = body.contentLength().takeIf { it > 0 } ?: release.apkSizeBytes
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                var lastReported = 0L
                try {
                    body.byteStream().use { input ->
                        FileOutputStream(part).use { output ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (downloaded - lastReported >= PROGRESS_STEP_BYTES || downloaded == total) {
                                    lastReported = downloaded
                                    _state.update { it.copy(downloadedBytes = downloaded, totalBytes = total) }
                                }
                            }
                        }
                    }
                } catch (e: IOException) {
                    part.delete()
                    throw e
                }
                _state.update { it.copy(downloadedBytes = downloaded, totalBytes = total) }
            }
        } catch (e: IOException) {
            part.delete()
            if (!currentCoroutineContext().isActive) throw CancellationException("Unduhan dibatalkan.")
            if (e is UpdateException) throw e
            throw UpdateException("Unduhan terputus. Periksa koneksi internet.")
        } finally {
            if (downloadCall === call) downloadCall = null
        }
        val actual = sha256(part)
        if (!actual.equals(expected, ignoreCase = true)) {
            part.delete()
            throw UpdateException("Berkas pembaruan rusak (checksum tidak cocok).")
        }
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) {
            part.delete()
            throw UpdateException("Gagal menyimpan berkas pembaruan.")
        }
        return target.absolutePath
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun parseSha256(text: String): String? {
        val token = text.trim().split(Regex("\\s+")).firstOrNull()?.lowercase() ?: return null
        return token.takeIf { candidate -> candidate.length == 64 && candidate.all { it in '0'..'9' || it in 'a'..'f' } }
    }

    companion object {
        const val KEY_LAST_CHECK_MS = "update_last_check_ms"
        const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
        private const val PROGRESS_STEP_BYTES = 64L * 1024L
    }
}
