package com.artikelduel.battle

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artikelduel.domain.EnemyIntent
import com.artikelduel.domain.GUARD_SHIELD_GAIN
import com.artikelduel.ui.StatBar
import com.artikelduel.ui.DuelColors as C

/** Left zone HUD: name + equipped-character selector, HP, Focus (combo progress). */
@Composable
fun PlayerHud(ui: BattleUiState, vm: BattleViewModel, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("You", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = C.Text)
            CharacterChip(ui, vm)
        }
        StatBar("HP", ui.playerHp, ui.playerMaxHp, C.Heal, Modifier.fillMaxWidth())
        StatBar("Focus  x${ui.multiplier}", ui.focus, ui.focusMax, C.Amber, Modifier.fillMaxWidth())
    }
}

/** Equipped-character hook: lists the catalog; locked heroes (Step 2) show their price and stay disabled. */
@Composable
private fun CharacterChip(ui: BattleUiState, vm: BattleViewModel) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    Box {
        Row(
            Modifier.clip(shape).background(C.Surface).border(1.dp, ui.player.accent.copy(alpha = 0.7f), shape)
                .clickable(enabled = ui.phase == BattlePhase.IDLE && ui.result == null) { open = true }
                .padding(start = 8.dp, end = 2.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(ui.player.accent))
            Spacer(Modifier.width(6.dp))
            Text(ui.player.displayName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = C.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 104.dp))
            Icon(Icons.Filled.ArrowDropDown, "Change character", tint = C.Muted, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            ui.characters.forEach { c ->
                DropdownMenuItem(
                    text = { Text(if (c.unlocked) c.displayName else "${c.displayName} · ${c.price} coins") },
                    enabled = c.unlocked,
                    onClick = { vm.selectCharacter(c.id); open = false },
                    leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(c.accent)) },
                )
            }
        }
    }
}

/** Right zone HUD: enemy / boss name, HP, Shield (if any) and the Next-intent cue. */
@Composable
fun EnemyHud(ui: BattleUiState, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (ui.enemy.isBoss) Text("BOSS", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color0,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(C.Amber).padding(horizontal = 6.dp, vertical = 2.dp))
            Text(ui.enemy.name, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = C.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        StatBar("HP", ui.enemyHp, ui.enemy.maxHp, C.Danger, Modifier.fillMaxWidth())
        if (ui.enemy.maxShield > 0) StatBar("Shield", ui.enemyShield, ui.enemy.maxShield, C.Der, Modifier.fillMaxWidth())
        AnimatedContent(ui.intent to ui.intentDamage, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "intent") { (i, d) ->
            IntentChip(i, d)
        }
    }
}

private val Color0 = androidx.compose.ui.graphics.Color(0xFF1A0F00)

@Composable
private fun IntentChip(intent: EnemyIntent, dmg: Int) {
    val (icon, color, text) = when (intent) {
        EnemyIntent.Strike -> Triple(Icons.Filled.Bolt, C.Amber, "Strike −$dmg")
        EnemyIntent.Heavy -> Triple(Icons.Filled.Warning, C.Danger, "Heavy −$dmg")
        EnemyIntent.Guard -> Triple(Icons.Filled.Shield, C.Der, "Guard +$GUARD_SHIELD_GAIN")
    }
    Row(Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f))
        .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("NEXT", fontSize = 9.sp, letterSpacing = 1.sp, color = C.Muted, fontWeight = FontWeight.Bold)
        Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
        Text(text, fontSize = 12.sp, color = C.Text, fontWeight = FontWeight.Bold)
    }
}
