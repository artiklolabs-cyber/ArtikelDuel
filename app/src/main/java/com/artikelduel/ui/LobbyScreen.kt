package com.artikelduel.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.artikelduel.R
import com.artikelduel.domain.DuelConfig
import com.artikelduel.domain.DuelModifier
import com.artikelduel.domain.Enemy
import com.artikelduel.missions.WeekendPvpCard
import com.artikelduel.ui.DuelColors as C

private val Gold = Color(0xFFF5B83D)
private val GoldDeep = Color(0xFFB8631A)
private val Cream = Color(0xFFF3E4CC)
private val Ink = Color(0xFF2A1405)
private val Brown = Color(0xFF5A4030)
private val Navy = Color(0xFF0B0D26)
private val PanelBg = Color(0xFF0B0D26).copy(alpha = 0.84f)
private val Serif = FontFamily.Serif
private val TextShadow = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 3f), 8f))
private val GoldRim get() = Brush.verticalGradient(listOf(Color(0xFFFFC857), GoldDeep))

/**
 * Landscape lobby (the app now starts rotated): top bar with trophy + coins / diamonds / tickets / best, mail, settings and close;
 * left navigation; PVP Arena banner; Filter (Category / Level / Opponent / Mode) with Journey / Heroes / Missions cards;
 * bottom bar with Start Duel and Practice Weakness.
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
    var showMail by remember { mutableStateOf(false) }
    var showExit by remember { mutableStateOf(false) }
    var showPvp by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }         // shown in the filter panel when a locked option is tapped

    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.lobby_bg_night), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.42f)))))
        Column(Modifier.fillMaxSize().displayCutoutPadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
            TopBar(ui, onStore = onOpenStore, onMail = { showMail = true }, onSettings = { showSettings = true }, onClose = { showExit = true })
            Spacer(Modifier.height(8.dp))
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SideNav(Modifier.width(110.dp).fillMaxHeight(), onJourney = onOpenJourney, onHeroes = onOpenShop,
                    onMissions = onOpenMissions, onPvp = { showPvp = true })
                PvpBanner(Modifier.fillMaxHeight().aspectRatio(4f / 3f)) { showPvp = true }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterPanel(ui, vm, note, { note = it }, Modifier.weight(1.1f).fillMaxWidth())
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HubCard(R.drawable.lb_map, "Journey Map", "Explore", Modifier.weight(1f).fillMaxHeight(), onClick = onOpenJourney)
                        HubCard(R.drawable.lb_heroes, "Heroes", "View Heroes", Modifier.weight(1f).fillMaxHeight(), onClick = onOpenShop)
                        HubCard(R.drawable.ic_missions, "Missions", "Take Mission", Modifier.weight(1f).fillMaxHeight(),
                            badge = ui.claimableMissions, onClick = onOpenMissions)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().height(72.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SkillsBanner(Modifier.weight(1.25f).fillMaxHeight())
                StartButton(Modifier.weight(0.95f).fillMaxHeight()) { onStart(vm.config()) }
                PracticeButton(ui.weaknessCount, Modifier.weight(0.8f).fillMaxHeight()) { onStart(vm.config(DuelModifier.WeaknessRevenge)) }
            }
        }
        if (showSettings) SettingsDialog(ui, vm) { showSettings = false }
        if (showMail) MailDialog(ui.welcomeClaimed, onClaim = vm::claimWelcome) { showMail = false }
        if (showPvp) PvpDialog(ui) { showPvp = false }
        if (showExit) ExitDialog(onExit = onExit) { showExit = false }
    }
}

// ───────────────────────────── top bar ─────────────────────────────

@Composable
private fun TopBar(ui: LobbyUiState, onStore: () -> Unit, onMail: () -> Unit, onSettings: () -> Unit, onClose: () -> Unit) {
    val st = ui.stats
    Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Image(painterResource(R.drawable.lb_quill), null, Modifier.size(40.dp), contentScale = ContentScale.Fit)
        Column(Modifier.padding(end = 6.dp)) {
            Text("artikel", fontSize = 12.sp, fontStyle = FontStyle.Italic, fontFamily = Serif, color = Cream, style = TextShadow, lineHeight = 13.sp)
            Text("duel", fontSize = 20.sp, fontStyle = FontStyle.Italic, fontWeight = FontWeight.ExtraBold, fontFamily = Serif, color = Gold, style = TextShadow, lineHeight = 20.sp)
        }
        StatPill(R.drawable.lb_coins, fmt(st?.coins ?: 0))                                           // coins: no "+"
        StatPill(R.drawable.ic_diamond, fmt(st?.diamonds ?: 0), onPlus = onStore)                    // diamonds: "+" opens the Store
        StatPill(R.drawable.ic_event_ticket, "×${ui.eventTickets}")
        StatPill(R.drawable.ic_boss_crown, fmt(st?.highScore ?: 0))                                  // best score
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(40.dp).clickable(role = Role.Button, onClick = onMail), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.ic_mail), "Mail", Modifier.size(36.dp), contentScale = ContentScale.Fit)
            if (!ui.welcomeClaimed) Text("1", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).clip(CircleShape).background(Color(0xFFE5302B)).padding(horizontal = 5.dp, vertical = 1.dp))
        }
        Image(painterResource(R.drawable.ic_store), "Store", Modifier.size(36.dp).clickable(role = Role.Button, onClick = onStore), contentScale = ContentScale.Fit)
        Image(painterResource(R.drawable.lb_gear), "Settings", Modifier.size(36.dp).clickable(role = Role.Button, onClick = onSettings), contentScale = ContentScale.Fit)
        Box(Modifier.size(36.dp).clip(CircleShape).background(Navy.copy(alpha = 0.85f)).border(1.8.dp, Gold, CircleShape)
            .clickable(role = Role.Button, onClick = onClose), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Close, "Close", tint = Cream, modifier = Modifier.size(22.dp))
        }
    }
}

private fun fmt(n: Int) = "%,d".format(n)

@Composable
private fun StatPill(icon: Int, value: String, onPlus: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.height(32.dp).clip(shape).background(Navy.copy(alpha = 0.88f)).border(1.2.dp, Gold.copy(alpha = 0.45f), shape).padding(start = 4.dp, end = if (onPlus == null) 12.dp else 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Image(painterResource(icon), null, Modifier.size(24.dp), contentScale = ContentScale.Fit)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Cream, maxLines = 1)
        if (onPlus != null) Box(Modifier.size(26.dp).clip(CircleShape).background(Navy).border(1.4.dp, Gold, CircleShape)
            .clickable(role = Role.Button, onClick = onPlus), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, "Add", tint = Gold, modifier = Modifier.size(17.dp))
        }
    }
}

// ───────────────────────────── navigation + banner ─────────────────────────────

@Composable
private fun SideNav(modifier: Modifier, onJourney: () -> Unit, onHeroes: () -> Unit, onMissions: () -> Unit, onPvp: () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.SpaceEvenly) {
        NavItem(R.drawable.nav_home, "Home", selected = true) {}
        NavItem(R.drawable.nav_map, "Journey Map", onClick = onJourney)
        NavItem(R.drawable.nav_heroes, "Heroes", onClick = onHeroes)
        NavItem(R.drawable.nav_missions, "Missions", onClick = onMissions)
        NavItem(R.drawable.nav_pvp, "PVP Arena", onClick = onPvp)
    }
}

@Composable
private fun NavItem(icon: Int, label: String, selected: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().height(42.dp).clip(shape)
            .then(if (selected) Modifier.background(Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFFF59E3D)))).border(1.5.dp, Color(0xFFFFE2A8), shape) else Modifier)
            .clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(painterResource(icon), null, Modifier.size(26.dp), contentScale = ContentScale.Fit)
        Text(label, fontSize = 12.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Ink else Cream, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = if (selected) TextStyle.Default else TextShadow)
    }
}

/** Big PVP Arena artwork with an "Enter Now" button; the card with tickets and schedule opens in a dialog. */
@Composable
private fun PvpBanner(modifier: Modifier, onEnter: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    BoxWithConstraints(modifier.clip(shape).border(2.dp, GoldRim, shape).clickable(role = Role.Button, onClick = onEnter)) {
        Image(painterResource(R.drawable.lobby_pvp_banner), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)    // box is 4:3 like the art: nothing is cut
        val btnW = 138.dp
        val btnH = 34.dp
        // right under "Prove your skills!": the art's tagline is centred at ~68% of the width, ~73% of the height
        Row(
            Modifier.offset(x = maxWidth * 0.68f - btnW / 2, y = maxHeight * 0.79f).width(btnW).height(btnH).clip(RoundedCornerShape(50))
                .background(Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFFF59E3D)))).border(1.5.dp, Color(0xFFFFE2A8), RoundedCornerShape(50)),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Text("Enter Now", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Ink, modifier = Modifier.size(20.dp))
        }
    }
}

