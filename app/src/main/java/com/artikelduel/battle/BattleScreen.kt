package com.artikelduel.battle

import com.artikelduel.domain.AbilityType
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.artikelduel.feedback.rememberDuelFeedback
import com.artikelduel.ui.LandscapeImmersiveEffect
import com.artikelduel.ui.DuelColors as C

/**
 * Landscape battle arena entry point.
 *  - enters landscape + immersive on show, restores both on exit
 *  - pauses the card timer while backgrounded / while the leave dialog is open
 *  - routes the ViewModel's one-shot cues to sound + haptics
 */
@Composable
fun BattleRoute(vm: BattleViewModel, onExit: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var confirmLeave by remember { mutableStateOf(false) }

    LandscapeImmersiveEffect()

    val feedback = rememberDuelFeedback(ui.soundOn)
    val latestFeedback by rememberUpdatedState(feedback)
    LaunchedEffect(vm) { vm.cues.collect { latestFeedback.onCue(it) } }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.setPaused(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.setPaused(confirmLeave) }
    LaunchedEffect(confirmLeave) { vm.setPaused(confirmLeave) }

    val leave = { vm.abandon(); onExit() }
    BackHandler { if (ui.result != null || ui.error != null) leave() else confirmLeave = true }

    Surface(Modifier.fillMaxSize(), color = C.Bg, contentColor = C.Text) {
        BattleArena(ui, vm, onLeaveRequest = { confirmLeave = true }, onExit = leave)
        if (confirmLeave) {
            AlertDialog(
                onDismissRequest = { confirmLeave = false },
                containerColor = C.Card, titleContentColor = C.Text, textContentColor = C.Muted,
                title = { Text("Leave duel?", fontWeight = FontWeight.Bold) },
                text = { Text("Your progress in this duel will be lost.") },
                confirmButton = { TextButton({ confirmLeave = false; leave() }) { Text("Leave", color = C.Danger) } },
                dismissButton = { TextButton({ confirmLeave = false }) { Text("Stay", color = C.Amber) } },
            )
        }
    }
}

/**
 * Three zones, drawn in layers:
 *   [world background] -> [UI: left HUD | center card | right HUD] -> [fighters + FX] -> [vignette] -> [overlays]
 * Fighters sit ABOVE the card layer so slashes baked into attack frames can sweep across the center;
 * sprites never intercept touches. Shake is applied to the world and fighter layers only, never to the
 * buttons, so tap targets stay still.
 */
