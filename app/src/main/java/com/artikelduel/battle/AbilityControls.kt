package com.artikelduel.battle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artikelduel.domain.AbilityType
import com.artikelduel.domain.MeaningMode
import com.artikelduel.ui.DuelColors as C

val DiamondBlue = Color(0xFF6FD3FF)

fun abilityIcon(type: AbilityType): ImageVector = when (type) {
    AbilityType.NO_DAMAGE -> Icons.Filled.Shield
    AbilityType.MEANING_REVEAL -> Icons.Filled.Translate
    AbilityType.DOUBLE_COMBO -> Icons.Filled.FlashOn
}

/** Round ability button for the bottom corners: icon, charge badge, glow while the effect is active. */
@Composable
fun AbilityButton(type: AbilityType, charges: Int, active: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ring = if (active) C.Amber else if (charges > 0) C.Amber.copy(alpha = 0.75f) else DiamondBlue.copy(alpha = 0.7f)
    Box(modifier.size(64.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.size(56.dp).clip(CircleShape)
                .background(if (active) C.Amber.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.62f))
                .border(if (active) 2.5.dp else 1.5.dp, ring, CircleShape)
                .clickable(enabled = enabled && !active, role = Role.Button, onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon(abilityIcon(type), type.title, tint = if (enabled || active) C.Amber else C.Muted, modifier = Modifier.size(26.dp))
            Text(when (type) { AbilityType.NO_DAMAGE -> "SHIELD"; AbilityType.MEANING_REVEAL -> "MEANING"; AbilityType.DOUBLE_COMBO -> "x2" },
                fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = C.Muted, letterSpacing = 0.5.sp)
        }
        // charges left (blue "+" = the next use costs diamonds)
        Text(if (charges > 0) "$charges" else "+", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
            color = if (charges > 0) Color(0xFF1A0F00) else Color(0xFF06222E),
            modifier = Modifier.align(Alignment.TopEnd).clip(CircleShape)
                .background(if (charges > 0) C.Amber else DiamondBlue).padding(horizontal = 6.dp, vertical = 1.dp))
    }
}

/** Bengali / English / Both quick switch shown on the card while Meaning Reveal is active. */
@Composable
fun MeaningPills(mode: MeaningMode, onPick: (MeaningMode) -> Unit) {
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(MeaningMode.BENGALI to "বাংলা", MeaningMode.ENGLISH to "English", MeaningMode.BOTH to "Both").forEach { (m, label) ->
            val on = m == mode
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF1A0F00) else C.Text,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) C.Amber else Color.Black.copy(alpha = 0.5f))
                    .border(1.dp, C.Amber.copy(alpha = if (on) 1f else 0.5f), RoundedCornerShape(50))
                    .clickable(role = Role.RadioButton) { onPick(m) }.padding(horizontal = 10.dp, vertical = 3.dp))
        }
    }
}

/** Out of charges: quick diamond top-up (10 / 20 / 30 diamonds for one more use). */
@Composable
fun AbilityTopUpDialog(ui: BattleUiState, vm: BattleViewModel) {
    val type = ui.topUp ?: return
    val cost = type.diamondCost
    val can = ui.diamonds >= cost
    AlertDialog(
        onDismissRequest = vm::dismissTopUp,
        containerColor = C.Surface,
        title = { Text("${type.title}: no charges left", color = C.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Buy one more use for $cost diamonds?", color = C.Text)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Diamond, null, tint = DiamondBlue, modifier = Modifier.size(18.dp))
                    Text("You have ${ui.diamonds}", color = C.Muted)
                }
                if (!can) Text("Need ${cost - ui.diamonds} more diamonds (1 per Journey star).", color = C.Danger, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = vm::confirmTopUp, enabled = can) { Text("Buy · $cost", color = if (can) DiamondBlue else C.Muted) }
        },
        dismissButton = { TextButton(onClick = vm::dismissTopUp) { Text("Cancel", color = C.Amber) } },
    )
}
