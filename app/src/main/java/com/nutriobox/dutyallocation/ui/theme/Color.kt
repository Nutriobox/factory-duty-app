package com.nutriobox.dutyallocation.ui.theme

import androidx.compose.ui.graphics.Color

// ---- Core light palette ("stainless-kitchen"): cool off-white, ink, one red accent.
val Canvas = Color(0xFFF6F7F9)
val Surface = Color(0xFFFFFFFF)
val SurfaceMuted = Color(0xFFF0F2F5)
val Hairline = Color(0xFFE6E9EE)
val Ink = Color(0xFF15181C)
val InkMuted = Color(0xFF5B6671)

val Chilli = Color(0xFFE23D28)          // the one bold accent
val ChilliContainer = Color(0xFFFBE3DF)
val OnChilliContainer = Color(0xFF7A1B10)

val Fresh = Color(0xFF1F9D6B)           // "present" / positive counts
val Danger = Color(0xFFD23B3B)

/** One stable soft colour per duty line, cycled by index — tells lines apart at a glance. */
data class DutyColors(val container: Color, val onContainer: Color, val accent: Color)

private val dutyPalette = listOf(
    DutyColors(Color(0xFFFFEBDD), Color(0xFF8A3B12), Color(0xFFE8793C)), // apricot
    DutyColors(Color(0xFFDFF2E6), Color(0xFF1E6B45), Color(0xFF2E9E66)), // mint
    DutyColors(Color(0xFFE1EDFB), Color(0xFF27476F), Color(0xFF3E7AD1)), // sky
    DutyColors(Color(0xFFFBE4EC), Color(0xFF8A2B50), Color(0xFFD55386)), // rose
    DutyColors(Color(0xFFFBF0D4), Color(0xFF7A5A12), Color(0xFFD8A52A)), // butter
    DutyColors(Color(0xFFECE7FB), Color(0xFF4B3A86), Color(0xFF7A63D1)), // lilac
    DutyColors(Color(0xFFDDF1F2), Color(0xFF1C5F63), Color(0xFF2E9AA1)), // teal
    DutyColors(Color(0xFFEFEAE2), Color(0xFF5B4A33), Color(0xFF9B7B4D)), // clay
)

fun dutyColorsFor(index: Int): DutyColors = dutyPalette[((index % dutyPalette.size) + dutyPalette.size) % dutyPalette.size]
