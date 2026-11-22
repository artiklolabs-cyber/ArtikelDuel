package com.artikelduel.battle

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.artikelduel.data.JourneyReward
import com.artikelduel.domain.DuelResult
import com.artikelduel.domain.Outcome
import com.artikelduel.domain.StarRating
import com.artikelduel.ui.choiceColor
import com.artikelduel.ui.DuelColors as C

/**
 * End-of-duel overlay (landscape, two panes). Shown automatically when [BattleUiState.result] is set:
 * victory (enemy HP 0), defeat (player HP 0) or time up.
 */
@Composable
fun BattleSummary(ui: BattleUiState, vm: BattleViewModel, onExit: () -> Unit, modifier: Modifier = Modifier) {
    val r = ui.result ?: return
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val pop by animateFloatAsState(if (shown) 1f else 0.6f, spring(Spring.DampingRatioMediumBouncy), label = "pop")
    val score by animateIntAsState(if (shown) r.score else 0, tween(900), label = "finalScore")

    val (title, accent, icon) = when (r.outcome) {
        Outcome.Victory -> Triple("Victory!", C.Heal, Icons.Filled.EmojiEvents)
        Outcome.Defeat -> Triple("Defeat", C.Danger, Icons.Filled.HeartBroken)
        Outcome.TimeUp -> Triple("Time's Up!", C.Amber, Icons.Filled.HourglassBottom)
    }
    val shape = RoundedCornerShape(22.dp)
    val journeyRun = r.journeyNodeId != null                    // launched from the Journey Map
    val stars = ui.journeyReward?.stars ?: StarRating.starsFor(r)

    // scrim also swallows taps so nothing underneath can be pressed
    Box(modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.68f)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center) {
        Row(
            Modifier.fillMaxWidth(0.92f).widthIn(max = 760.dp).fillMaxHeight(0.88f)
                .graphicsLayer { scaleX = 0.94f + 0.06f * pop; scaleY = 0.94f + 0.06f * pop }
                .clip(shape).background(C.Card).border(1.5.dp, accent.copy(alpha = 0.7f), shape).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ── left pane: status, score, stats; Practice Weaknesses pinned to the bottom ──
            Column(Modifier.weight(0.46f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                    if (journeyRun) StarsBanner(stars, shown)
                    else Box(Modifier.graphicsLayer { scaleX = pop; scaleY = pop }.size(52.dp).clip(CircleShape)
                        .background(accent.copy(alpha = 0.18f)).border(2.dp, accent, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = accent, modifier = Modifier.size(30.dp))
                    }
                    Text(title, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = accent)
                    Text("vs ${ui.enemy.name}", fontSize = 12.sp, color = C.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("FINAL SCORE", fontSize = 10.sp, letterSpacing = 1.5.sp, color = C.Muted, fontWeight = FontWeight.SemiBold)
                    Text("$score", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = C.Text)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile("Accuracy", "${r.accuracy}%", Icons.Filled.GpsFixed, C.Heal, Modifier.weight(1f))
                        StatTile("Max combo", "x${r.maxCombo}", Icons.Filled.LocalFireDepartment, C.Amber, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile("XP", "+${r.xp}", Icons.Filled.Star, C.Der, Modifier.weight(1f))
                        StatTile("Coins", "+${r.coins}", Icons.Filled.MonetizationOn, C.Das, Modifier.weight(1f))
                    }
                }
                if (r.missed.isNotEmpty() || ui.weaknessCount > 0) {
                    OutlinedButton(vm::practiceWeaknesses, Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Filled.FitnessCenter, null, tint = C.Amber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Practice Weaknesses", color = C.Amber, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                    }
                }
            }

            // ── right pane: missed words + actions ──
            Column(Modifier.weight(0.54f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (r.missed.isEmpty()) "MISSED WORDS" else "MISSED WORDS (${r.missed.size})",
                    fontSize = 11.sp, letterSpacing = 1.sp, color = C.Muted, fontWeight = FontWeight.SemiBold)
                if (r.missed.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("Flawless: no missed words this duel.", color = C.Text, fontSize = 15.sp)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(r.missed, key = { it.id }) { c ->
                            val ch = ui.choices.firstOrNull { it.id == c.correctChoiceId }
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.CardDeep)
                                .border(1.dp, C.Border, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(ch?.label.orEmpty(), Modifier.width(34.dp), fontWeight = FontWeight.ExtraBold, fontSize = 17.sp,
                                    color = ch?.let { choiceColor(it.colorKey) } ?: C.Text)
                                Column(Modifier.weight(1f)) {
                                    Text(c.prompt, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                                    Text(listOfNotNull(c.hints["en"], c.hints["bn"]).joinToString(" · "),
                                        color = C.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                if (journeyRun) JourneyRewardBox(ui.journeyReward, stars, r)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(vm::playAgain, Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)) {
                        Text("Play Again", fontWeight = FontWeight.Bold)
                    }
                    if (journeyRun) {
                        // Next opens once the stage is cleared (>= 1 star); the repository returns null after the last stage
                        Button(vm::playNext, Modifier.weight(1f).height(46.dp), enabled = stars >= 1,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = C.Heal, contentColor = Color(0xFF0F1A10))) {
                            Text("Next", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                TextButton({ vm.abandon(); onExit() }, Modifier.align(Alignment.CenterHorizontally)) {
                    Text(if (journeyRun) "Back to Map" else "Back to Lobby", color = C.Muted)
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, icon: ImageVector, tint: Color, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(12.dp)).background(C.CardDeep).border(1.dp, C.Border, RoundedCornerShape(12.dp))
        .padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Column {
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = C.Text, maxLines = 1)
            Text(label, fontSize = 10.sp, color = C.Muted, maxLines = 1)
        }
    }
}

/** 0-3 stars with a small pop-in. */
@Composable
private fun StarsBanner(stars: Int, shown: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val on = i < stars
            val scale by animateFloatAsState(if (shown && on) 1f else 0.72f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "star$i")
            Icon(Icons.Filled.Star, null, tint = if (on) C.Amber else Color.White.copy(alpha = 0.16f),
                modifier = Modifier.size(if (i == 1) 40.dp else 32.dp).graphicsLayer { scaleX = scale; scaleY = scale })
        }
    }
}

/** Journey payout: stars, bonus coins, the stage this run opened, and what the next star needs. */
@Composable
private fun JourneyRewardBox(reward: JourneyReward?, stars: Int, r: DuelResult) {
    val shape = RoundedCornerShape(10.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.CardDeep).border(1.dp, C.Amber.copy(alpha = 0.5f), shape)
        .padding(horizontal = 12.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        when {
            r.outcome != Outcome.Victory ->
                Text("Defeat the opponent to earn stars and open the next stage.", color = C.Muted, fontSize = 12.sp)
            reward == null -> Text("Saving stage result…", color = C.Muted, fontSize = 12.sp)
            else -> {
                val label = when (stars) { 1 -> "★ Stage cleared"; 2 -> "★★ Great run"; else -> "★★★ Perfect" }
                Text(if (reward.bonusCoins > 0) "$label  ·  +${reward.bonusCoins} bonus coins" else label,
                    color = C.Amber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                reward.unlockedTitle?.let { Text("Unlocked: $it", color = C.Heal, fontSize = 12.sp) }
                if (reward.bonusCoins == 0) Text("Best: ${reward.bestStars}★. Beat it for bonus coins.", color = C.Muted, fontSize = 12.sp)
            }
        }
        when (stars) {
            1 -> Text("★★ needs ${StarRating.TWO_STAR_ACCURACY}%+ accuracy or ${StarRating.TWO_STAR_HP_PERCENT}% HP left", color = C.Muted, fontSize = 11.sp)
            2 -> Text("★★★ needs ${StarRating.THREE_STAR_ACCURACY}%+ accuracy with fast or clean play", color = C.Muted, fontSize = 11.sp)
            else -> {}
        }
    }
}
