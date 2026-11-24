package com.artikelduel.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.artikelduel.R
import com.artikelduel.domain.DuelConfig
import com.artikelduel.domain.DuelModifier
import com.artikelduel.domain.Enemy
import com.artikelduel.missions.WeekendPvpCard
import com.artikelduel.ui.DuelColors as C

private val Gold = Color(0xFFF2B35E)
private val Cream = Color(0xFFF3E4CC)
private val Ink = Color(0xFF2A1405)
private val Brown = Color(0xFF5A4030)
private val Serif = FontFamily.Serif
private val TextShadow = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 3f), 8f))

/**
 * Lobby in the dark-fantasy style: castle backdrop, ornate stats panel, Journey / Heroes banners,
 * glowing selection chips and a chevron "Start Duel" button. The gear opens Settings (Sound, Auto read).
 */
@Composable
fun LobbyScreen(
    ui: LobbyUiState, vm: LobbyViewModel, onStart: (DuelConfig) -> Unit, onExit: () -> Unit,
    onOpenShop: () -> Unit = {},
    onOpenJourney: () -> Unit = {},
    onOpenMissions: () -> Unit = {},
    onOpenStore: () -> Unit = {},
) {
    var showSettings by remember { mutableStateOf(false) }
    var lockedNote by remember { mutableStateOf<String?>(null) }       // shown when a locked category chip is tapped

    Box(Modifier.fillMaxSize()) {
        LobbyBackground()
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
            LobbyHeader(onSettings = { showSettings = true }, onStore = onOpenStore, onExit = onExit)
            Spacer(Modifier.height(6.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ui.eventTitle?.let { EventTag("EVENT · $it") }
                ui.stats?.let { st ->
                    OrnatePanel(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Stat(R.drawable.lb_coins, "${st.coins}", "Coins", Modifier.weight(1f)); StatDivider()
                            Stat(R.drawable.lb_xp, "${st.xp}", "XP", Modifier.weight(1f)); StatDivider()
                            Stat(R.drawable.lb_trophy, "${st.highScore}", "Best", Modifier.weight(1f)); StatDivider()
                            Stat(R.drawable.lb_combo, "x${st.bestCombo}", "Combo", Modifier.weight(1f))
                        }
                    }
                }
                EntryBanner(R.drawable.lb_banner_journey, R.drawable.lb_map, "Journey Map",
                    "A1 → B2 stages, 3 stars each, boss gates", onOpenJourney)
                EntryBanner(R.drawable.lb_banner_heroes, R.drawable.lb_heroes, "Heroes",
                    "Unlock & level up characters (Lv. 1-5)", onOpenShop)

                MissionsBanner(ui.claimableMissions, ui.eventTickets, onOpenMissions)
                WeekendPvpCard(ui.eventTickets, ui.pvpEntryCost, ui.pvpSchedule, ui.pvpState, System.currentTimeMillis())

                SectionHeader(R.drawable.lb_cat, "CATEGORY")
                ChipRow(
                    listOf<String?>(null) + ui.categories.sortedBy { if (ui.isCategoryLocked(it)) 1 else 0 },   // unlocked first
                    ui.category, { it ?: "All" },
                    onSelect = { c -> lockedNote = null; vm.setCategory(c) },
                    isLocked = { c -> c != null && ui.isCategoryLocked(c) },
                    onLockedClick = { c -> lockedNote = "\"$c\" is locked. Reach it on the Journey Map to unlock it." },
                )
                lockedNote?.let { Hint(it) }
                SectionHeader(R.drawable.lb_level, "LEVEL")
                ChipRow(
                    listOf<String?>(null) + ui.levels, ui.level, { it ?: "Mixed" },
                    onSelect = { l -> lockedNote = null; vm.setLevel(l) },
                    isLocked = { l -> l != null && ui.isLevelLocked(l) },
                    onLockedClick = { l -> lockedNote = "Level $l isn't unlocked for this category yet. Reach it on the Journey Map." },
                )
                SectionHeader(R.drawable.lb_opp, "OPPONENT")
                ChipRow(Enemy.all, ui.enemy, { it.name }, vm::setEnemy, leading = { if (it.isBoss) R.drawable.ic_boss_crown else null })
                Hint("HP ${ui.enemy.maxHp} • Shield ${ui.enemy.maxShield} • Attack ${ui.enemy.attack}")
                SectionHeader(R.drawable.lb_mode, "MODE")
                ChipRow(DuelModifier.all, ui.modifier, { it.title }, vm::setModifier)
                Hint(ui.modifier.summary)
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(10.dp))
            StartButton { onStart(vm.config()) }
            Spacer(Modifier.height(8.dp))
            PracticeButton(ui.weaknessCount) { onStart(vm.config(DuelModifier.WeaknessRevenge)) }
            Ornament(Modifier.padding(top = 6.dp))
        }
        if (showSettings) SettingsDialog(ui, vm) { showSettings = false }
    }
}

