package com.rishu.therishuapp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SagePrimary = Color(0xFF517A53)
private val SageOnPrimary = Color(0xFFFFFFFF)
private val SagePrimaryContainer = Color(0xFFD6E8D7)
private val SageSecondary = Color(0xFF4E6851)
private val SurfaceBg = Color(0xFFF8FAF8)

private val AppColorScheme = lightColorScheme(
    primary = SagePrimary,
    onPrimary = SageOnPrimary,
    primaryContainer = SagePrimaryContainer,
    onPrimaryContainer = Color(0xFF132A15),
    secondary = SageSecondary,
    background = SurfaceBg,
    surface = Color.White
)

@Composable
fun TheRishuAppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        content = content
    )
}
