package com.karakas.ayna

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Mor = Color(0xFF4F46E5)
val KoyuMor = Color(0xFF1E1B6B)
val Turkuaz = Color(0xFF14B8A6)

/** Kopyalara verilebilecek renkler (ilk ikisi marka renkleri). */
val RENKLER = listOf(0xFF4F46E5, 0xFF14B8A6, 0xFFF59E0B, 0xFFEF4444, 0xFF22C55E, 0xFFEC4899, 0xFF0EA5E9, 0xFF64748B)

@Composable
fun AynaTema(icerik: @Composable () -> Unit) {
    val renkler = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFFA5B4FC), onPrimary = KoyuMor, secondary = Turkuaz, primaryContainer = KoyuMor)
    } else {
        lightColorScheme(primary = Mor, secondary = Turkuaz, primaryContainer = Color(0xFFE0E7FF), onPrimaryContainer = KoyuMor)
    }
    MaterialTheme(colorScheme = renkler, content = icerik)
}