// ───────────────────────────── backdrop + header ─────────────────────────────

/** Castle artwork, darkened below the header so the controls stay readable. */
@Composable
private fun LobbyBackground() {
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.lb_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.10f), 0.16f to Color.Black.copy(alpha = 0.38f),
            0.30f to Color.Black.copy(alpha = 0.88f), 1f to Color(0xFF0B0807).copy(alpha = 0.96f))))
    }
}

@Composable
private fun LobbyHeader(onSettings: () -> Unit, onStore: () -> Unit, onExit: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.lb_quill), null, Modifier.size(58.dp), contentScale = ContentScale.Fit)
        Column(Modifier.weight(1f).padding(start = 6.dp)) {
            Text("Artikel Duel", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Serif, color = Gold, style = TextShadow, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FadeLine(28.dp, reverse = false)
                Text("Der Die Das", fontSize = 20.sp, fontFamily = Serif, color = Gold, style = TextShadow)
                FadeLine(28.dp, reverse = true)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(painterResource(R.drawable.lb_gear), "Settings",
                    Modifier.size(46.dp).clickable(role = Role.Button, onClick = onSettings), contentScale = ContentScale.Fit)
                // Shop: right next to Settings
                Icon(Icons.Filled.Storefront, "Shop", tint = Gold,
                    modifier = Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                        .border(1.5.dp, Gold.copy(alpha = 0.8f), CircleShape).clickable(role = Role.Button, onClick = onStore).padding(9.dp))
            }
            Text("Close", fontSize = 16.sp, fontFamily = Serif, color = Cream, style = TextShadow,
                modifier = Modifier.clickable(role = Role.Button, onClick = onExit).padding(horizontal = 6.dp, vertical = 4.dp))
        }
    }
}

@Composable
private fun FadeLine(width: Dp, reverse: Boolean) {
    val colors = listOf(Gold.copy(alpha = 0.9f), Color.Transparent)
    Box(Modifier.width(width).height(1.dp).background(Brush.horizontalGradient(if (reverse) colors else colors.reversed())))
}

// ───────────────────────────── panels ─────────────────────────────

/** Double gold rim around a dark glass panel. */
@Composable
private fun OrnatePanel(modifier: Modifier, content: @Composable () -> Unit) {
    val outer = RoundedCornerShape(16.dp)
    Box(modifier.clip(outer).background(Color.Black.copy(alpha = 0.58f))
        .border(1.5.dp, Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFF8A5A22))), outer).padding(3.dp)) {
        Box(Modifier.border(0.7.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(13.dp)).padding(horizontal = 6.dp, vertical = 10.dp)) { content() }
    }
}

@Composable
private fun Stat(icon: Int, value: String, label: String, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(icon), null, Modifier.size(32.dp), contentScale = ContentScale.Fit)
        Spacer(Modifier.width(6.dp))
        Column {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream, maxLines = 1)
            Text(label, fontSize = 13.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.85f), maxLines = 1)
        }
    }
}

@Composable
private fun StatDivider() {
    Box(Modifier.width(1.dp).height(40.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Gold.copy(alpha = 0.6f), Color.Transparent))))
}

