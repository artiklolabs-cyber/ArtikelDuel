package com.artikelduel.battle

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artikelduel.R
import com.artikelduel.data.JourneyReward
import com.artikelduel.domain.DuelResult
import com.artikelduel.domain.Outcome
import com.artikelduel.domain.StarRating
import com.artikelduel.ui.choiceColor
import com.artikelduel.ui.DuelColors as C

private val Gold = Color(0xFFF2B35E)
private val Cream = Color(0xFFF3E4CC)
private val Ink = Color(0xFF2A1405)
private val Serif = FontFamily.Serif
private val Dull = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.35f) })

/**
 * End-of-duel page (landscape, two panes) in the dark-fantasy style:
 * left = laurel + title (+ Journey stars), final score, stats, Practice Weaknesses;
 * right = missed words, Journey reward, Play Again / Next, Back.
 * Shown when [BattleUiState.result] is set: victory, defeat or time up.
 */
@Composable
fun BattleSummary(ui: BattleUiState, vm: BattleViewModel, onExit: () -> Unit, modifier: Modifier = Modifier) {
    val r = ui.result ?: return
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop by animateFloatAsState(if (shown) 1f else 0.6f, spring(Spring.DampingRatioMediumBouncy), label = "pop")
    val score by animateIntAsState(if (shown) r.score else 0, tween(900), label = "finalScore")

    val won = r.outcome == Outcome.Victory
    val (title, glow) = when (r.outcome) {
        Outcome.Victory -> "Victory!" to Color(0xFF5BFF8A)
        Outcome.Defeat -> "Defeat" to C.Danger
        Outcome.TimeUp -> "Time's Up!" to C.Amber
    }
    val journeyRun = r.journeyNodeId != null                    // launched from the Journey Map
    val stars = ui.journeyReward?.stars ?: StarRating.starsFor(r)
    val outer = RoundedCornerShape(20.dp)

    // dim layer also swallows taps so nothing underneath can be pressed
    Box(modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxWidth(0.94f).widthIn(max = 860.dp).fillMaxHeight(0.92f)
                .graphicsLayer { scaleX = 0.94f + 0.06f * pop; scaleY = 0.94f + 0.06f * pop }
                .clip(outer).background(Color(0xF00E0A08))
                .border(2.dp, Brush.verticalGradient(listOf(Color(0xFFFFC857), Color(0xFF8A5A22))), outer).padding(4.dp),
        ) {
            Row(
                Modifier.fillMaxSize().border(0.7.dp, Gold.copy(alpha = 0.4f), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // ── left pane: laurel + title, score, stats; Practice Weaknesses pinned to the bottom ──
                Column(Modifier.weight(0.44f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                        Box(Modifier.height(118.dp).aspectRatio(1.32f, matchHeightConstraintsFirst = true).graphicsLayer { scaleX = pop; scaleY = pop }, contentAlignment = Alignment.Center) {
                            Image(painterResource(R.drawable.rs_laurel), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                                colorFilter = if (won) null else Dull)
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy((-2).dp)) {
                                if (journeyRun) StarsBanner(stars, shown)
                                Text(title, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Serif, color = glow,
                                    style = TextStyle(shadow = Shadow(glow.copy(alpha = 0.9f), Offset.Zero, 22f)), maxLines = 1)
                            }
                        }
                        Text("vs ${ui.enemy.name}", fontSize = 13.sp, fontFamily = Serif, color = Cream, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OrnateLine(reverse = false); Text("FINAL SCORE", fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold)
                            OrnateLine(reverse = true)
                        }
                        Text("$score", fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Serif, color = Cream,
                            style = TextStyle(shadow = Shadow(Color.Black, Offset(0f, 3f), 8f)))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ResultStat(R.drawable.rs_accuracy, "${r.accuracy}%", "Accuracy", Modifier.weight(1f))
                            ResultStat(R.drawable.rs_combo, "x${r.maxCombo}", "Max Combo", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ResultStat(R.drawable.rs_xp, "+${r.xp}", "XP", Modifier.weight(1f))
                            ResultStat(R.drawable.rs_coins, "+${r.coins}", "Coins", Modifier.weight(1f))
                        }
                    }
                    if (r.missed.isNotEmpty() || ui.weaknessCount > 0) {
                        val shape = RoundedCornerShape(10.dp)
                        Row(Modifier.fillMaxWidth().height(40.dp).clip(shape).background(Color.Black.copy(alpha = 0.5f))
                            .border(1.dp, Gold.copy(alpha = 0.7f), shape).clickable(role = Role.Button, onClick = vm::practiceWeaknesses),
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(R.drawable.rs_practice), null, Modifier.size(24.dp), contentScale = ContentScale.Fit)
                            Spacer(Modifier.width(8.dp))
                            Text("Practice Weaknesses", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = Serif, color = Gold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // ── right pane: missed words, Journey reward, actions ──
                Column(Modifier.weight(0.56f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Diamond()
                        Text(if (r.missed.isEmpty()) "MISSED WORDS" else "MISSED WORDS (${r.missed.size})",
                            fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Gold)
                        OrnateLine(Modifier.weight(1f), reverse = true, width = null)
                    }
                    if (r.missed.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("Flawless: no missed words this duel.", color = Cream, fontSize = 16.sp, fontFamily = Serif)
                        }
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(r.missed, key = { it.id }) { c ->
                                val ch = ui.choices.firstOrNull { it.id == c.correctChoiceId }
                                MissedRow(ch?.label.orEmpty(), ch?.let { choiceColor(it.colorKey) } ?: C.Text, c.prompt,
                                    listOfNotNull(c.hints["en"], c.hints["bn"]).joinToString(" · "))
                            }
                        }
                    }
                    if (journeyRun) JourneyRewardBox(ui.journeyReward, stars, r)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActionButton("Play Again", Icons.Filled.Refresh, listOf(Color(0xFFFFC857), Color(0xFFF59E3D), Color(0xFFD9741B)),
                            Ink, true, Modifier.weight(1f), vm::playAgain)
                        if (journeyRun) {
                            // Next opens once the stage is cleared (>= 1 star); the repository returns null after the last stage
                            ActionButton("Next", Icons.AutoMirrored.Filled.ArrowForward, listOf(Color(0xFF6BE36F), Color(0xFF2FA84A), Color(0xFF1B7A33)),
                                Color.White, stars >= 1, Modifier.weight(1f), vm::playNext)
                        }
                    }
                    Row(Modifier.align(Alignment.CenterHorizontally).clickable(role = Role.Button) { vm.abandon(); onExit() }
                        .padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Diamond()
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Gold, modifier = Modifier.size(16.dp))
                        Text(if (journeyRun) "Back to Map" else "Back to Lobby", fontSize = 16.sp, fontFamily = Serif, color = Gold)
                        Diamond()
                    }
                }
            }
        }
    }
}

