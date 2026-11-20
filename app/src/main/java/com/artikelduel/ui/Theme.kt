package com.artikelduel.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object DuelColors {
    val Bg = Color(0xFF120E0C)
    val Surface = Color(0xFF181310)
    val CardDeep = Color(0xFF1C1512)
    val Card = Color(0xFF221915)
    val Border = Color(0xFF4A3B32)
    val Amber = Color(0xFFF59E3D)
    val AmberDeep = Color(0xFFE88D2A)
    val Der = Color(0xFF6AA8FF)
    val Die = Color(0xFFF77AA3)
    val Das = Color(0xFFF7CC4A)
    val Danger = Color(0xFFFF6B63)
    val Heal = Color(0xFF6FCF7F)
    val Text = Color(0xFFF7F3EE)      // primary text: crisp, high contrast on Card / CardDeep
    val Muted = Color(0xFFC9BFB6)     // secondary text: still > 7:1 on the card surface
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
        background = DuelColors.Bg, onBackground = DuelColors.Text,
        surface = DuelColors.Surface, onSurface = DuelColors.Text,
        surfaceVariant = DuelColors.Card, onSurfaceVariant = DuelColors.Muted,
        outline = DuelColors.Border,
    ),
    content = content,
)