/** Tappable banner (artwork + gold frame) leading to Journey Map / Heroes. */
@Composable
private fun EntryBanner(bg: Int, icon: Int, title: String, subtitle: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.fillMaxWidth().height(108.dp).clip(shape)
        .border(2.dp, Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFFB8631A))), shape)
        .clickable(role = Role.Button, onClick = onClick)) {
        Image(painterResource(bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))))
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(icon), null, Modifier.width(92.dp).height(80.dp), contentScale = ContentScale.Fit)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold, style = TextShadow, maxLines = 1)
                Text(subtitle, fontSize = 14.sp, fontFamily = Serif, color = Cream, style = TextShadow, maxLines = 2, lineHeight = 17.sp)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Gold, modifier = Modifier.size(32.dp))
        }
    }
}

/** Lobby entry to Missions & Tickets: badge with the number of rewards ready to claim + the Event Ticket balance. */
@Composable
private fun MissionsBanner(claimable: Int, tickets: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.fillMaxWidth().height(110.dp).clip(shape)
        .border(2.dp, Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFFB8631A))), shape)
        .clickable(role = Role.Button, onClick = onClick)) {
        Image(painterResource(R.drawable.lb_banner_missions), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_missions), null, Modifier.size(72.dp), contentScale = ContentScale.Fit)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {               // the banner art is dark on the left: text lives there
                Text("Missions", fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold, style = TextShadow, maxLines = 1)
                Text(
                    if (claimable > 0) "$claimable reward${if (claimable > 1) "s" else ""} ready to claim" else "Daily & weekly rewards · $tickets ticket${if (tickets == 1) "" else "s"}",
                    fontSize = 14.sp, fontFamily = Serif, color = Cream, style = TextShadow, maxLines = 2, lineHeight = 17.sp,
                )
            }
            if (claimable > 0) {
                Text("$claimable", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Ink,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF6FCF7F)).padding(horizontal = 9.dp, vertical = 3.dp))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Gold, modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
private fun EventTag(text: String) {
    Text(text, color = C.Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(C.Amber.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp))
}

// ───────────────────────────── selectors ─────────────────────────────

/** Icon + gold title + a line that fades out with a small diamond on it. */
@Composable
private fun SectionHeader(icon: Int, title: String) {
    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(painterResource(icon), null, Modifier.size(26.dp), contentScale = ContentScale.Fit)
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold, letterSpacing = 0.5.sp)
        Canvas(Modifier.weight(1f).height(10.dp)) {
            val y = size.height / 2f
            drawLine(Brush.horizontalGradient(listOf(Gold.copy(alpha = 0.75f), Gold.copy(alpha = 0.04f))), Offset(0f, y), Offset(size.width, y), 1.2.dp.toPx())
            val cx = size.width * 0.45f
            val d = 4.dp.toPx()
            drawPath(Path().apply { moveTo(cx, y - d); lineTo(cx + d, y); lineTo(cx, y + d); lineTo(cx - d, y); close() }, Gold)
        }
    }
}

@Composable
private fun <T> ChipRow(
    items: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit,
    isLocked: (T) -> Boolean = { false }, onLockedClick: (T) -> Unit = {},
    leading: (T) -> Int? = { null },          // optional drawable shown before the label (boss crown)
) {
    // single scrollable line = compact vertical rhythm, no wrapping chip walls
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 10.dp, horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { item ->
            val locked = isLocked(item)
            Chip(label(item), item == selected && !locked, locked, leading(item)) { if (locked) onLockedClick(item) else onSelect(item) }
        }
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, locked: Boolean = false, leadingRes: Int? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.height(44.dp)
            .then(if (selected) Modifier.drawBehind {          // centred amber glow: no downward offset, nothing clipped at the bottom
                for (i in 1..4) drawRoundRect(C.Amber.copy(alpha = 0.07f), topLeft = Offset(-i * 2.5.dp.toPx(), -i * 2.5.dp.toPx()),
                    size = Size(size.width + i * 5.dp.toPx(), size.height + i * 5.dp.toPx()), cornerRadius = CornerRadius(size.height / 2f + i * 2.5.dp.toPx()))
            } else Modifier)
            .clip(shape)
            .background(if (selected) Color(0xFF2B1A0A) else Color(0xFF211710).copy(alpha = if (locked) 0.6f else 0.92f))
            .border(if (selected) 2.dp else 1.dp, if (selected) C.Amber else Brown.copy(alpha = if (locked) 0.6f else 1f), shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (locked) {
            Icon(Icons.Filled.Lock, "Locked", tint = Cream.copy(alpha = 0.55f), modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        if (leadingRes != null) {
            Image(painterResource(leadingRes), null, Modifier.size(26.dp), contentScale = ContentScale.Fit)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, fontSize = 17.sp, fontFamily = Serif,
            color = when { selected -> Gold; locked -> Cream.copy(alpha = 0.45f); else -> Cream },
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

@Composable
private fun Hint(text: String) = Text(text, fontSize = 15.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.9f))

// ───────────────────────────── actions ─────────────────────────────

/** Hexagonal "arrow" ends for the primary button. */
private class ChevronShape(private val tip: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = with(density) { tip.toPx() }
        return Outline.Generic(Path().apply {
            moveTo(0f, size.height / 2f); lineTo(t, 0f); lineTo(size.width - t, 0f); lineTo(size.width, size.height / 2f)
            lineTo(size.width - t, size.height); lineTo(t, size.height); close()
        })
    }
}

@Composable
private fun StartButton(onClick: () -> Unit) {
    val shape = ChevronShape(26.dp)
    Box(
        Modifier.fillMaxWidth().height(68.dp).shadow(16.dp, shape, ambientColor = C.Amber, spotColor = C.Amber).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFFF59E3D), Color(0xFFD9741B))))
            .border(2.dp, Color(0xFFFFE2A8), shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(R.drawable.lb_combo), null, Modifier.size(38.dp), contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(Ink))
            Text("Start Duel", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Serif, color = Ink)
        }
    }
}