// ───────────────────────────── filter + hub cards ─────────────────────────────

private class DropOption(val text: String, val selected: Boolean, val locked: Boolean = false, val leading: Int? = null, val onPick: () -> Unit)

@Composable
private fun FilterPanel(ui: LobbyUiState, vm: LobbyViewModel, note: String?, setNote: (String?) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(shape).background(PanelBg).border(1.6.dp, GoldRim, shape).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Filter", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Cream)
            ui.eventTitle?.let {
                Text("EVENT · $it", color = C.Amber, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).padding(start = 8.dp).clip(RoundedCornerShape(8.dp)).background(C.Amber.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 2.dp))
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.height(28.dp).clip(RoundedCornerShape(50)).border(1.2.dp, Cream.copy(alpha = 0.55f), RoundedCornerShape(50))
                .clickable(role = Role.Button) { setNote(null); vm.resetFilters() }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Filled.Refresh, null, tint = Cream, modifier = Modifier.size(15.dp))
                Text("Reset", fontSize = 12.sp, color = Cream)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val cats = listOf<String?>(null) + ui.categories.sortedBy { if (ui.isCategoryLocked(it)) 1 else 0 }     // unlocked first
            FilterDropdown(R.drawable.lb_cat, "Category", ui.category ?: "All", Modifier.weight(1f), cats.map { c ->
                val locked = c != null && ui.isCategoryLocked(c)
                DropOption(c ?: "All", c == ui.category && !locked, locked) {
                    if (locked) setNote("\"$c\" is locked. Reach it on the Journey Map to unlock it.") else { setNote(null); vm.setCategory(c) }
                }
            })
            val levels = listOf<String?>(null) + ui.levels
            FilterDropdown(R.drawable.lb_level, "Level", ui.level ?: "Mixed", Modifier.weight(1f), levels.map { l ->
                val locked = l != null && ui.isLevelLocked(l)
                DropOption(l ?: "Mixed", l == ui.level && !locked, locked) {
                    if (locked) setNote("Level $l isn't unlocked for this category yet. Reach it on the Journey Map.") else { setNote(null); vm.setLevel(l) }
                }
            })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterDropdown(R.drawable.lb_opp, "Opponent", ui.enemy.name, Modifier.weight(1f), Enemy.all.map { e ->
                DropOption(e.name, e == ui.enemy, leading = if (e.isBoss) R.drawable.ic_boss_crown else null) { setNote(null); vm.setEnemy(e) }
            })
            FilterDropdown(R.drawable.lb_mode, "Mode", ui.modifier.title, Modifier.weight(1f), DuelModifier.all.map { m ->
                DropOption(m.title, m == ui.modifier) { setNote(null); vm.setModifier(m) }
            })
        }
        Text(note ?: "${ui.enemy.name}: HP ${ui.enemy.maxHp} • Shield ${ui.enemy.maxShield} • Attack ${ui.enemy.attack}",
            fontSize = 10.sp, color = if (note != null) Gold else Cream.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FilterDropdown(icon: Int, label: String, value: String, modifier: Modifier, options: List<DropOption>) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().height(34.dp).clip(shape).background(Color(0xFF12152F)).border(1.dp, Cream.copy(alpha = 0.18f), shape)
                .clickable(role = Role.DropdownList) { open = true }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Image(painterResource(icon), null, Modifier.size(18.dp), contentScale = ContentScale.Fit)
            Text(label, fontSize = 11.sp, color = Cream.copy(alpha = 0.8f), maxLines = 1)
            Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Cream, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            Icon(Icons.Filled.KeyboardArrowDown, null, tint = Gold, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(open, { open = false }, Modifier.background(Color(0xFF14172F)).heightIn(max = 260.dp)) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (o.locked) Icon(Icons.Filled.Lock, "Locked", tint = Cream.copy(alpha = 0.5f), modifier = Modifier.size(14.dp))
                            o.leading?.let { Image(painterResource(it), null, Modifier.size(18.dp), contentScale = ContentScale.Fit) }
                            Text(o.text, fontSize = 14.sp, color = when { o.selected -> Gold; o.locked -> Cream.copy(alpha = 0.45f); else -> Cream },
                                fontWeight = if (o.selected) FontWeight.Bold else FontWeight.Normal)
                        }
                    },
                    onClick = { open = false; o.onPick() },
                )
            }
        }
    }
}