@Composable
private fun BattleArena(ui: BattleUiState, vm: BattleViewModel, onLeaveRequest: () -> Unit, onExit: () -> Unit) {
    val shake = rememberArenaShake(ui.hit)
    val shakeMod = Modifier.graphicsLayer { translationX = shake.x; translationY = shake.y }
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight

        // ── arena geometry (all derived from screen size; the sprite canvas comes from SpriteMetrics) ──
        fun px(d: Dp) = with(density) { d.toPx() }
        val arena = ArenaMapping(px(w), px(h))                   // bg_battle_arena crop -> screen
        val charH = h * 0.52f                                    // idle body height of a normal fighter
        val cH = charH / SpriteMetrics.CHAR_FRAC                 // sprite canvas height
        val cW = cH * SpriteMetrics.ASPECT
        val groundY = with(density) { arena.y(ArenaMetrics.RING_L.y).toDp() }        // fighters stand on the painted rune rings
        val playerFootX = with(density) { arena.x(ArenaMetrics.RING_L.x).toDp() }
        val enemyFootX = with(density) { arena.x(ArenaMetrics.RING_R.x).toDp() } + w * ui.enemyAsset.shiftXFrac   // per-enemy nudge
        val eScale = ui.enemyAsset.scale                         // bosses are drawn larger
        val ecH = cH * eScale
        val ecW = cW * eScale
        val pLeft = playerFootX - cW * SpriteMetrics.FOOT_FRAC
        val pTop = groundY - cH * SpriteMetrics.GROUND_FRAC
        val eLeft = enemyFootX - ecW * (1f - SpriteMetrics.FOOT_FRAC)
        val eTop = groundY - ecH * SpriteMetrics.GROUND_FRAC

        val playerHand = Offset(px(playerFootX + charH * 0.30f), px(groundY - charH * 0.55f))
        val playerChest = Offset(px(playerFootX), px(groundY - charH * 0.55f))
        val enemyHand = Offset(px(enemyFootX - charH * eScale * 0.30f), px(groundY - charH * eScale * 0.55f))
        val enemyChest = Offset(px(enemyFootX - charH * eScale * 0.05f), px(groundY - charH * eScale * 0.55f))
        val playerHead = Offset(px(playerFootX), px(groundY - charH * 0.85f))
        val enemyHead = Offset(px(enemyFootX), px(groundY - charH * eScale * 0.85f))

        // 1 ─ world background
        Box(Modifier.fillMaxSize().then(shakeMod)) { ArenaBackground(arena, ui.player.accent, ui.enemyAsset.accent) }

        // 2 ─ UI zones: left HUD | center | right HUD
        val centerW = (w * 0.42f).coerceIn(300.dp, 400.dp)
        val hudW = ((w - centerW) / 2f - 46.dp).coerceAtLeast(120.dp)
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 6.dp, vertical = 6.dp)) {
            CenterPanel(ui, vm, Modifier.align(Alignment.TopCenter).width(centerW).fillMaxHeight())
            PlayerHud(ui, vm, Modifier.align(Alignment.TopStart).padding(start = 40.dp, top = 2.dp).width(hudW))
            EnemyHud(ui, Modifier.align(Alignment.TopEnd).padding(end = 40.dp, top = 2.dp).width(hudW))
            // premium abilities in the bottom corners (only when the equipped hero can use them)
            ui.ability(AbilityType.NO_DAMAGE)?.let {
                AbilityButton(AbilityType.NO_DAMAGE, it.charges, ui.noDamageArmed, ui.inputEnabled,
                    Modifier.align(Alignment.BottomStart).padding(start = 44.dp, bottom = 6.dp)) { vm.useAbility(AbilityType.NO_DAMAGE) }
            }
            ui.ability(AbilityType.MEANING_REVEAL)?.let {
                AbilityButton(AbilityType.MEANING_REVEAL, it.charges, ui.meaningRevealed, ui.inputEnabled,
                    Modifier.align(Alignment.BottomEnd).padding(end = 44.dp, bottom = 6.dp)) { vm.useAbility(AbilityType.MEANING_REVEAL) }
            }
            IconButton(onLeaveRequest, Modifier.align(Alignment.TopStart).size(40.dp)) {
                Icon(Icons.Filled.Close, "Leave duel", tint = C.Text)
            }
            IconButton(vm::toggleSound, Modifier.align(Alignment.TopEnd).size(40.dp)) {
                Icon(if (ui.soundOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    if (ui.soundOn) "Mute sound and haptics" else "Unmute", tint = if (ui.soundOn) C.Text else C.Muted)
            }
        }

        // 3 ─ fighters + combat effects (shaken together with the world)
        Box(Modifier.fillMaxSize().then(shakeMod)) {
            FighterSprite(
                Side.Player, ui.player.sprites, ui.playerPose, ui.playerLunging, ui.playerDown, ui.hit,
                ui.player.accent, cW, cH, lungeDistance = w * 0.07f, modifier = Modifier.offset(pLeft, pTop))
            FighterSprite(
                Side.Enemy, ui.enemyAsset.sprites, ui.enemyPose, ui.enemyLunging, ui.enemyDown, ui.hit,
                ui.enemyAsset.accent, ecW, ecH, lungeDistance = w * 0.07f, modifier = Modifier.offset(eLeft, eTop))

            val proj = ui.projectile
            val fromEnemy = proj?.from == Side.Enemy
            ProjectileLayer(
                proj, from = if (fromEnemy) enemyHand else playerHand, to = if (fromEnemy) playerChest else enemyChest,
                accent = if (fromEnemy) ui.enemyAsset.accent else ui.player.accent)
            val hitPlayer = ui.hit?.target == Side.Player
            ImpactBurst(ui.hit, at = if (hitPlayer) playerChest else enemyChest,
                tint = if (hitPlayer) C.Danger else C.Amber)

            ui.floats.forEach { f ->
                key(f.id) { FloatingNumber(f, if (f.side == Side.Enemy) enemyHead else playerHead, vm::onFloatExpired) }
            }
        }

        // 4 ─ red damage vignette / crit flash
        DamageVignette(ui.hit)

        // 5 ─ overlays
        if (ui.loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = C.Amber)
        }
        ui.error?.let { msg ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(msg, color = C.Text)
                    Button(onExit) { Text("Back to Lobby") }
                }
            }
        }
        AbilityTopUpDialog(ui, vm)
        BattleSummary(ui, vm, onExit)
    }
}
