package com.artikelduel.battle

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.artikelduel.domain.Choice
import com.artikelduel.domain.DuelCard
import com.artikelduel.feedback.SpeechState
import com.artikelduel.ui.ActionPill
import com.artikelduel.ui.choiceColor
import com.artikelduel.ui.CategoryBadge
import com.artikelduel.ui.DuelColors as C
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Center zone: status bar (Time / Combo / Score), word card with Listen + Hint, der/die/das buttons. */
@Composable
fun CenterPanel(ui: BattleUiState, vm: BattleViewModel, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StatusBar(ui, vm)
        WordCard(ui, vm, Modifier.weight(1f))
        ArticleRow(ui, vm)
    }
}

// ───────────────────────── Status bar ─────────────────────────

@Composable
private fun StatusBar(ui: BattleUiState, vm: BattleViewModel) {
    val timer by vm.timer.collectAsStateWithLifecycle()      // 20 Hz: isolated here so only this bar recomposes
    val secs = ceil(timer.cardLeftMs / 1000.0).toInt()
    val frac = (timer.cardLeftMs.toFloat() / timer.cardTotalMs).coerceIn(0f, 1f)
    val urgent = frac < 0.25f && ui.phase == BattlePhase.IDLE && ui.result == null
    val score by animateIntAsState(ui.score, tween(350), label = "score")

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            StatPill(Icons.Filled.Timer, "TIME", buildString {
                append("${secs}s"); timer.duelLeftMs?.let { append(" · ${ceil(it / 1000.0).toInt()}s") }
            }, if (urgent) C.Danger else C.Amber)
            ComboBadge(ui.combo, ui.multiplier)
            StatPill(Icons.Filled.Star, "SCORE", "$score", C.Amber)
        }
        LinearProgressIndicator({ frac }, Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
            color = if (urgent) C.Danger else C.Amber, trackColor = Color.White.copy(alpha = 0.10f))
    }
}

@Composable
private fun StatPill(icon: ImageVector, label: String, value: String, tint: Color) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(C.Surface).border(1.dp, C.Border, RoundedCornerShape(50))
        .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
        Text(label, fontSize = 10.sp, letterSpacing = 0.8.sp, color = C.Muted, fontWeight = FontWeight.SemiBold)
        Text(value, fontSize = 14.sp, color = C.Text, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

@Composable
private fun ComboBadge(combo: Int, mult: Int) {
    AnimatedContent((combo >= 3) to mult, transitionSpec = {
        (scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn()) togetherWith fadeOut()
    }, label = "combo") { (hot, m) ->
        if (hot) Row(Modifier.clip(RoundedCornerShape(50)).background(C.Amber).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.LocalFireDepartment, null, tint = Color(0xFF1A0F00), modifier = Modifier.size(16.dp))
            Text("x$m Combo", color = Color(0xFF1A0F00), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        } else StatPill(Icons.Filled.LocalFireDepartment, "COMBO", "x$m", C.Muted)
    }
}

// ───────────────────────── Word card ─────────────────────────

@Composable
private fun WordCard(ui: BattleUiState, vm: BattleViewModel, modifier: Modifier) {
    val card = ui.card
    val missed = ui.lastRoundCorrect == false
    val showPanel = ui.hintOpen || missed                    // after a miss the meaning is always revealed
    val shape = RoundedCornerShape(18.dp)
    val border by animateColorAsState(when (ui.lastRoundCorrect) {
        false -> C.Danger
        true -> C.Heal
        null -> C.Border
    }, tween(150), label = "cardBorder")

    Box(modifier.fillMaxWidth().clip(shape).background(C.CardDeep).border(2.dp, border, shape)) {
        if (card != null) Column(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // focal area: (true article on a miss) + noun + tags
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                val correct = ui.choices.firstOrNull { it.id == ui.correctChoiceId }
                AnimatedVisibility(missed && correct != null, enter = fadeIn() + scaleIn(), exit = fadeOut()) {
                    Text(correct?.label.orEmpty(), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                        color = correct?.let { choiceColor(it.colorKey) } ?: C.Text)
                }
                Text(card.prompt, color = C.Text, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                    fontSize = when { card.prompt.length > 12 -> 30.sp; card.prompt.length > 9 -> 36.sp; else -> 44.sp },
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                AnimatedVisibility(!showPanel) {
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CategoryBadge(card.category, card.iconKey, 22.dp)
                        Tag(card.level, C.Amber)
                        Tag(card.category, C.Muted, Modifier.weight(1f, fill = false))   // long names ellipsize, never widen the card
                    }
                }
            }

            AnimatedVisibility(showPanel,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically() + fadeOut()) { HintPanel(card) }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                ListenPill(ui.speech, vm::listen)
                when {
                    !ui.hintsEnabled -> ActionPill(Icons.Filled.Lock, "Hints off", C.Muted, enabled = false, minHeight = 38.dp) {}
                    else -> ActionPill(
                        if (showPanel) Icons.Filled.Check else Icons.Filled.Lightbulb,
                        if (showPanel) "Hint shown" else "Hint", C.Amber,
                        active = showPanel, enabled = ui.phase == BattlePhase.IDLE && !missed, minHeight = 38.dp,
                        onClick = vm::toggleHint)
                }
            }
        }
    }
}

