package com.example.a2.ui.vitality

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a2.ui.theme.NeonGreen
import com.example.a2.vitality.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// The Vitality card on the phone (DevId 0.33, 2026-11-26): the desktop's card — a companion emoji whose mood shows how the last week has gone, a 60-day record of one square a day, what is needed now, the bonus things and where the
// user is running low — drawn from the same rules (the vitality/ package). This file is plain Compose + Material3 with no Android classes in it, so the desktop project can draw it at phone size in its tests; the card's frame, the
// data and the pop-up windows are in ui/calendar/VitalityCard.kt. It is stateless: it draws the days it is given and reports a pressed square, a pressed button.

/** How the controls of the card get their Reference-mode number (the phone's `refId`): the card passes one in, everywhere else it draws nothing. */
val LocalVitalityRef = staticCompositionLocalOf<(String) -> Modifier> { { Modifier } }

@Composable
internal fun ref(id: String): Modifier = LocalVitalityRef.current(id)

/** The card's title row: the name at the left and the buttons at the right. */
@Composable
private fun VitalityTitle(trailing: @Composable RowScope.() -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("💙 Vitality", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** The companion's blue, and the squares'. */
internal val VitalityBlue = Color(0xFF4DA3FF)
private val SoftBlue = Color(0xFF2B5C96)
private val VioletTone = Color(0xFF7E6BB5)
private val RedTone = Color(0xFFC94A52)
private val BoltGold = Color(0xFFF2C94C)
internal val DamageRed = Color(0xFFFF5A5F)

/** The size of the companion's picture (the glow and ring round him), and of the portrait of him inside the ring. */
internal const val COMPANION_DP = 108
internal const val AVATAR_DP = 80

/** The colour a square of [tone] is filled with (null: no fill, an outline only). */
internal fun toneColor(tone: SquareTone): Color? = when (tone) {
    SquareTone.BLUE -> VitalityBlue
    SquareTone.SOFT -> SoftBlue
    SquareTone.VIOLET -> VioletTone
    SquareTone.RED -> RedTone
    SquareTone.NONE -> null
}

/** The colour the companion's score is written in. */
private fun bandColor(band: VitalityBand?): Color = when (band) {
    null -> Color.White.copy(alpha = 0.55f)
    VitalityBand.RADIANT, VitalityBand.STRONG -> VitalityBlue
    VitalityBand.STEADY -> Color(0xFF8FB8E8)
    VitalityBand.RUN_DOWN -> Color(0xFFB7A7D8)
    VitalityBand.DRAINED, VitalityBand.OUT_COLD -> DamageRed
}

/** The glow behind the companion: how strong it is, by mood. */
private fun auraColor(band: VitalityBand?): Color = when (band) {
    null -> Color.White.copy(alpha = 0.07f)
    VitalityBand.RADIANT -> VitalityBlue.copy(alpha = 0.60f)
    VitalityBand.STRONG -> VitalityBlue.copy(alpha = 0.42f)
    VitalityBand.STEADY -> VitalityBlue.copy(alpha = 0.26f)
    VitalityBand.RUN_DOWN -> Color(0xFF8A93A8).copy(alpha = 0.20f)
    VitalityBand.DRAINED -> DamageRed.copy(alpha = 0.24f)
    VitalityBand.OUT_COLD -> DamageRed.copy(alpha = 0.32f)
}

/** A bonus thing's button on the card: its emoji, name, whether it was done on the day shown and what pointing at it says. */
internal data class BonusView(val id: String, val emoji: String, val name: String, val done: Boolean, val tip: String)

/** The card's picture, from [days] (the last 60, oldest first, ending today). Stateless: it draws what it is given and reports a pressed square. */
@Composable
internal fun VitalityView(
    days: List<DayVitality>,
    today: LocalDate,
    selected: LocalDate,
    onPick: (LocalDate) -> Unit,
    onSettings: () -> Unit,
    animate: Boolean,
    modifier: Modifier = Modifier,
    collapsed: Boolean = false,
    // How much of the card shows (see [VitalityLevel]); null = what [collapsed] says (one row or everything), as before the three levels.
    level: VitalityLevel? = null,
    onToggle: () -> Unit = {},
    onHelp: () -> Unit = {},
    needs: List<Need>? = null,
    low: List<LowSection>? = null,
    lowNote: String? = null,
    more: MoreInfo? = null,
    moreOpen: Boolean = false,
    onToggleMore: () -> Unit = {},
    onPoints: (name: String, value: Int) -> Unit = { _, _ -> },
    onUsualPoints: () -> Unit = {},
    bonus: List<BonusView> = emptyList(),
    onBonusTick: (String) -> Unit = {},
    onBonusManage: () -> Unit = {},
    // The score is read over a stretch of days (2026-11-30): [record] is every day since the record began, oldest first (null = just the [days]), [period] the stretch chosen under the number, [onPeriod] what a press on one of its buttons does.
    record: List<DayVitality>? = null,
    period: VitalityPeriod = VitalityPeriod.DEFAULT,
    onPeriod: (VitalityPeriod) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val shownLevel = level ?: if (collapsed) VitalityLevel.ONE_ROW else VitalityLevel.FULL
    val oneRow = shownLevel == VitalityLevel.ONE_ROW
    val full = shownLevel == VitalityLevel.FULL
    val score = vitalityScore(days)
    val band = score?.let { VitalityBand.of(it) }
    val todayDay = days.lastOrNull()
    val hurt = damage(days)
    val bolts = powerUps(days)
    val charged = todayDay?.gym == true
    val skipped = mostSkipped(days)
    // A tick that lifts the companion's score makes it cheer (a flare of light and sparkles); one taken back makes it droop. Not on the first showing — only when the score CHANGES while it is on screen.
    var cheer by remember { mutableIntStateOf(0) }
    var slump by remember { mutableIntStateOf(0) }
    var lastScore by remember { mutableStateOf(score) }
    LaunchedEffect(score) {
        val before = lastScore
        when (scoreMove(before, score)) {
            ScoreMove.UP -> cheer++
            ScoreMove.DOWN -> slump++
            ScoreMove.SAME -> {}
        }
        lastScore = score
    }
    val trend = weekTrend(days)
    val coach = coachLine(days)
    // What the last week added on top of the vitamins (good habits, gym days, repeating things, bonus things) and what the bad habits took off it: the two figures the front says in one line.
    val weekAdded = days.takeLast(VITALITY_RECENT_DAYS).sumOf { it.extrasEarned }
    val weekLost = days.takeLast(VITALITY_RECENT_DAYS).sumOf { it.habitCost }
    // The score, as a number (no percentage): the points gathered out of what the stretch chosen could have given, what today has banked so far, the running total for each day, where the points went, and the companion's trail and the hints for his ladder.
    val wholeRecord = record ?: days
    // (Worked out again only when the record or the stretch changes: over a record of years it is a few thousand days to add up.)
    val ps = remember(wholeRecord, period) { periodScore(wholeRecord, period) }
    val weekScore = remember(wholeRecord) { periodScore(wholeRecord, VitalityPeriod.WEEK) }
    val soFar = todayDay?.bankedPoints()
    // The points today has banked going up or down (a tick, a bad habit): the change floats up over the companion.
    var floatDelta by remember { mutableIntStateOf(0) }
    var floatKey by remember { mutableIntStateOf(0) }
    var lastSoFar by remember { mutableStateOf(soFar) }
    LaunchedEffect(soFar) {
        val before = lastSoFar
        if (before != null && soFar != null && soFar != before) {
            floatDelta = soFar - before
            floatKey++
        }
        lastSoFar = soFar
    }
    val running = remember(wholeRecord) { runningTotals(wholeRecord) }
    val moves = pointMovesOver(days.takeLast(VITALITY_RECENT_DAYS))
    val trail = moodTrail(days)
    val hints = moodHints(score, band)
    // The selected day's own entry (the Calendar's day, not only today), what he was a week ago, where the score sits inside his mood, and the week as it could be with the biggest losses put right (2026-12-01).
    val statusDay = remember(wholeRecord, selected) { wholeRecord.firstOrNull { it.date == selected } }
    val pastBand = remember(days) { bandAWeekAgo(days) }
    val projection = remember(days) { projectWeek(days) }
    val fine = bandFraction(score)

    Column(modifier = modifier.fillMaxWidth()) {
        VitalityTitle {
            // Folded down, the card says only how I am (the face and the score); the pill opens it again.
            if (oneRow) Text("${band?.emoji ?: "😴"} ${if (weekScore.possible == 0) "—" else scoreText(weekScore.gathered) + "/" + scoreText(weekScore.possible)}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = bandColor(band), modifier = Modifier.padding(end = 8.dp))
            // One word for what the button does, so nobody has to guess: the front is the simple view, "More" opens the rest, "Less" goes back.
            Box(
                modifier = Modifier
                    .height(26.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 10.dp)
                    .then(ref("0.33.7")),
                contentAlignment = Alignment.Center,
            ) { Text(moreWord(shownLevel), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface) }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable(onClick = onSettings)
                    .then(ref("0.33.4")),
                contentAlignment = Alignment.Center,
            ) { Text("⚙", fontSize = 13.sp, color = colors.onSurface) }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable(onClick = onHelp)
                    .then(ref("0.33.8")),
                contentAlignment = Alignment.Center,
            ) { Text("?", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onSurface) }
        }

        // The day selected on the Calendar comes first (2026-12-01): its points and what earned and lost them.
        if (!oneRow) DayStatusBlock(statusDay, selected, today, running[selected], refBase = "0.33")

        // The front: the companion (with how he was a week ago and how he could be in its corners) and how he is.
        if (!oneRow) Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            CompanionWithRelatives(past = pastBand, future = projection, refBase = "0.33") {
            CompanionEmoji(
                band = band,
                progress = todayDay?.takeIf { it.hasRecord }?.progress ?: 0f,
                showRing = todayDay?.hasRecord == true,
                damage = hurt,
                charged = charged,
                animate = animate,
                cheer = cheer,
                slump = slump,
                delta = floatDelta,
                deltaKey = floatKey,
                fine = fine,
                modifier = Modifier.then(ref("0.33.1")),
            )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    (band?.label ?: "Asleep") + (score?.let { " · averaging $it a day" } ?: ""),
                    style = MaterialTheme.typography.titleSmall,
                    color = bandColor(band),
                )
                // Better or worse than the week before: only said when both weeks have enough days to compare.
                if (trend != null) Text(
                    when {
                        trend >= 3 -> "▲ $trend a day better than last week"
                        trend <= -3 -> "▼ ${-trend} a day worse than last week"
                        else -> "→ steady"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        trend >= 3 -> NeonGreen
                        trend <= -3 -> DamageRed
                        else -> colors.onSurfaceVariant
                    },
                    modifier = Modifier.then(ref("0.33.18")),
                )
            }
        }
        // The points gathered: today (out of 100), the last 3 days (out of 300), the last 7 (out of 700) and a longer stretch (2026-12-01).
        if (!oneRow) ScoreTiles(wholeRecord, longerPeriod(period), onPeriod, refBase = "0.33")
        if (!oneRow) {
            // What he says, then what today looks like and the one thing that would help most; and, when there is something to say, what the week gained and lost.
            Text(
                companionSays(band, charged, hurt, skipped.firstOrNull()?.first),
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic,
                color = bandColor(band),
                modifier = Modifier.padding(top = 8.dp).then(ref("0.33.6")),
            )
            Text(
                when {
                    todayDay == null || !todayDay.hasRecord -> "Tick your vitamins and I'll wake up"
                    else -> "Today: ${todayDay.taken.size} of ${todayDay.due} taken" + (if (todayDay.pending.isNotEmpty()) " · ${todayDay.pending.size} to go" else "") + " · +${soFar ?: 0} points so far"
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (coach != null) Text(coach, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = VitalityBlue, modifier = Modifier.padding(top = 2.dp).then(ref("0.33.19")))
            if (weekAdded > 0 || weekLost > 0) Text(
                weekLine(weekAdded, weekLost),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 3.dp).then(ref("0.33.20")),
            )
            // How he has been and where he can go: his mood on each of the last days, fading into the past, and the ladder of moods from worst to best with his own in full.
            MoodBlock(trail, moodLadder(band), hints, today, asleep = band == null)
        }

        // The summary: the day, the companion and the tiles above, then what to do next in short (2026-12-01: the last fortnight's squares, the rank and the blue days are gone).
        if (shownLevel == VitalityLevel.SUMMARY) NextPanel(skipped, needs.orEmpty(), projection, refBase = "0.33", needsLimit = SUMMARY_NEEDS, changesLimit = 2)
        // The rest, behind "More": where the points went over the last week, everything that is needed, the bonus things, where I'm low and the notes on each supplement.
        if (full) MovesBlock(moves, weekScore.gathered)
        if (full) NextPanel(skipped, needs.orEmpty(), projection, refBase = "0.33")
        if (full && (bonus.isNotEmpty() || needs != null)) BonusRow(bonus, onBonusTick, onBonusManage)
        if (full && low != null) LowBlock(low, lowNote)
        if (full && more != null) MoreBlock(more, moreOpen, onToggleMore, onPoints, onUsualPoints)
    }
}

