package com.artikelduel.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object DuelColors {
    val Bg = Color(0xFF120E0C)
    val Surface = Color(0xFF181310)
    val Card = Color(0xFF211A16)
    val Border = Color(0xFF3A2F28)
    val Amber = Color(0xFFF59E3D)
    val AmberDeep = Color(0xFFE88D2A)
    val Der = Color(0xFF5B9CF5)
    val Die = Color(0xFFF06292)
    val Das = Color(0xFFF5C542)
    val Danger = Color(0xFFEF5350)
    val Heal = Color(0xFF66BB6A)
    val Text = Color(0xFFF3E9E0)
}

/** Maps a Choice.colorKey to a color; unknown keys (other content packs) fall back to amber. */
fun choiceColor(key: String): Color = when (key) {
    "der" -> DuelColors.Der
    "die" -> DuelColors.Die
    "das" -> DuelColors.Das
    else -> DuelColors.Amber
}

@Composable
fun DuelTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = DuelColors.Amber, onPrimary = Color(0xFF1A0F00),
        background = DuelColors.Bg, surface = DuelColors.Surface, surfaceVariant = DuelColors.Card,
        onSurface = DuelColors.Text, onBackground = DuelColors.Text, outline = DuelColors.Border,
    ),
    content = content,
)