@Composable
private fun ListenPill(state: SpeechState, onClick: () -> Unit) {
    val up = Icons.AutoMirrored.Filled.VolumeUp
    val off = Icons.AutoMirrored.Filled.VolumeOff
    when (state) {
        SpeechState.Initializing -> ActionPill(up, "Loading…", C.Amber, pulsing = true, minHeight = 38.dp, onClick = onClick)
        SpeechState.Ready -> ActionPill(up, "Listen", C.Amber, minHeight = 38.dp, onClick = onClick)
        SpeechState.Speaking -> ActionPill(up, "Speaking…", C.Amber, active = true, pulsing = true, minHeight = 38.dp, onClick = onClick)
        SpeechState.Unsupported -> ActionPill(off, "No German voice", C.Muted, enabled = false, minHeight = 38.dp) {}
        SpeechState.Error -> ActionPill(off, "Audio unavailable", C.Muted, enabled = false, minHeight = 38.dp) {}
    }
}

@Composable
private fun HintPanel(card: DuelCard) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.Surface).border(1.dp, C.Border, shape)
        .padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        card.hints["en"]?.let { HintLine("EN", it, C.Text) }
        card.hints["bn"]?.let { HintLine("বাংলা", it, C.Amber) }
        card.hints["plural"]?.let { HintLine("PLURAL", it, C.Text) }
        card.hints["note"]?.let { HintLine("CLUE", it, C.Text) }
        if (card.hints.isEmpty()) Text("No hint for this word.", color = C.Muted, fontSize = 13.sp)
    }
}

@Composable
private fun HintLine(label: String, text: String, color: Color) = Row(
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(label, Modifier.width(44.dp), fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold, color = C.Muted)
    Text(text, fontSize = 16.sp, color = color, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Tag(text: String, color: Color, modifier: Modifier = Modifier) = Text(text, color = color, fontSize = 11.sp,
    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
    modifier = modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
        .padding(horizontal = 8.dp, vertical = 2.dp))

// ───────────────────────── der / die / das ─────────────────────────

private enum class ArticleState { Idle, Correct, Wrong, Dimmed }

@Composable
private fun ArticleRow(ui: BattleUiState, vm: BattleViewModel) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ui.choices.forEach { ch ->
            val st = when {
                ui.correctChoiceId == null -> ArticleState.Idle
                ch.id == ui.correctChoiceId -> ArticleState.Correct
                ch.id == ui.wrongChoiceId -> ArticleState.Wrong
                else -> ArticleState.Dimmed
            }
            ArticleButton(ch, st, ui.inputEnabled, { vm.answer(ch.id) }, Modifier.weight(1f))
        }
    }
}

/** Thumb-sized (62dp) answer button: accent border/tint, press-scale, green pulse on the true article, red shake when wrong. */
@Composable
private fun ArticleButton(choice: Choice, state: ArticleState, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val base = choiceColor(choice.colorKey)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shake = remember { Animatable(0f) }
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0.5f, 1f, infiniteRepeatable(tween(450), RepeatMode.Reverse),
        label = "pulseA")
    LaunchedEffect(state) {
        if (state == ArticleState.Wrong) { shake.snapTo(18f); shake.animateTo(0f, spring(0.2f, Spring.StiffnessHigh)) }
    }
    val scale by animateFloatAsState(
        when { pressed -> 0.93f; state == ArticleState.Correct -> 1.05f; else -> 1f },
        spring(Spring.DampingRatioMediumBouncy), label = "scale")
    val container by animateColorAsState(when {
        state == ArticleState.Correct -> C.Heal.copy(alpha = 0.30f)
        state == ArticleState.Wrong -> C.Danger.copy(alpha = 0.32f)
        state == ArticleState.Dimmed -> base.copy(alpha = 0.05f)
        pressed -> base.copy(alpha = 0.34f)
        else -> base.copy(alpha = 0.14f)
    }, tween(120), label = "container")
    val border = when (state) {
        ArticleState.Correct -> C.Heal.copy(alpha = pulse)
        ArticleState.Wrong -> C.Danger
        ArticleState.Dimmed -> C.Border
        ArticleState.Idle -> base
    }
    Surface(onClick, modifier.height(62.dp).offset { IntOffset(shake.value.roundToInt(), 0) }
        .graphicsLayer { scaleX = scale; scaleY = scale },
        enabled = enabled, shape = RoundedCornerShape(16.dp), color = container,
        border = BorderStroke(2.dp, border), interactionSource = source) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            when (state) {
                ArticleState.Correct -> Icon(Icons.Filled.Check, null, tint = C.Heal, modifier = Modifier.size(20.dp))
                ArticleState.Wrong -> Icon(Icons.Filled.Close, null, tint = C.Danger, modifier = Modifier.size(20.dp))
                else -> Unit
            }
            if (state == ArticleState.Correct || state == ArticleState.Wrong) Spacer(Modifier.width(4.dp))
            Text(choice.label, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold,
                color = when (state) { ArticleState.Dimmed -> base.copy(alpha = 0.45f); ArticleState.Idle -> base; else -> C.Text })
        }
    }
}
