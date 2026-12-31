package com.rafiramadhan.komikbrowser.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Token warna semantik yang sama di semua layar (pengganti hex lepas). */
@Immutable
data class SemanticColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
)

val LightSemanticColors = SemanticColors(
    success = Color(0xFF2E7D32),
    successContainer = Color(0xFFD7F2DB),
    onSuccessContainer = Color(0xFF0B3D14),
    warning = Color(0xFF9A5B00),
    warningContainer = Color(0xFFFFE7C2),
    onWarningContainer = Color(0xFF4A2800),
    info = Color(0xFF1D4ED8),
    infoContainer = Color(0xFFDCE7FF),
    onInfoContainer = Color(0xFF0F2A66),
)

val DarkSemanticColors = SemanticColors(
    success = Color(0xFF81C784),
    successContainer = Color(0xFF1B3A22),
    onSuccessContainer = Color(0xFFD7F2DB),
    warning = Color(0xFFFFB74D),
    warningContainer = Color(0xFF4A3314),
    onWarningContainer = Color(0xFFFFE7C2),
    info = Color(0xFF93C5FD),
    infoContainer = Color(0xFF1E2F55),
    onInfoContainer = Color(0xFFDCE7FF),
)

val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }
val LocalThemeMode = staticCompositionLocalOf { ThemeMode.SYSTEM }

/** Akses token semantik: `MaterialTheme.semantic.success`. */
val MaterialTheme.semantic: SemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalSemanticColors.current

enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("system", "Ikuti Sistem"),
    LIGHT("light", "Terang"),
    DARK("dark", "Gelap"),
    AMOLED("amoled", "Hitam AMOLED"),
    ;

    companion object {
        fun fromId(id: String?): ThemeMode =
            entries.firstOrNull { it.id == id?.trim()?.lowercase() } ?: SYSTEM
    }
}
