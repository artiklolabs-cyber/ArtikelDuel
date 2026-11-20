@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.artikelduel.ui

import android.speech.tts.TextToSpeech
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.artikelduel.domain.*
import java.util.Locale
import kotlin.math.roundToInt
import com.artikelduel.ui.DuelColors as C

/** Entry composable. Host it standalone or from an Event route. */
@Composable
fun DuelRoute(vm: DuelViewModel, onExit: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val speak = rememberSpeaker(ui.speechLocale)
    Box(Modifier.fillMaxSize().background(C.Bg).systemBarsPadding()) {
        AnimatedContent(ui.stage == Stage.Setup, label = "stage") { setup ->
            if (setup) SetupScreen(ui, vm, onExit) else BattleScreen(ui, vm, speak)
        }
        if (ui.stage == Stage.Summary) ui.duel?.result?.let { r ->
            SummarySheet(r, ui.choices, ui.duel!!.enemy,
                onAgain = vm::startDuel, onWeak = vm::practiceWeaknesses, onClose = vm::backToSetup)
        }
        ui.message?.let {
            AlertDialog(onDismissRequest = vm::dismissMessage,
                confirmButton = { TextButton(vm::dismissMessage) { Text("OK") } }, text = { Text(it) })
        }
    }
}

// ───────────────────────── Setup ─────────────────────────

@Composable
private fun SetupScreen(ui: DuelUiState, vm: DuelViewModel, onExit: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Artikel Duel", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = C.Amber)
                Text("Der Die Das", color = C.Text.copy(.6f))
            }
            TextButton(onExit) { Text("Close") }
        }
        ui.stats?.let {
            Text("🪙 ${it.coins}   ⭐ ${it.xp} XP   🏆 ${it.highScore}   🔥 x${it.bestCombo}", color = C.Text.copy(.7f))
        }
        ChipRow("Category", listOf<String?>(null) + ui.categories, ui.category, { it ?: "All" }, vm::setCategory)
        ChipRow("Level", listOf<String?>(null) + ui.levels, ui.level, { it ?: "Mixed" }, vm::setLevel)
        ChipRow("Opponent", Enemy.all, ui.enemy, { it.name }, vm::setEnemy)
        ChipRow("Mode", DuelModifier.all, ui.modifier, { it.title }, vm::setModifier)
        Spacer(Modifier.weight(1f))
        Button(vm::startDuel, Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) {
            Text("Start Duel", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        OutlinedButton(vm::practiceWeaknesses, Modifier.fillMaxWidth().height(52.dp),
            enabled = ui.weaknessCount > 0, shape = RoundedCornerShape(16.dp)) {
            Text("Practice Weaknesses (${ui.weaknessCount})")
        }
    }
}

@Composable
private fun <T> ChipRow(title: String, items: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = C.Text.copy(.6f))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { item ->
                FilterChip(item == selected, { onSelect(item) }, label = { Text(label(item)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = C.Amber.copy(.2f), selectedLabelColor = C.Amber))
            }
        }
    }
}

// ───────────────────────── Battle ─────────────────────────

private data class FloatText(val id: Long, val text: String, val color: Color, val onEnemy: Boolean)

