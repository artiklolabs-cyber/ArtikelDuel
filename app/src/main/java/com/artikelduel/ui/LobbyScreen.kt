package com.artikelduel.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artikelduel.domain.DuelConfig
import com.artikelduel.domain.DuelModifier
import com.artikelduel.domain.Enemy
import com.artikelduel.ui.DuelColors as C

@Composable
fun LobbyScreen(
    ui: LobbyUiState, vm: LobbyViewModel, onStart: (DuelConfig) -> Unit, onExit: () -> Unit,
    onOpenShop: () -> Unit = {},
    onOpenJourney: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Artikel Duel", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = C.Amber)
                Text("Der Die Das", fontSize = 13.sp, color = C.Muted)
            }
            TextButton(onExit) { Text("Close", color = C.Muted) }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ui.eventTitle?.let { Tag("EVENT · $it", C.Amber) }
            ui.stats?.let { st ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Card)
                    .border(1.dp, C.Border, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    MiniStat("Coins", "${st.coins}"); MiniStat("XP", "${st.xp}")
                    MiniStat("Best", "${st.highScore}"); MiniStat("Combo", "x${st.bestCombo}")
                }
            }
            EntryCard(Icons.Filled.Map, "Journey Map", "A1 → B2 stages, 3 stars each, boss gates", highlight = true, onClick = onOpenJourney)
            EntryCard(Icons.Filled.Shield, "Heroes", "Unlock & level up characters (Lv. 1-5)", onClick = onOpenShop)
            ChipRow("Category", listOf<String?>(null) + ui.categories, ui.category, { it ?: "All" }, vm::setCategory)
            ChipRow("Level", listOf<String?>(null) + ui.levels, ui.level, { it ?: "Mixed" }, vm::setLevel)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ChipRow("Opponent", Enemy.all, ui.enemy, { if (it.isBoss) "👑 ${it.name}" else it.name }, vm::setEnemy)
                Text("HP ${ui.enemy.maxHp} · Shield ${ui.enemy.maxShield} · Attack ${ui.enemy.attack}",
                    fontSize = 12.sp, color = C.Muted)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ChipRow("Mode", DuelModifier.all, ui.modifier, { it.title }, vm::setModifier)
                Text(ui.modifier.summary, fontSize = 12.sp, color = C.Muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ onStart(vm.config()) }, Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)) {
                Text("Start Duel", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
            OutlinedButton({ onStart(vm.config(DuelModifier.WeaknessRevenge)) }, Modifier.fillMaxWidth().height(48.dp),
                enabled = ui.weaknessCount > 0, shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (ui.weaknessCount > 0) C.Amber else C.Border)) {
                Text(if (ui.weaknessCount > 0) "Practice Weaknesses (${ui.weaknessCount})" else "Practice Weaknesses · none yet",
                    color = if (ui.weaknessCount > 0) C.Amber else C.Muted)
            }
        }
    }
}

/** Tappable card leading to another screen (Journey Map, Character Shop). */
@Composable
private fun EntryCard(icon: ImageVector, title: String, subtitle: String, highlight: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (highlight) C.Amber.copy(alpha = 0.12f) else C.Card)
            .border(if (highlight) 1.5.dp else 1.dp, C.Amber.copy(alpha = if (highlight) 0.9f else 0.6f), shape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = C.Amber)
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = C.Text)
            Text(subtitle, fontSize = 12.sp, color = C.Muted)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = C.Muted)
    }
}

@Composable
private fun <T> ChipRow(title: String, items: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title.uppercase(), fontSize = 11.sp, letterSpacing = 1.sp, color = C.Muted, fontWeight = FontWeight.SemiBold)
        // Single scrollable line = compact vertical rhythm, no wrapping chip walls.
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { item -> Chip(label(item), item == selected) { onSelect(item) } }
        }
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.height(36.dp).clip(shape)
            .background(if (selected) C.Amber.copy(.18f) else C.Card)
            .border(1.dp, if (selected) C.Amber else C.Border, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 14.sp, color = if (selected) C.Amber else C.Text,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun Tag(text: String, color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(.16f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MiniStat(label: String, value: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, fontWeight = FontWeight.Bold, color = C.Text, fontSize = 16.sp)
    Text(label, fontSize = 11.sp, color = C.Muted)
}