/** The one word on the card's fold button: what pressing it does from the level it is on (the card goes from the simple front to everything, and from one row back to the front). */
internal fun moreWord(level: VitalityLevel): String = when (level) {
    VitalityLevel.ONE_ROW -> "Open"
    VitalityLevel.SUMMARY -> "More ▾"
    VitalityLevel.FULL -> "Less ▴"
}

/** What the last week gave and took, in one line: "This week: +45 earned on top · −38 from bad habits" (a part that is nothing is left out). */
internal fun weekLine(added: Int, lost: Int): String = "This week: " + listOfNotNull(
    if (added > 0) "+$added earned on top" else null,
    if (lost > 0) "−$lost from bad habits" else null,
).joinToString(" · ")

private val sinceFmt = DateTimeFormatter.ofPattern("d MMM", java.util.Locale.UK)
private val trailDayFmt = DateTimeFormatter.ofPattern("EEE", java.util.Locale.UK)

/**
 * How he has been and where he can go (0.33.25 the trail, 0.33.26 the ladder): his mood on each of the last days, today at the right in full and each day before it a little fainter, and every mood from the worst to the best,
 * his own in a ring and in full, the others fading the further they are from it — worse to the left, better to the right — with the average points a day each one begins at; under it, what the average has to do to climb to the
 * next mood or what keeps him from slipping to the one below.
 */