@Composable
private fun BattleScreen(ui: DuelUiState, vm: DuelViewModel, speak: (String) -> Unit) {
    val s = ui.duel ?: return
    val card = s.card ?: return
    val inFeedback = s.phase == Phase.Feedback
    val event = s.lastEvent

    // Floating numbers
    val floats = remember { mutableStateListOf<FloatText>() }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(event?.id) {
        when (event) {
            is DuelEvent.EnemyHit -> {
                is DuelEvent.EnemyHit -> {
    val total = event.hpDamage + event.shieldDamage
    floats += FloatText(event.id, "-$total", C.Amber, true)
    if (event.shieldBroken) floats += FloatText(event.id + 1_000_000, "SHIELD BROKEN", C.Der, true)
    if (event.heal > 0) floats += FloatText(event.id + 2_000_000, "+${event.heal}", C.Heal, false)
                }
                if (event.shieldBroken) floats += FloatText(event.id + 1_000_000, "SHIELD BROKEN", C.Der, true)
                if (event.heal > 0) floats += FloatText(event.id + 2_000_000, "+${event.heal}", C.Heal, false)
            }
            is DuelEvent.PlayerHit -> {
                floats += FloatText(event.id, "-${event.damage}", C.Danger, false)
                shake.snapTo(26f)
                shake.animateTo(0f, spring(dampingRatio = 0.15f, stiffness = Spring.StiffnessHigh))
            }
            null -> Unit
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Top bar
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(vm::backToSetup) { Text("✕", color = C.Text.copy(.7f)) }
                Spacer(Modifier.weight(1f))
                s.duelTimeLeftMs.takeIf { ui.modifier.duelTimeMs != null }?.let {
                    Text("⏱ ${it / 1000}s  ", color = C.Text.copy(.8f))
                }
                Text("Score ${s.score}", fontWeight = FontWeight.Bold, color = C.Amber)
            }
            // Enemy
            Column(Modifier.clip(RoundedCornerShape(16.dp)).background(C.Card)
                .border(1.dp, C.Border, RoundedCornerShape(16.dp)).padding(12.dp)) {
                Text(s.enemy.name + if (s.enemy.isBoss) " 👑" else "", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                StatBar("HP", s.enemyHp, s.enemy.maxHp, C.Danger)
                if (s.enemy.maxShield > 0) {
                    Spacer(Modifier.height(6.dp))
                    StatBar("Shield", s.enemyShield, s.enemy.maxShield, C.Der)
                }
            }
            // Combo + timer
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ComboBadge(s.combo, s.multiplier)
                val frac = (s.cardTimeLeftMs.toFloat() / s.cardTimeTotalMs).coerceIn(0f, 1f)
                LinearProgressIndicator({ frac }, Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = if (frac < .25f) C.Danger else C.Amber, trackColor = Color.White.copy(.08f))
            }
            // Word card
            val flash by animateColorAsState(
                when {
                    inFeedback && event is DuelEvent.PlayerHit -> C.Danger
                    inFeedback && event is DuelEvent.EnemyHit -> C.Heal
                    else -> C.Border
                }, label = "flash")
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .offset { IntOffset(shake.value.roundToInt(), 0) }
                    .clip(RoundedCornerShape(20.dp)).background(C.Card)
                    .border(2.dp, flash, RoundedCornerShape(20.dp)).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (inFeedback) {
                        val correct = ui.choices.first { it.id == card.correctChoiceId }
                        Text(correct.label + " ", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = choiceColor(correct.colorKey))
                    }
                    Text(card.prompt, fontSize = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
                TextButton({ speak(card.audioText) }) { Text("🔊 Listen", color = C.Amber) }
                Spacer(Modifier.height(8.dp))
                AnimatedVisibility(s.hintRevealed || inFeedback) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        card.hints["en"]?.let { Text(it, color = C.Text.copy(.85f), fontSize = 18.sp) }
                        card.hints["bn"]?.let { Text(it, color = C.Amber, fontSize = 18.sp) }
                    }
                }
                if (!s.hintRevealed && !inFeedback && ui.modifier.hintsEnabled)
                    OutlinedButton(vm::hint, shape = RoundedCornerShape(12.dp)) { Text("💡 Hint") }
            }
            // Answer buttons
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ui.choices.forEach { ch ->
                    val st = when {
                        !inFeedback -> ChoiceState.Idle
                        ch.id == card.correctChoiceId -> ChoiceState.Correct
                        (event as? DuelEvent.PlayerHit)?.chosenId == ch.id -> ChoiceState.Wrong
                        else -> ChoiceState.Dimmed
                    }
                    ChoiceButton(ch, st, !inFeedback, { vm.answer(ch.id) }, Modifier.weight(1f))
                }
            }
            // Player
            StatBar("You", s.playerHp, s.playerMaxHp, C.Heal)
        }
        // Floating numbers overlay
        floats.forEach { f ->
            key(f.id) {
                FloatingNumber(f, Modifier.align(if (f.onEnemy) Alignment.TopCenter else Alignment.BottomCenter)
                    .padding(top = 140.dp, bottom = 40.dp)) { floats.remove(f) }
            }
        }
    }
}

private enum class ChoiceState { Idle, Correct, Wrong, Dimmed }

