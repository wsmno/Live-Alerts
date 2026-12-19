package com.coloros.fluidcloud.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object FluidColors {
    val Background = Color(0xFF07080A)
    val Surface = Color(0xFF121419)
    val SurfaceElevated = Color(0xFF1A1D24)
    val Border = Color(0x22FFFFFF)
    val SpecularTop = Color(0x38FFFFFF)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFA8B0BF)
    val AccentBlue = Color(0xFF4D9BFF)
    val Emerald = Color(0xFF19D18B)
    val Amber = Color(0xFFFF9F2E)
    val Coral = Color(0xFFFF4D5E)
    val SwiggyOrange = Color(0xFFFC8019)
}

private val FluidColorScheme = darkColorScheme(
    primary = FluidColors.AccentBlue,
    secondary = FluidColors.Emerald,
    background = FluidColors.Background,
    surface = FluidColors.Surface,
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onBackground = FluidColors.TextPrimary,
    onSurface = FluidColors.TextPrimary
)

@Composable
fun FluidCloudTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FluidColorScheme,
        content = content
    )
}
