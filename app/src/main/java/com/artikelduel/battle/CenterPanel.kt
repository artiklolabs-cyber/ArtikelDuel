package com.artikelduel.battle

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.artikelduel.data.categoryKey
import com.artikelduel.domain.ArticleHints
import com.artikelduel.domain.AbilityType
import com.artikelduel.domain.MeaningMode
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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        StatusBar(ui, vm)
        // compact card: height = what is left, width follows a portrait ratio and stays centred
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            WordCard(ui, vm, Modifier.fillMaxHeight().aspectRatio(0.9f, matchHeightConstraintsFirst = true))
        }
        ActionRow(ui, vm)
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
            AutoReadPill(ui.autoRead, vm::toggleAutoRead)
        }
        LinearProgressIndicator({ frac }, Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
            color = if (urgent) C.Danger else C.Amber, trackColor = Color.White.copy(alpha = 0.10f))
    }
}

/** Top-bar switch: when on, every new card is read aloud automatically (remembered between sessions). */
@Composable
private fun AutoReadPill(on: Boolean, onClick: () -> Unit) {
    val tint = if (on) Color(0xFF1A0F00) else C.Muted
    Row(Modifier.clip(RoundedCornerShape(50)).background(if (on) C.Amber else C.Surface)
        .border(1.dp, if (on) C.Amber else C.Border, RoundedCornerShape(50))
        .clickable(role = Role.Switch, onClick = onClick).padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Icons.AutoMirrored.Filled.VolumeUp, "Auto read", tint = tint, modifier = Modifier.size(15.dp))
        Text("AUTO", fontSize = 10.sp, letterSpacing = 0.8.sp, color = tint, fontWeight = FontWeight.ExtraBold)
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
    val showPanel = ui.hintOpen                              // the Hint button (plural) is the only thing that opens the panel
    val shape = RoundedCornerShape(20.dp)
    val border by animateColorAsState(when (ui.lastRoundCorrect) {
        false -> C.Danger
        true -> C.Heal
        null -> C.Amber
    }, tween(150), label = "cardBorder")
    Box(
        modifier.fillMaxWidth()
            .drawBehind {                                                    // soft glowing frame
                val r = CornerRadius(20.dp.toPx())
                drawRoundRect(border.copy(alpha = 0.08f), cornerRadius = r, style = Stroke(14.dp.toPx()))
                drawRoundRect(border.copy(alpha = 0.16f), cornerRadius = r, style = Stroke(6.dp.toPx()))
            }
            .clip(shape)
            // plain see-through glass: the arena stays visible behind the word
            .background(Brush.verticalGradient(listOf(Color(0xFF1C1512).copy(alpha = 0.50f), Color(0xFF120E0C).copy(alpha = 0.34f))))
            .border(1.5.dp, border.copy(alpha = 0.85f), shape),
    ) {

        if (card != null) BoxWithConstraints(Modifier.fillMaxSize()) {
            val textW = (maxWidth - 24.dp).value                      // usable width for the noun, in dp
            Tag(card.level, C.Amber, Modifier.align(Alignment.TopStart).padding(10.dp))

            Column(
                Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // focal area: (true article on a miss) + noun + English + Bengali
                Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    val correct = ui.choices.firstOrNull { it.id == ui.correctChoiceId }
                    AnimatedVisibility(missed && correct != null, enter = fadeIn() + scaleIn(), exit = fadeOut()) {
                        Text(correct?.label.orEmpty(), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif,
                            color = correct?.let { choiceColor(it.colorKey) } ?: C.Text, style = SHADOW)
                    }
                    Text(card.prompt, color = Color.White, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif,
                        textAlign = TextAlign.Center, style = SHADOW,
                        fontSize = (textW / (card.prompt.length * 0.62f)).coerceIn(16f, 42f).sp,      // long compounds shrink to fit
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    // meaning in the language chosen in the lobby settings (falls back to the other one)
                    // Meaning Reveal (premium ability) overrides it: Bengali / English / Both, switched with the pills below
                    val bn = card.hints["bn"]; val en = card.hints["en"]
                    val lines: List<Pair<String, Boolean>> = if (ui.meaningRevealed) when (ui.meaningMode) {
                        MeaningMode.BENGALI -> listOfNotNull(bn?.let { it to true })
                        MeaningMode.ENGLISH -> listOfNotNull(en?.let { it to false })
                        MeaningMode.BOTH -> listOfNotNull(en?.let { it to false }, bn?.let { it to true })
                    } else listOfNotNull(
                        if (ui.meaningLang == "en") (en ?: bn)?.let { it to (en == null) } else (bn ?: en)?.let { it to (bn != null) })
                    lines.forEach { (text, isBn) ->
                        Text(text, color = Color.White.copy(alpha = 0.92f), textAlign = TextAlign.Center, style = SHADOW,
                            fontSize = if (isBn) 20.sp else 17.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    }
                    if (ui.meaningRevealed) MeaningPills(ui.meaningMode, vm::setMeaningMode)
                }

                AnimatedVisibility(showPanel,
                    enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                    exit = shrinkVertically() + fadeOut()) { HintPanel(card) }

            }
        }
    }
}

/** Listen (German TTS) + Hint. Hint only reveals the PLURAL, and only when tapped. */
@Composable
private fun ActionRow(ui: BattleUiState, vm: BattleViewModel) {
    val card = ui.card
    val hasPlural = card?.hints?.get("plural") != null
    val showPanel = ui.hintOpen
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        ListenPill(ui.speech, vm::listen)
        when {
            !ui.hintsEnabled -> ActionPill(Icons.Filled.Lock, "Hints off", C.Muted, enabled = false, minHeight = 36.dp) {}
            !hasPlural -> ActionPill(Icons.Filled.Lightbulb, "No plural", C.Muted, enabled = false, minHeight = 36.dp) {}
            else -> ActionPill(
                if (showPanel) Icons.Filled.Check else Icons.Filled.Lightbulb,
                if (showPanel) "Plural shown" else "Hint", C.Amber,
                active = showPanel, enabled = ui.phase == BattlePhase.IDLE, minHeight = 36.dp,
                onClick = vm::toggleHint)
        }
        // premium ability, placed right next to Hint
        ui.ability(AbilityType.DOUBLE_COMBO)?.let { a ->
            ActionPill(Icons.Filled.FlashOn, if (ui.doubleComboArmed) "x2 ready" else "x2 Combo · ${a.charges}", C.Amber,
                active = ui.doubleComboArmed, enabled = ui.phase == BattlePhase.IDLE && !ui.doubleComboArmed, minHeight = 36.dp,
                onClick = { vm.useAbility(AbilityType.DOUBLE_COMBO) })
        }
    }
}

