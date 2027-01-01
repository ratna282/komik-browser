package com.rafiramadhan.komikbrowser.update

data class UpdateRelease(
    val versionName: String,
    val tagName: String,
    val notes: String,
    val htmlUrl: String,
    val apkName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val sha256Url: String?,
)

enum class UpdatePhase { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, READY_TO_INSTALL, FAILED }

data class UpdateState(
    val phase: UpdatePhase = UpdatePhase.IDLE,
    val currentVersionName: String = "",
    val release: UpdateRelease? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val apkPath: String? = null,
    val dialogVisible: Boolean = false,
    val message: String? = null,
) {
    val progress: Float?
        get() = if (phase == UpdatePhase.DOWNLOADING && totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
}

object UpdateVersions {
    fun normalize(raw: String): String = raw.trim().removePrefix("v").removePrefix("V")

    fun isNewer(candidate: String, current: String): Boolean {
        val left = parse(candidate) ?: return false
        val right = parse(current) ?: return false
        val size = maxOf(left.size, right.size)
        for (index in 0 until size) {
            val a = left.getOrElse(index) { 0 }
            val b = right.getOrElse(index) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun parse(raw: String): List<Int>? {
        val core = normalize(raw).substringBefore('-').substringBefore('+')
        if (core.isBlank()) return null
        val parts = core.split('.')
        if (parts.isEmpty()) return null
        return parts.map { it.toIntOrNull() ?: return null }
    }
}

fun updateSettingsSubtitle(state: UpdateState, fallbackVersionName: String = ""): String {
    val installed = state.currentVersionName.ifBlank { fallbackVersionName }
    val base = if (installed.isBlank()) "Pembaruan aplikasi" else "Versi $installed"
    val releaseVersion = state.release?.versionName.orEmpty()
    return when (state.phase) {
        UpdatePhase.IDLE -> base
        UpdatePhase.CHECKING -> "$base • Memeriksa pembaruan…"
        UpdatePhase.UP_TO_DATE -> "$base • Sudah terbaru"
        UpdatePhase.AVAILABLE -> "$base • Versi $releaseVersion tersedia"
        UpdatePhase.DOWNLOADING -> {
            val percent = state.progress?.let { " ${(it * 100).toInt()}%" }.orEmpty()
            "Mengunduh $releaseVersion$percent"
        }
        UpdatePhase.READY_TO_INSTALL -> "Versi $releaseVersion siap dipasang"
        UpdatePhase.FAILED -> "$base • ${state.message ?: "Gagal memeriksa pembaruan"}"
    }
}
