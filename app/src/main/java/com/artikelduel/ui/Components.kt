package com.artikelduel.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artikelduel.ui.DuelColors as C

@Composable
internal fun StatBar(label: String, value: Int, max: Int, color: Color, modifier: Modifier = Modifier) {
    val frac by animateFloatAsState(if (max == 0) 0f else value.toFloat() / max, tween(300), label = "bar")
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.sp, color = C.Muted, fontWeight = FontWeight.Medium)
            Text("$value/$max", fontSize = 12.sp, color = C.Text, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(.10f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(color))
        }
    }
}

/** Pill-shaped control with icon. active = filled tint; disabled = muted. 44dp min height (thumb-friendly). */
@Composable
internal fun ActionPill(
    icon: ImageVector, label: String, accent: Color,
    active: Boolean = false, enabled: Boolean = true, pulsing: Boolean = false,
    minHeight: Dp = 44.dp,
    onClick: () -> Unit,
) {
    val pulse by rememberInfiniteTransition(label = "pill").animateFloat(
        1f, 0.35f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "pillAlpha")
    val shape = RoundedCornerShape(50)
    val border = when { !enabled -> C.Border; active -> accent; else -> accent.copy(.6f) }
    Row(
        Modifier.heightIn(min = minHeight).clip(shape)
            .background(if (active) accent.copy(.22f) else C.Surface)
            .border(1.5.dp, border, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = if (enabled) accent else C.Muted.copy(.6f),
            modifier = Modifier.size(20.dp).graphicsLayer { alpha = if (pulsing) pulse else 1f })
        Text(label, color = if (enabled) C.Text else C.Muted.copy(.7f), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}