@Composable
private fun PracticeButton(weaknessCount: Int, onClick: () -> Unit) {
    val enabled = weaknessCount > 0
    val shape = RoundedCornerShape(12.dp)
    val tint = if (enabled) Gold else Cream.copy(alpha = 0.45f)
    Box(
        Modifier.fillMaxWidth().height(52.dp).clip(shape).background(Color.Black.copy(alpha = 0.62f))
            .border(1.5.dp, if (enabled) Gold else Brown, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.TrackChanges, null, tint = tint, modifier = Modifier.size(26.dp))
            Text(if (enabled) "Practice Weaknesses ($weaknessCount)" else "Practice Weaknesses · none yet",
                fontSize = 20.sp, fontFamily = Serif, color = tint, maxLines = 1)
        }
    }
}

/** Thin gold rule with a diamond in the middle. */
@Composable
private fun Ornament(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val y = size.height / 2f
        val cx = size.width / 2f
        val d = 6.dp.toPx()
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, Gold.copy(alpha = 0.8f))), Offset(0f, y), Offset(cx - d * 1.6f, y), 1.2.dp.toPx())
        drawLine(Brush.horizontalGradient(listOf(Gold.copy(alpha = 0.8f), Color.Transparent)), Offset(cx + d * 1.6f, y), Offset(size.width, y), 1.2.dp.toPx())
        drawPath(Path().apply { moveTo(cx, y - d); lineTo(cx + d, y); lineTo(cx, y + d); lineTo(cx - d, y); close() }, Gold)
    }
}

// ───────────────────────────── settings ─────────────────────────────

/** Gear menu: for now Sound and Auto read (both remembered between sessions). */
@Composable
private fun SettingsDialog(ui: LobbyUiState, vm: LobbyViewModel, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier.clip(shape).background(Color(0xFF16100C)).border(1.5.dp, Gold.copy(alpha = 0.8f), shape).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(painterResource(R.drawable.lb_gear), null, Modifier.size(34.dp), contentScale = ContentScale.Fit)
                Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold)
            }
            SettingRow("Sound", "Effects and haptics in battle", ui.soundOn, vm::setSound)
            SettingRow("Auto read", "Speak every new card automatically", ui.autoRead, vm::setAutoRead)
            TextButton(onDismiss, Modifier.align(Alignment.End)) { Text("Done", color = Gold, fontFamily = Serif, fontSize = 17.sp) }
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = Serif, color = Cream)
            Text(subtitle, fontSize = 13.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.7f))
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(
            checkedThumbColor = Ink, checkedTrackColor = C.Amber, uncheckedThumbColor = Cream, uncheckedTrackColor = Color(0xFF3A2A20)))
    }
}