@Composable
private fun HubCard(icon: Int, title: String, action: String, modifier: Modifier, badge: Int = 0, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.clip(shape).background(PanelBg).border(1.6.dp, GoldRim, shape).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Cream, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp, start = 4.dp, end = 4.dp))
        Box(Modifier.weight(1f).fillMaxWidth().padding(4.dp), contentAlignment = Alignment.Center) {
            Image(painterResource(icon), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            if (badge > 0) Text("$badge", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Ink,
                modifier = Modifier.align(Alignment.TopEnd).clip(CircleShape).background(Color(0xFF6FCF7F)).padding(horizontal = 6.dp, vertical = 1.dp))
        }
        Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).padding(vertical = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text(action, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Cream, maxLines = 1)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Cream, modifier = Modifier.size(15.dp))
        }
    }
}

// ───────────────────────────── bottom bar ─────────────────────────────

@Composable
private fun SkillsBanner(modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Box(modifier.clip(shape).border(1.6.dp, GoldRim, shape)) {
        Image(painterResource(R.drawable.lobby_skills_banner), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.78f), Color.Black.copy(alpha = 0.45f), Color.Transparent))))
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(painterResource(R.drawable.lb_trophy), null, Modifier.size(46.dp), contentScale = ContentScale.Fit)
            Column {
                Text("Improve Your Skills", fontSize = 18.sp, fontStyle = FontStyle.Italic, fontWeight = FontWeight.ExtraBold, color = Gold, style = TextShadow, maxLines = 1)
                Text("Climb the leaderboard!", fontSize = 12.sp, fontStyle = FontStyle.Italic, color = Cream, style = TextShadow, maxLines = 1)
            }
        }
    }
}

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
private fun StartButton(modifier: Modifier, onClick: () -> Unit) {
    val shape = ChevronShape(18.dp)
    Box(
        modifier.shadow(14.dp, shape, ambientColor = C.Amber, spotColor = C.Amber).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFFF59E3D), Color(0xFFD9741B))))
            .border(2.dp, Color(0xFFFFE2A8), shape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(painterResource(R.drawable.nav_pvp), null, Modifier.size(34.dp), contentScale = ContentScale.Fit)
            Text("Start Duel", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Ink, maxLines = 1)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Ink, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun PracticeButton(weaknessCount: Int, modifier: Modifier, onClick: () -> Unit) {
    val enabled = weaknessCount > 0
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.clip(shape)
            .background(Brush.verticalGradient(if (enabled) listOf(Color(0xFF6A4DFF), Color(0xFF3B22C9)) else listOf(Color(0xFF2A2750), Color(0xFF1C1A3A))))
            .border(1.6.dp, if (enabled) Color(0xFFB9A8FF) else Brown, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Filled.TrackChanges, null, tint = if (enabled) Color.White else Cream.copy(alpha = 0.45f), modifier = Modifier.size(30.dp))
        Column(Modifier.weight(1f)) {
            Text("Practice", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (enabled) Color.White else Cream.copy(alpha = 0.5f), maxLines = 1)
            Text(if (enabled) "Weakness ($weaknessCount)" else "Weakness · none", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = if (enabled) Color.White else Cream.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (enabled) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

// ───────────────────────────── dialogs ─────────────────────────────

@Composable
private fun DialogPanel(onDismiss: () -> Unit, width: Dp = 420.dp, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier.widthIn(max = width).fillMaxWidth(0.9f).heightIn(max = 330.dp).clip(shape).background(Color(0xFF10132B)).border(1.5.dp, Gold.copy(alpha = 0.8f), shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
        )
    }
}

/** Mailbox: one welcome mail with the one-time 1000 diamond gift. */
@Composable
private fun MailDialog(claimed: Boolean, onClaim: () -> Unit, onDismiss: () -> Unit) {
    DialogPanel(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(R.drawable.ic_mail), null, Modifier.size(40.dp), contentScale = ContentScale.Fit)
            Text("Mailbox", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Gold, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.Close, "Close", tint = Cream, modifier = Modifier.size(26.dp).clickable(role = Role.Button, onClick = onDismiss))
        }
        val shape = RoundedCornerShape(12.dp)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).clip(shape).background(Color.Black.copy(alpha = 0.35f)).border(1.dp, Cream.copy(alpha = 0.2f), shape).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Welcome, duelist!", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Cream)
            Text("Willkommen bei Artikel Duel! Win duels to master der, die and das, climb the Journey Map and unlock heroes. " +
                "Here is a gift to start your adventure — good luck!", fontSize = 13.sp, color = Cream.copy(alpha = 0.9f), lineHeight = 18.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(painterResource(R.drawable.ic_diamond), null, Modifier.size(34.dp), contentScale = ContentScale.Fit)
                Text("1,000 Diamonds", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Gold, modifier = Modifier.weight(1f))
                Text(if (claimed) "Claimed ✓" else "Claim", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = if (claimed) Cream.copy(alpha = 0.6f) else Ink,
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(Brush.verticalGradient(if (claimed) listOf(Color(0xFF2A2D4A), Color(0xFF2A2D4A)) else listOf(Color(0xFFFFC857), Color(0xFFF59E3D))))
                        .clickable(enabled = !claimed, role = Role.Button, onClick = onClaim).padding(horizontal = 18.dp, vertical = 8.dp))
            }
        }
    }
}

/** The PVP Arena: Weekend PvP card (tickets, schedule, state). */
@Composable
private fun PvpDialog(ui: LobbyUiState, onDismiss: () -> Unit) {
    DialogPanel(onDismiss, width = 520.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PVP Arena", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Gold, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.Close, "Close", tint = Cream, modifier = Modifier.size(26.dp).clickable(role = Role.Button, onClick = onDismiss))
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            WeekendPvpCard(ui.eventTickets, ui.pvpEntryCost, ui.pvpSchedule, ui.pvpState, System.currentTimeMillis())
        }
    }
}

@Composable
private fun ExitDialog(onExit: () -> Unit, onDismiss: () -> Unit) {
    DialogPanel(onDismiss, width = 360.dp) {
        Text("Leave Artikel Duel?", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Gold)
        Text("Your progress is saved.", fontSize = 14.sp, color = Cream.copy(alpha = 0.85f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onDismiss) { Text("Stay", color = Gold, fontSize = 16.sp) }
            TextButton(onExit) { Text("Exit", color = Color(0xFFFF7A6B), fontSize = 16.sp) }
        }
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