@Composable
private fun ChoiceButton(choice: Choice, state: ChoiceState, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val base = choiceColor(choice.colorKey)
    val container by animateColorAsState(when (state) {
        ChoiceState.Correct -> base.copy(.45f)
        ChoiceState.Wrong -> C.Danger.copy(.4f)
        ChoiceState.Dimmed -> base.copy(.05f)
        ChoiceState.Idle -> base.copy(.14f)
    }, label = "choice")
    Surface(onClick, modifier.height(76.dp), enabled = enabled, shape = RoundedCornerShape(18.dp), color = container,
        border = BorderStroke(1.5.dp, if (state == ChoiceState.Dimmed) C.Border else base)) {
        Box(contentAlignment = Alignment.Center) {
            Text(choice.label, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = base)
        }
    }
}

@Composable
private fun ComboBadge(combo: Int, mult: Int) {
    AnimatedContent(combo, transitionSpec = {
        (scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn()) togetherWith fadeOut()
    }, label = "combo") { c ->
        if (c >= 2) Box(Modifier.clip(RoundedCornerShape(50)).background(C.Amber).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text("🔥 $c  x$mult", color = Color(0xFF1A0F00), fontWeight = FontWeight.ExtraBold)
        } else Spacer(Modifier.width(1.dp))
    }
}

@Composable
private fun StatBar(label: String, value: Int, max: Int, color: Color) {
    val frac by animateFloatAsState(if (max == 0) 0f else value.toFloat() / max, tween(300), label = "bar")
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.sp, color = C.Text.copy(.7f))
            Text("$value/$max", fontSize = 12.sp, color = C.Text.copy(.7f))
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(.08f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(color))
        }
    }
}

@Composable
private fun FloatingNumber(f: FloatText, modifier: Modifier, onDone: () -> Unit) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(f.id) { p.animateTo(1f, tween(900)); onDone() }
    Text(f.text, color = f.color, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp,
        modifier = modifier.offset(y = (-70 * p.value).dp).alpha(1f - p.value))
}

// ───────────────────────── Summary ─────────────────────────

@Composable
private fun SummarySheet(r: DuelResult, choices: List<Choice>, enemy: Enemy,
                         onAgain: () -> Unit, onWeak: () -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onClose, containerColor = C.Card) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(when (r.outcome) {
                Outcome.Victory -> "Victory over ${enemy.name}!"
                Outcome.Defeat -> "Defeated…"
                Outcome.TimeUp -> "Time's up!"
            }, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = C.Amber)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("Accuracy", "${r.accuracy}%"); Stat("Max combo", "x${r.maxCombo}"); Stat("Score", "${r.score}")
            }
            Text("🪙 +${r.coins}    ⭐ +${r.xp} XP", color = C.Text.copy(.85f))
            if (r.missed.isNotEmpty()) {
                Text("Missed words", style = MaterialTheme.typography.labelLarge, color = C.Text.copy(.6f))
                LazyColumn(Modifier.heightIn(max = 200.dp)) {
                    items(r.missed, key = { it.id }) { c ->
                        val ch = choices.first { it.id == c.correctChoiceId }
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text(ch.label, color = choiceColor(ch.colorKey), fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
                            Text(c.prompt, Modifier.weight(1f))
                            Text(c.hints["en"].orEmpty(), color = C.Text.copy(.6f))
                        }
                    }
                }
            }
            Button(onAgain, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) { Text("Duel Again") }
            if (r.missed.isNotEmpty())
                OutlinedButton(onWeak, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) { Text("Practice Weaknesses") }
            TextButton(onClose, Modifier.align(Alignment.CenterHorizontally)) { Text("Back to menu") }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    Text(label, fontSize = 12.sp, color = C.Text.copy(.6f))
}

// ───────────────────────── TTS hook ─────────────────────────

/** Swap for pre-recorded audio from the main app by changing only this function. */
@Composable
fun rememberSpeaker(localeTag: String): (String) -> Unit {
    val ctx = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    val tts = remember { TextToSpeech(ctx) { ready = it == TextToSpeech.SUCCESS } }
    LaunchedEffect(ready, localeTag) { if (ready) tts.language = Locale.forLanguageTag(localeTag) }
    DisposableEffect(Unit) { onDispose { tts.shutdown() } }
    return { text -> if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "duel") }
}