// ───────────────────────────── pieces ─────────────────────────────

@Composable
private fun ResultStat(icon: Int, value: String, label: String, modifier: Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Row(modifier.clip(shape).background(Color.Black.copy(alpha = 0.45f)).border(1.dp, Gold.copy(alpha = 0.6f), shape)
        .padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(painterResource(icon), null, Modifier.size(30.dp), contentScale = ContentScale.Fit)
        Column {
            Text(value, fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = Serif, color = Cream, maxLines = 1)
            Text(label, fontSize = 12.sp, fontFamily = Serif, color = Cream.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** One missed noun: coloured article chip + word + meanings. */
@Composable
private fun MissedRow(article: String, tint: Color, word: String, meaning: String) {
    val shape = RoundedCornerShape(10.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(Color.Black.copy(alpha = 0.40f)).border(1.dp, Color(0xFF6A5238), shape)
        .padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(article, Modifier.width(58.dp).clip(RoundedCornerShape(50)).background(tint.copy(alpha = 0.16f))
            .border(1.5.dp, tint.copy(alpha = 0.85f), RoundedCornerShape(50)).padding(vertical = 5.dp),
            fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Serif, color = tint, textAlign = TextAlign.Center, maxLines = 1)
        Column(Modifier.weight(1f)) {
            Text(word, color = Cream, fontWeight = FontWeight.Bold, fontSize = 18.sp, fontFamily = Serif, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meaning.isNotBlank()) Text(meaning, color = Cream.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 0-3 Journey stars with a small pop-in (earned = lit gold, missing = dark metal). */
@Composable
private fun StarsBanner(stars: Int, shown: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        repeat(3) { i ->
            val on = i < stars
            val scale by animateFloatAsState(if (shown) 1f else 0.6f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "star$i")
            Image(painterResource(if (on) R.drawable.rs_star_on else R.drawable.rs_star_off), null,
                Modifier.size(if (i == 1) 36.dp else 28.dp).offset(y = if (i == 1) (-6).dp else 0.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }, contentScale = ContentScale.Fit)
        }
    }
}

/** Journey payout: chest, stars, bonus coins, the stage this run opened, and what the next star needs. */
@Composable
private fun JourneyRewardBox(reward: JourneyReward?, stars: Int, r: DuelResult) {
    val shape = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(Brush.horizontalGradient(listOf(Gold.copy(alpha = 0.22f), Color.Black.copy(alpha = 0.35f))))
        .border(1.5.dp, Gold.copy(alpha = 0.85f), shape).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painterResource(R.drawable.rs_chest), null, Modifier.size(54.dp), contentScale = ContentScale.Fit)
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            when {
                r.outcome != Outcome.Victory ->
                    Text("Defeat the opponent to earn stars and open the next stage.", color = Cream, fontSize = 13.sp, fontFamily = Serif)
                reward == null -> Text("Saving stage result…", color = Cream.copy(alpha = 0.8f), fontSize = 13.sp, fontFamily = Serif)
                else -> {
                    val label = when (stars) { 1 -> "Stage cleared"; 2 -> "Great run"; else -> "Perfect" }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Image(painterResource(R.drawable.rs_star_on), null, Modifier.size(18.dp), contentScale = ContentScale.Fit)
                        Text(if (reward.bonusCoins > 0) "$label  •  +${reward.bonusCoins} bonus coins" else label,
                            color = Gold, fontWeight = FontWeight.Bold, fontSize = 16.sp, fontFamily = Serif)
                    }
                    if (reward.diamonds > 0) Text("+${reward.diamonds} diamonds" + if (reward.multiplier > 1) "  (${reward.multiplier}x CEFR)" else "",
                        color = Color(0xFF6FD3FF), fontWeight = FontWeight.Bold, fontSize = 14.sp, fontFamily = Serif)
                    reward.unlockedTitle?.let { Text("Unlocked: $it", color = Color(0xFF6BE36F), fontSize = 13.sp, fontFamily = Serif) }
                    if (reward.bonusCoins == 0) Text("Best: ${reward.bestStars}★. Beat it for bonus coins.", color = Cream.copy(alpha = 0.8f), fontSize = 12.sp)
                }
            }
            when (stars) {
                1 -> Text("★★ needs ${StarRating.TWO_STAR_ACCURACY}%+ accuracy or ${StarRating.TWO_STAR_HP_PERCENT}% HP left",
                    color = Cream.copy(alpha = 0.85f), fontSize = 12.sp)
                2 -> Text("★★★ needs ${StarRating.THREE_STAR_ACCURACY}%+ accuracy with fast or clean play", color = Cream.copy(alpha = 0.85f), fontSize = 12.sp)
                else -> {}
            }
        }
    }
}

/** Big metal-look button (gradient + light rim). Disabled = dimmed and not clickable. */
@Composable
private fun ActionButton(
    text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, colors: List<Color>, textColor: Color,
    enabled: Boolean, modifier: Modifier, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier.height(46.dp).clip(shape).background(Brush.verticalGradient(colors.map { it.copy(alpha = alpha) }))
            .border(1.5.dp, Color.White.copy(alpha = 0.55f * alpha), shape).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = textColor.copy(alpha = alpha), modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = Serif, color = textColor.copy(alpha = alpha))
    }
}

@Composable
private fun Diamond() {
    Canvas(Modifier.size(10.dp)) {
        val c = size.width / 2f
        drawPath(Path().apply { moveTo(c, 0f); lineTo(size.width, c); lineTo(c, size.height); lineTo(0f, c); close() }, Gold)
    }
}

/** Short gold rule that fades out; [width] = null lets the caller size it (e.g. weight). */
@Composable
private fun OrnateLine(modifier: Modifier = Modifier, reverse: Boolean, width: androidx.compose.ui.unit.Dp? = 28.dp) {
    val colors = listOf(Gold.copy(alpha = 0.9f), Color.Transparent)
    val m = if (width != null) modifier.width(width) else modifier
    Box(m.height(1.dp).background(Brush.horizontalGradient(if (reverse) colors else colors.reversed())))
}