/** Soft dark shadow so text stays crisp over the category picture. */
private val SHADOW = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 3f), 8f))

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
    Column(Modifier.fillMaxWidth().clip(shape).background(Color.Black.copy(alpha = 0.58f)).border(1.dp, C.Amber.copy(alpha = 0.5f), shape)
        .padding(horizontal = 10.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        card.hints["plural"]?.let { HintLine("PLURAL", it, C.Text) }
    }
}

@Composable
private fun HintLine(label: String, text: String, color: Color) = Row(
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(label, Modifier.width(52.dp), fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold, color = C.Muted)
    Text(text, fontSize = 16.sp, color = color, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Tag(text: String, color: Color, modifier: Modifier = Modifier) = Text(text, color = color, fontSize = 11.sp,
    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
    modifier = modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.45f)).border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
        .padding(horizontal = 8.dp, vertical = 2.dp))

// ───────────────────────── der / die / das ─────────────────────────

private enum class ArticleState { Idle, Correct, Wrong, Dimmed }

@Composable
private fun ArticleRow(ui: BattleUiState, vm: BattleViewModel) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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

private val ButtonDark = Color(0xFF0C0810)

/** Neon pill answer button (54dp): coloured rim + glow, dark tinted fill, press-scale, green pulse on the true article, red shake when wrong. */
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
        when { pressed -> 0.94f; state == ArticleState.Correct -> 1.05f; else -> 1f },
        spring(Spring.DampingRatioMediumBouncy), label = "scale")
    val tint = when (state) {
        ArticleState.Correct -> C.Heal
        ArticleState.Wrong -> C.Danger
        ArticleState.Dimmed -> Color.Transparent
        ArticleState.Idle -> base
    }
    val top by animateColorAsState(lerp(ButtonDark, tint, if (pressed) 0.45f else 0.26f), tween(120), label = "top")
    val rim = when (state) {
        ArticleState.Correct -> C.Heal.copy(alpha = pulse)
        ArticleState.Wrong -> C.Danger
        ArticleState.Dimmed -> C.Border
        ArticleState.Idle -> base
    }
    Surface(
        onClick,
        modifier.height(54.dp).offset { IntOffset(shake.value.roundToInt(), 0) }
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(if (state == ArticleState.Dimmed) 0.dp else 12.dp, CircleShape, ambientColor = tint, spotColor = tint),
        enabled = enabled, shape = CircleShape, color = Color.Transparent,
        border = BorderStroke(2.5.dp, rim), interactionSource = source,
    ) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, ButtonDark))), contentAlignment = Alignment.Center) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                when (state) {
                    ArticleState.Correct -> Icon(Icons.Filled.Check, null, tint = C.Heal, modifier = Modifier.size(20.dp))
                    ArticleState.Wrong -> Icon(Icons.Filled.Close, null, tint = C.Danger, modifier = Modifier.size(20.dp))
                    else -> Unit
                }
                if (state == ArticleState.Correct || state == ArticleState.Wrong) Spacer(Modifier.width(4.dp))
                Text(choice.label, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Serif,
                    color = when (state) {
                        ArticleState.Dimmed -> base.copy(alpha = 0.40f)
                        ArticleState.Idle -> lerp(base, Color.White, 0.2f)
                        else -> C.Text
                    })
            }
        }
    }
}