@Composable
private fun ColumnScope.MoodBlock(trail: List<MoodDay>, ladder: List<MoodStep>, hints: MoodHints, today: LocalDate, asleep: Boolean) {
    val colors = MaterialTheme.colorScheme
    Spacer(Modifier.height(10.dp))
    Text("How he's been", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    Row(modifier = Modifier.fillMaxWidth().then(ref("0.33.25")), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        trail.forEachIndexed { i, mood ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).alpha(trailAlpha(i, trail.size))) {
                Text(mood.band?.emoji ?: "😴", fontSize = if (i == trail.lastIndex) 24.sp else 19.sp, lineHeight = 28.sp)
                Text(if (mood.date == today) "today" else mood.date.format(trailDayFmt), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Text("Where he can go", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    Row(modifier = Modifier.fillMaxWidth().then(ref("0.33.26")), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        ladder.forEach { step ->
            val own = step.offset == 0 && !asleep
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f).padding(horizontal = 2.dp).alpha(ladderAlpha(step.offset, asleep))
                    .then(if (own) Modifier.border(1.dp, VitalityBlue.copy(alpha = 0.7f), RoundedCornerShape(10.dp)).padding(vertical = 2.dp) else Modifier),
            ) {
                Text(step.band.emoji, fontSize = if (own) 24.sp else 19.sp, lineHeight = 28.sp)
                Text("${step.band.min}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
            }
        }
    }
    hints.better?.let { Text("▲ $it", style = MaterialTheme.typography.labelSmall, color = NeonGreen, modifier = Modifier.padding(top = 3.dp)) }
    hints.worse?.let { Text("▼ $it", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant) }
}

/**
 * Where the points go (0.33.27; gaining 0.33.27.1, losing 0.33.27.2, still to earn today 0.33.27.3, how the week adds up 0.33.27.4): over the last 7 days, what earned points (the doses taken, the skin care done, the recurring
 * things, the gym, the good habits) and what lost them (a dose missed, the evening's skin care skipped, a recurring thing late or overdue, a bad habit), each thing once with its points and how many days it happened on — biggest
 * first — and what today can still earn.
 */
@Composable
private fun ColumnScope.MovesBlock(moves: PointMoves, banked: Int) {
    val colors = MaterialTheme.colorScheme
    Spacer(Modifier.height(10.dp))
    Column(modifier = Modifier.fillMaxWidth().then(ref("0.33.27")), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Where the points go · last $VITALITY_RECENT_DAYS days", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = VitalityBlue)
        MoveGroup("▲ Gaining", moves.gainedPoints, "+", NeonGreen, moves.gained, "Nothing earned yet", Modifier.then(ref("0.33.27.1")))
        MoveGroup("▼ Losing", moves.lostPoints, "−", DamageRed, moves.lost, "Nothing lost — a clean week", Modifier.then(ref("0.33.27.2")))
        if (moves.toEarn.isNotEmpty()) MoveGroup("◔ Still to earn today", moves.toEarnPoints, "+", colors.onSurfaceVariant, moves.toEarn, null, Modifier.then(ref("0.33.27.3")))
        Text(movesSummary(moves, banked), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp).then(ref("0.33.27.4")))
    }
}

/** How many lines of a group of moves are listed before the rest are summed up. */
private const val MOVES_SHOWN = 5

@Composable
private fun MoveGroup(title: String, total: Int, sign: String, color: Color, items: List<PointMove>, empty: String?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth().padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = color, modifier = Modifier.weight(1f))
            Text("$sign$total", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = color)
        }
        if (items.isEmpty() && empty != null) Text(empty, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        items.take(MOVES_SHOWN).forEach { move ->
            Row(modifier = Modifier.fillMaxWidth().padding(start = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(moveLabel(move), style = MaterialTheme.typography.labelSmall, color = colors.onSurface, maxLines = 1, modifier = Modifier.weight(1f))
                if (move.times > 1) Text("×${move.times}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text("$sign${move.points}", style = MaterialTheme.typography.labelSmall, color = color, modifier = Modifier.width(34.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
        if (items.size > MOVES_SHOWN) {
            val rest = items.drop(MOVES_SHOWN)
            Text("…and ${rest.size} more ($sign${rest.sumOf { it.points }})", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp))
        }
    }
}

/** A move's name for the list: the doses, the skin care and the recurring things get their little pictures (the habits, the gym and the bonus things already carry theirs). */
internal fun moveLabel(move: PointMove): String = when (move.kind) {
    MoveKind.VITAMIN -> "💊 ${move.label}"
    MoveKind.SKIN -> "🧴 ${move.label}"
    MoveKind.CHORE -> "🔁 ${move.label}"
    else -> move.label
}

/** One supplement in the card's "More information": the name the card shows, what it is worth (points) and the notes on it (null for one the card has no notes on). */
internal data class SupplementLine(val name: String, val points: Int, val note: SupplementNote?)

/** What "More information" shows: the supplements with their points and notes, what the recorded days show, and the few suggestions that follow. */
internal data class MoreInfo(
    val supplements: List<SupplementLine>,
    val insights: List<String>,
    val suggestions: List<String>,
    /** The safety check for the day shown ([checkDay]): its amounts from the supplements against their limits (empty: nothing from supplements that day). Moved here from the Supplements card on 2026-11-26. */
    val checks: List<SafetyLine> = emptyList(),
    val checkDay: String? = null,
)

/** One line of the safety check: the nutrient, what the day's supplements give, its limit if it has one, and how it stands (0 within, 1 close to the limit, 2 over it). */
internal data class SafetyLine(val label: String, val amount: String, val limit: String?, val severity: Int)

/**
 * More information (0.33.16, 2026-11-27), closed until it is opened: each supplement with what it is worth — **− / +** change its points (0 to [MAX_DOSE_POINTS]) — and short notes on what it is for, how sure that is, what to
 * watch, when to take it, what it goes badly with and what missing it can mean; then what the recorded days show and a few suggestions. Only from what was recorded; where nothing is recorded it says so. General
 * information, not medical advice.
 */
@Composable
private fun ColumnScope.MoreBlock(more: MoreInfo, open: Boolean, onToggle: () -> Unit, onPoints: (String, Int) -> Unit, onUsual: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Spacer(Modifier.height(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggle).padding(vertical = 6.dp).then(ref("0.33.16")),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("ℹ️ More information", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
        // A small red hint when the day's supplements go over a limit — the detail is in the safety check below, not on the Supplements card.
        val over = more.checks.count { it.severity == 2 }
        if (over > 0) Text("⛔ $over over a limit", style = MaterialTheme.typography.labelSmall, color = Color(0xFFEB5757).copy(alpha = 0.85f), modifier = Modifier.padding(end = 8.dp).then(ref("0.33.16.98")))
        Text(if (open) "▴" else "▾", fontSize = 12.sp, color = colors.onSurfaceVariant)
    }
    if (!open) return
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        // The safety check: this day's amounts from the supplements against each limit (from the Supplements card, 2026-11-26).
        Column(modifier = Modifier.fillMaxWidth().then(ref("0.33.16.97")), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Safety check — ${more.checkDay ?: "the day"}'s amounts", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = VitalityBlue)
            if (more.checks.isEmpty()) Text("Nothing from supplements on this day.", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            more.checks.forEach { line ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(line.label, style = MaterialTheme.typography.labelSmall, color = colors.onSurface, modifier = Modifier.weight(1f))
                    Text(
                        line.amount + (line.limit?.let { " of $it" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = when (line.severity) { 2 -> Color(0xFFEB5757); 1 -> Color(0xFFF2C94C); else -> colors.onSurfaceVariant },
                        fontWeight = if (line.severity == 2) FontWeight.Bold else FontWeight.Normal,
                    )
                    Text(
                        when (line.severity) { 2 -> "over"; 1 -> "close"; else -> "ok" },
                        style = MaterialTheme.typography.labelSmall,
                        color = when (line.severity) { 2 -> Color(0xFFEB5757); 1 -> Color(0xFFF2C94C); else -> Color(0xFF6FCF97) },
                        modifier = Modifier.width(34.dp),
                    )
                }
            }
            Text("Counts the tablets only, not what you eat.", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant.copy(alpha = 0.8f))
        }
        Spacer(Modifier.height(6.dp))
        Text("What the record shows", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = VitalityBlue)
        more.insights.forEach { Text("• $it", style = MaterialTheme.typography.labelSmall, color = colors.onSurface) }
        if (more.suggestions.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("Worth doing", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = VitalityBlue)
            more.suggestions.forEach { Text("→ $it", style = MaterialTheme.typography.labelSmall, color = colors.onSurface) }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("The supplements and their points", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = VitalityBlue, modifier = Modifier.weight(1f))
            Text("Use the usual", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onUsual).padding(horizontal = 6.dp, vertical = 6.dp).then(ref("0.33.16.99")))
        }
        if (more.supplements.isEmpty()) Text("None recorded yet.", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        more.supplements.forEachIndexed { index, line ->
            Column(modifier = Modifier.padding(top = 4.dp).then(ref("0.33.16.${index + 1}")), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(line.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    PointsStep("−", enabled = line.points > 0, modifier = ref("0.33.16.${index + 1}.1")) { onPoints(line.name, line.points - 1) }
                    Text("+${line.points} pts", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant.copy(alpha = 0.75f), modifier = Modifier.width(52.dp))
                    PointsStep("+", enabled = line.points < MAX_DOSE_POINTS, modifier = ref("0.33.16.${index + 1}.2")) { onPoints(line.name, line.points + 1) }
                }
                val note = line.note
                if (note == null) {
                    Text("No notes on this one yet.", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                } else {
                    NoteLine("For", note.what)
                    NoteLine("How sure", note.evidence)
                    NoteLine("Watch", note.watch)
                    NoteLine("When", note.timing)
                    NoteLine("Not with", note.together)
                    NoteLine("If missed", note.missing)
                }
            }
        }
        Text(LOW_DISCLAIMER, style = MaterialTheme.typography.labelSmall, fontStyle = FontStyle.Italic, color = colors.onSurfaceVariant.copy(alpha = 0.8f), modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun NoteLine(label: String, text: String) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant, modifier = Modifier.width(54.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
    }
}

/** A − or + button, 28 dp so a thumb can hit it (the desktop's is 20). */
@Composable
internal fun PointsStep(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.size(28.dp).clip(CircleShape).background(Color.White.copy(alpha = if (enabled) 0.14f else 0.05f)).then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.35f)) }
}

/**
 * Where I'm low (0.33.15, 2026-11-26): each section that has been running low over the last [LOW_WINDOW_DAYS] days — the vitamins and supplements one by one, the skin care, the overdue upkeep, the gym, the
 * bad habits — with the count, and under each item how being low on it could be affecting you. General information, not medical advice (said at the bottom).
 */
@Composable
private fun ColumnScope.LowBlock(sections: List<LowSection>, note: String?) {
    val colors = MaterialTheme.colorScheme
    Spacer(Modifier.height(14.dp))
    Column(modifier = Modifier.fillMaxWidth().then(ref("0.33.15")), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("📉 Where I'm low · last $LOW_WINDOW_DAYS days", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant)
        if (sections.isEmpty()) Text("✅ Nothing is running low", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        sections.forEach { section ->
            Spacer(Modifier.height(6.dp))
            Text("${section.emoji} ${section.title} — ${section.stat}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = DamageRed)
            section.items.forEach { item ->
                Column(modifier = Modifier.padding(start = 14.dp, top = 2.dp)) {
                    Text("${item.name} — ${item.stat}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, color = colors.onSurface)
                    Text("↳ ${item.effect}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
            if (section.more > 0) Text("…and ${section.more} more", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 14.dp))
        }
        if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        if (sections.isNotEmpty()) Text(LOW_DISCLAIMER, style = MaterialTheme.typography.labelSmall, fontStyle = FontStyle.Italic, color = colors.onSurfaceVariant.copy(alpha = 0.8f), modifier = Modifier.padding(top = 6.dp))
    }
}

/** The bonus things (0.33.13): one button each, lit when done on the day ticks go to, and a ✎ that opens the window to change them. Tick any day; each one done adds [BONUS_POINTS]. */
@Composable
private fun ColumnScope.BonusRow(bonus: List<BonusView>, onTick: (String) -> Unit, onManage: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Spacer(Modifier.height(10.dp))
    Row(modifier = Modifier.fillMaxWidth().then(ref("0.33.13")), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("⭐ Bonus", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = BoltGold, modifier = Modifier.padding(end = 4.dp))
        bonus.forEachIndexed { i, b ->
            val shape = RoundedCornerShape(10.dp)
            run {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(shape)
                        .background(if (b.done) BoltGold.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f))
                        .border(if (b.done) 1.5.dp else 0.dp, if (b.done) BoltGold else Color.Transparent, shape)
                        .clickable { onTick(b.id) }
                        .then(ref("0.33.13.${i + 1}")),
                    contentAlignment = Alignment.Center,
                ) { Text(b.emoji, fontSize = 17.sp, lineHeight = 19.sp, maxLines = 1, softWrap = false, modifier = Modifier.alpha(if (b.done) 1f else 0.6f)) }
            }
        }
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .clickable(onClick = onManage)
                .then(ref("0.33.13.99")),
            contentAlignment = Alignment.Center,
        ) { Text("✎", fontSize = 13.sp, color = colors.onSurface) }
    }
}

/** How many of the things needed now the summary lists (the full card lists up to eight). */
internal const val SUMMARY_NEEDS = 3

/** How many days the summary's row of squares shows. */

/** How long the companion's cheer (the score went up) and droop (it went down) last, in milliseconds, and how long the points that were just gained or lost take to float up and fade. */
internal const val CHEER_MS = 1100
internal const val SLUMP_MS = 700
internal const val FLOAT_MS = 1500

/**
 * The companion: the emoji for the mood in a glow whose colour and strength follow it, a ring round it that fills as today's doses are ticked, sparkles when it is doing
 * well, a throbbing red edge for bad habits (the more of them the harder; no cracks on his face, 2026-11-27) and, on a gym day, a gold lightning bolt that pulses ("power-up"). With [animate] it breathes and bobs (a tired one barely moves, a drained one
 * shivers); without it, it is drawn still — the tests draw it that way, and tests of the motion turn it on.
 */
@Composable
internal fun CompanionEmoji(
    band: VitalityBand?,
    progress: Float,
    showRing: Boolean,
    damage: Int,
    charged: Boolean,
    animate: Boolean,
    modifier: Modifier = Modifier,
    cheer: Int = 0,
    slump: Int = 0,
    // The points just gained (+) or lost (−) — today's banked points changed by [delta] — and a counter that goes up each time, so each one floats up over him once (2026-12-01).
    delta: Int = 0,
    deltaKey: Int = 0,
    // Where the score sits inside his mood (0 bottom .. 1 top), so his portrait follows it smoothly (see PoseAvatar).
    fine: Float = 0.5f,
) {
    // A one-shot flare when the score goes UP (cheer counts the times) and a droop when it goes DOWN (slump): the emoji pops and a ring of light and sparkles opens round it, or it sinks and dims for a moment.
    val flare = remember { Animatable(0f) }
    LaunchedEffect(cheer) {
        if (cheer > 0) {
            flare.snapTo(1f)
            flare.animateTo(0f, tween(CHEER_MS, easing = LinearOutSlowInEasing))
        }
    }
    val droop = remember { Animatable(0f) }
    LaunchedEffect(slump) {
        if (slump > 0) {
            droop.snapTo(1f)
            droop.animateTo(0f, tween(SLUMP_MS, easing = LinearOutSlowInEasing))
        }
    }
    val floater = remember { Animatable(0f) }
    LaunchedEffect(deltaKey) {
        if (deltaKey > 0) {
            floater.snapTo(0.001f)
            floater.animateTo(1f, tween(FLOAT_MS, easing = LinearOutSlowInEasing))
        }
    }
    // One slow clock drives everything: 0..2π over four seconds. It is read only while drawing, so the card itself is never recomposed by it.
    val clock: State<Float>? = if (animate) {
        rememberInfiniteTransition(label = "vitality").animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing)),
            label = "phase",
        )
    } else {
        null
    }
    fun phase(): Float = clock?.value ?: 0f
    val lively = when (band) {
        VitalityBand.RADIANT -> 1f
        VitalityBand.STRONG -> 0.8f
        VitalityBand.STEADY -> 0.5f
        VitalityBand.RUN_DOWN -> 0.3f
        else -> 0.15f
    }
    val aura = auraColor(band)
    val sparkles = band == VitalityBand.RADIANT || band == VitalityBand.STRONG
    val shiver = band == VitalityBand.DRAINED || band == VitalityBand.OUT_COLD

    Box(modifier = modifier.size(COMPANION_DP.dp), contentAlignment = Alignment.Center) {
        // The glow, the ring and (on a gym day) the bolt's halo sit behind the emoji.
        Canvas(Modifier.size(COMPANION_DP.dp)) {
            val centre = center
            val radius = size.minDimension / 2f
            val pulse = 0.5f + 0.5f * sin(phase())
            drawCircle(
                brush = Brush.radialGradient(listOf(aura.copy(alpha = aura.alpha * (0.75f + 0.25f * pulse)), Color.Transparent), center = centre, radius = radius),
                radius = radius,
                center = centre,
            )
            if (showRing) {
                val stroke = 4.dp.toPx()
                val ringSize = Size(size.width - stroke - 8.dp.toPx(), size.height - stroke - 8.dp.toPx())
                val topLeft = Offset((size.width - ringSize.width) / 2f, (size.height - ringSize.height) / 2f)
                drawArc(Color.White.copy(alpha = 0.10f), 0f, 360f, false, topLeft, ringSize, style = Stroke(stroke))
                if (progress > 0f) drawArc(VitalityBlue, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft, ringSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            val f = flare.value
            if (f > 0f) {
                // The cheer: a ring of light that opens out past the glow, fading as it goes.
                drawCircle(VitalityBlue.copy(alpha = 0.6f * f), radius = radius * (1.12f - 0.40f * f), center = centre, style = Stroke(3.dp.toPx()))
                drawCircle(brush = Brush.radialGradient(listOf(NeonGreen.copy(alpha = 0.30f * f), Color.Transparent), center = centre, radius = radius), radius = radius, center = centre)
            }
            val d = droop.value
            if (d > 0f) drawCircle(DamageRed.copy(alpha = 0.45f * d), radius = radius * (0.80f + 0.18f * d), center = centre, style = Stroke(2.dp.toPx()))
            if (damage > 0) {
                // A red edge that throbs, the harder the more bad habits.
                drawCircle(DamageRed.copy(alpha = min(0.45f, 0.15f + 0.08f * damage) * (0.6f + 0.4f * pulse)), radius = radius - 2.dp.toPx(), center = centre, style = Stroke(2.dp.toPx()))
            }
            if (charged) {
                val boltCentre = Offset(size.width * 0.80f, size.height * 0.20f)
                drawCircle(
                    brush = Brush.radialGradient(listOf(BoltGold.copy(alpha = 0.55f * (0.6f + 0.4f * pulse)), Color.Transparent), center = boltCentre, radius = 22.dp.toPx()),
                    radius = 22.dp.toPx(),
                    center = boltCentre,
                )
            }
        }

        // The companion himself. With the saved poses (2026-12-01: a mini animated character, see PosePack.kt and PoseAvatar.kt) he plays the look his situation has; without them (they are not there, or in a test that
        // doesn't ask for them) he is the drawn man of 2026-11-27 (see MimiAvatar.kt), blinking every few seconds while he is awake.
        val poses = LocalPoseLibrary.current
        if (poses != null) PoseAvatar(
            library = poses,
            band = band,
            charged = charged,
            damage = damage,
            animate = animate,
            size = COMPANION_DP.dp,
            cheer = { flare.value },
            slump = { droop.value },
            fine = fine,
            modifier = Modifier.graphicsLayer {
                val p = phase()
                val breath = 1f + 0.025f * lively * sin(p)
                scaleX = breath
                scaleY = breath
                translationY = -2.dp.toPx() * lively * sin(p) + 6.dp.toPx() * droop.value
                val pop = 1f + 0.10f * flare.value
                scaleX *= pop
                scaleY *= pop
                alpha = 1f - 0.35f * droop.value
            },
        ) else MimiAvatar(
            face = faceFor(band),
            size = AVATAR_DP.dp,
            // Blinks for a moment at the start of each four-second turn of the clock, and only while the clock runs (a still picture has his eyes open).
            blink = { clock != null && phase() % (2 * PI.toFloat()) < 0.20f },
            modifier = Modifier.graphicsLayer {
                val p = phase()
                val breath = 1f + 0.06f * lively * sin(p)
                scaleX = breath
                scaleY = breath
                translationY = -3.dp.toPx() * lively * sin(p) + 6.dp.toPx() * droop.value
                val pop = 1f + 0.22f * flare.value
                scaleX *= pop
                scaleY *= pop
                if (shiver) rotationZ = 3.5f * sin(p * 9f) * max(0f, sin(p * 2f))
                alpha = when (band) {
                    null -> 0.8f
                    VitalityBand.RUN_DOWN -> 0.92f
                    VitalityBand.DRAINED -> 0.8f
                    VitalityBand.OUT_COLD -> 0.7f
                    else -> 1f
                } * (1f - 0.35f * droop.value)
            },
        )

        // The points just gained or lost float up over him and fade (2026-12-01): "+10" in green, "−15" in red.
        if (delta != 0 && floater.value > 0f && floater.value < 1f) {
            Text(
                text = if (delta > 0) "+$delta" else "−${-delta}",
                color = if (delta > 0) NeonGreen else DamageRed,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 8.dp).graphicsLayer {
                    translationY = -22.dp.toPx() * floater.value
                    alpha = (1.4f * (1f - floater.value)).coerceIn(0f, 1f)
                },
            )
        }

        // Over the emoji: sparkles, cracks and the bolt.
        Canvas(Modifier.size(COMPANION_DP.dp)) {
            val p = phase()
            val f = flare.value
            if (f > 0f) {
                // The cheer's sparkles fly outwards and fade.
                repeat(6) { i ->
                    val angle = i * (2 * PI.toFloat() / 6f) + 0.4f
                    val out = size.minDimension * (0.30f + 0.20f * (1f - f))
                    star(Offset(center.x + out * cos(angle), center.y + out * sin(angle)), 5.dp.toPx(), Color.White.copy(alpha = f))
                }
            }
            if (sparkles) {
                val orbit = size.minDimension * 0.37f // inside the ring (which is at 0.44), so the sparkles never sit on it
                repeat(3) { i ->
                    val angle = p + i * (2 * PI.toFloat() / 3f)
                    val twinkle = 0.45f + 0.55f * (0.5f + 0.5f * sin(p * 3f + i * 2f))
                    star(Offset(center.x + orbit * cos(angle), center.y + orbit * 0.9f * sin(angle)), (if (i % 2 == 0) 3.5f else 5f).dp.toPx(), Color.White.copy(alpha = twinkle))
                }
            }
            if (charged) {
                val s = 22.dp.toPx() * (1f + 0.12f * sin(p * 2f))
                bolt(Offset(size.width * 0.80f, size.height * 0.20f), s)
            }
        }
    }
}

/** A four-pointed star about [at], [size] from its middle to each point. */
private fun DrawScope.star(at: Offset, size: Float, color: Color) {
    val path = Path().apply {
        moveTo(at.x, at.y - size)
        lineTo(at.x + size * 0.25f, at.y - size * 0.25f)
        lineTo(at.x + size, at.y)
        lineTo(at.x + size * 0.25f, at.y + size * 0.25f)
        lineTo(at.x, at.y + size)
        lineTo(at.x - size * 0.25f, at.y + size * 0.25f)
        lineTo(at.x - size, at.y)
        lineTo(at.x - size * 0.25f, at.y - size * 0.25f)
        close()
    }
    drawPath(path, color)
}

/** A lightning bolt about [at], [size] tall, in gold with a paler core. */
private fun DrawScope.bolt(at: Offset, size: Float) {
    fun shape(scale: Float) = Path().apply {
        val w = size * scale
        val left = at.x - w * 0.45f
        val top = at.y - w * 0.5f
        moveTo(left + w * 0.62f, top)
        lineTo(left + w * 0.10f, top + w * 0.58f)
        lineTo(left + w * 0.46f, top + w * 0.58f)
        lineTo(left + w * 0.34f, top + w)
        lineTo(left + w * 0.90f, top + w * 0.38f)
        lineTo(left + w * 0.54f, top + w * 0.38f)
        close()
    }
    drawPath(shape(1f), BoltGold)
    drawPath(shape(0.55f), Color(0xFFFFF3C4))
}

