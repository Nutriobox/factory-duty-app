package com.nutriobox.dutyallocation.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Light only — this is a daytime factory-floor tool.
private val LightColors = lightColorScheme(
    primary = Chilli,
    onPrimary = Color.White,
    primaryContainer = ChilliContainer,
    onPrimaryContainer = OnChilliContainer,
    secondary = Ink,
    onSecondary = Color.White,
    secondaryContainer = SurfaceMuted,
    onSecondaryContainer = Ink,
    tertiary = Fresh,
    onTertiary = Color.White,
    background = Canvas,
    onBackground = Ink,
    surface = Surface,
    onSurface = Ink,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = InkMuted,
    outline = Hairline,
    outlineVariant = Hairline,
    error = Danger,
    onError = Color.White,
)

@Composable
fun DutyTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            // Light background → dark status-bar icons.
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = true
        }
    }
    MaterialTheme(
        colorScheme = LightColors,
        typography = DutyTypography,
        content = content
    )
}
