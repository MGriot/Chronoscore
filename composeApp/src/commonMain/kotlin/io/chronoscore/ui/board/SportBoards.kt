package io.chronoscore.ui.board

import org.jetbrains.compose.resources.StringResource
import io.chronoscore.engine.Callout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.BowlingLine
import io.chronoscore.engine.Outcome
import io.chronoscore.engine.RallyState
import io.chronoscore.engine.SetScore
import io.chronoscore.engine.bowlingMarks
import io.chronoscore.engine.bowlingState
import io.chronoscore.engine.callout
import io.chronoscore.engine.pointLabel
import io.chronoscore.engine.rallyState
import io.chronoscore.model.GameSession
import io.chronoscore.model.Player
import io.chronoscore.model.RallyRules
import io.chronoscore.model.RallySport
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.ui.theme.MinTouch
import io.chronoscore.ui.theme.parseHex
import io.chronoscore.resources.*
import org.jetbrains.compose.resources.stringResource

// Set sports

/**
 * A set sport between two sides: the score line (sets, games) on top, then a big tap area for
 * each side: tap the side that won the point. The serve dot shows who serves next.
 */
@Composable
fun RallyBoard(
    session: GameSession,
    outcome: Outcome,
    onPoint: (playerId: String) -> Unit,
    onFirstServer: (side: Int) -> Unit,
    onEditSeat: (playerId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ChronoTheme.colors
    val rules = session.options.rally ?: return
    val state = session.rallyState() ?: return
    val sides = state.sides.mapNotNull(session::player)
    val shape = RoundedCornerShape(10.dp)
    Column(modifier.clip(shape).background(c.surface).border(1.dp, c.outline, shape).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (sides.size < 2) {
            Text(stringResource(Res.string.rally_two_sides), style = ChronoTheme.type.body, color = c.muted)
            return@Column
        }
        ScoreLine(state, rules, sides, onEditSeat)
        val call = state.callout(rules)?.let { stringResource(it.words) }
        val status = when {
            outcome.finished -> state.winnerId?.let(session::player)?.let { (stringResource(Res.string.side_wins, it.name) + " ") + state.sets.joinToString(" ") { s -> s.label() } }
            else -> listOfNotNull(rules.sport.setLabel(state.set).takeIf { rules.setsToWin > 1 }, call).joinToString(" · ").ifEmpty { null }
        }
        Text(
            status ?: " ", style = ChronoTheme.type.label.copy(fontSize = 12.sp), color = c.text,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth > maxHeight * 0.9f
            val halves: @Composable (Modifier) -> Unit = { m ->
                sides.forEachIndexed { i, p ->
                    PointHalf(
                        player = p,
                        label = state.pointLabel(i, rules),
                        games = state.games[i].takeIf { rules.sport.countsGames },
                        serving = state.server == i,
                        canPickServe = session.plays.isEmpty() && !outcome.finished,
                        enabled = !outcome.finished,
                        onPoint = { onPoint(p.id) },
                        onServe = { onFirstServer(i) },
                        modifier = m,
                    )
                }
            }
            if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { halves(Modifier.weight(1f).fillMaxHeight()) }
            else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) { halves(Modifier.weight(1f).fillMaxWidth()) }
        }
    }
}

/** "6-4", "7-6(5)", "[10-8]" for a match tie-break. */
fun SetScore.label(): String = when {
    matchTieBreak -> "[$first-$second]"
    tieBreakLoser != null -> "$first-$second($tieBreakLoser)"
    else -> "$first-$second"
}

/** How the UI says a [Callout]. */
private val Callout.words: StringResource
    get() = when (this) {
        Callout.MATCH_TIE_BREAK -> Res.string.match_tie_break
        Callout.TIE_BREAK -> Res.string.tie_break
        Callout.GOLDEN_POINT -> Res.string.golden_point
        Callout.DEUCE -> Res.string.deuce
        Callout.ADVANTAGE -> Res.string.advantage
    }

/** Whether the sport calls its sets games (table tennis, badminton). */
private val RallySport.setsAreGames: Boolean
    get() = this == RallySport.TABLE_TENNIS || this == RallySport.BADMINTON

/** "Set 2", or "Game 2" where the sport calls its sets games. */
@Composable
private fun RallySport.setLabel(n: Int): String =
    stringResource(if (setsAreGames) Res.string.game_n else Res.string.set_n, n)

/** The won-sets column head: "Sets", or "Games" where the sport calls its sets games. */
@Composable
private fun RallySport.setsHead(): String =
    stringResource(if (setsAreGames) Res.string.games_head else Res.string.sets)

private val SET_COLUMN = 26.dp
private val TOTAL_COLUMN = 44.dp

/** Both sides' sets so far, then the games in the set in play, then sets won, under column heads. */
@Composable
private fun ScoreLine(state: RallyState, rules: RallyRules, sides: List<Player>, onEditSeat: (String) -> Unit) {
    val c = ChronoTheme.colors
    val countsGames = rules.sport.countsGames && state.winner == null
    val head = ChronoTheme.type.label.copy(fontSize = 9.sp, letterSpacing = 0.5.sp)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.weight(1f))
            state.sets.indices.forEach { n ->
                Text("${n + 1}", style = head, color = c.muted, textAlign = TextAlign.Center, modifier = Modifier.width(SET_COLUMN))
            }
            if (countsGames) Text(stringResource(Res.string.games_caps), style = head, color = c.muted, textAlign = TextAlign.Center, modifier = Modifier.width(TOTAL_COLUMN))
            Text(rules.sport.setsHead().uppercase(), style = head, color = c.muted, textAlign = TextAlign.End, modifier = Modifier.width(TOTAL_COLUMN))
        }
        sides.forEachIndexed { i, p ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 32.dp).clickable(onClickLabel = stringResource(Res.string.edit_named, p.name)) { onEditSeat(p.id) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(width = 4.dp, height = 18.dp).background(parseHex(p.colorHex)))
                Text(
                    p.name, style = ChronoTheme.type.body.copy(fontWeight = if (state.winner == i) FontWeight.Bold else FontWeight.Normal),
                    color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                state.sets.forEach { s ->
                    val mine = if (i == 0) s.first else s.second
                    val theirs = if (i == 0) s.second else s.first
                    Text(
                        "$mine", style = ChronoTheme.type.counter.copy(fontSize = 15.sp),
                        color = if (mine > theirs) c.text else c.muted, textAlign = TextAlign.Center, modifier = Modifier.width(SET_COLUMN),
                    )
                }
                if (countsGames) {
                    Text(
                        "${state.games[i]}", style = ChronoTheme.type.counter.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        color = c.text, textAlign = TextAlign.Center, modifier = Modifier.width(TOTAL_COLUMN),
                    )
                }
                Text(
                    "${state.setsWon[i]}", style = ChronoTheme.type.counter.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = c.text, textAlign = TextAlign.End, modifier = Modifier.width(TOTAL_COLUMN),
                )
            }
        }
    }
}

@Composable
private fun PointHalf(
    player: Player,
    label: String,
    games: Int?,
    serving: Boolean,
    canPickServe: Boolean,
    enabled: Boolean,
    onPoint: () -> Unit,
    onServe: () -> Unit,
    modifier: Modifier,
) {
    val c = ChronoTheme.colors
    val accent = parseHex(player.colorHex)
    val shape = RoundedCornerShape(10.dp)
    val pointLabel = stringResource(Res.string.point_to, player.name)
    val description = listOfNotNull(
        player.name,
        label,
        games?.let { stringResource(Res.string.games_speech, it) },
        stringResource(Res.string.serving_speech).takeIf { serving },
    ).joinToString(", ")
    val servesFirst = stringResource(Res.string.serves_first_named, player.name)
    BoxWithConstraints(
        modifier.clip(shape).background(c.raised).border(if (serving) 2.dp else 1.dp, if (serving) accent else c.outline, shape)
            .clickable(enabled = enabled, onClickLabel = pointLabel, role = Role.Button, onClick = onPoint),
    ) {
        val big = with(LocalDensity.current) { (minOf(maxHeight * 0.45f, maxWidth * 0.32f)).toSp() }
        Column(
            Modifier.fillMaxSize().padding(10.dp).clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                if (!enabled) disabled()
                onClick(pointLabel) { if (enabled) onPoint(); enabled }
                if (canPickServe && !serving) customActions = listOf(CustomAccessibilityAction(servesFirst) { onServe(); true })
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(width = 4.dp, height = 16.dp).background(accent))
                Text(player.name.uppercase(), style = ChronoTheme.type.label, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(label, style = ChronoTheme.type.score.copy(fontSize = big, lineHeight = big), color = c.text, maxLines = 1)
            }
            when {
                serving -> ServeTag(stringResource(Res.string.serving_caps), filled = true, accent = accent, onClick = null)
                canPickServe -> ServeTag(stringResource(Res.string.serve_caps), filled = false, accent = accent, onClick = onServe)
                else -> Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun ServeTag(text: String, filled: Boolean, accent: Color, onClick: (() -> Unit)?) {
    val c = ChronoTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.heightIn(min = 28.dp).clip(shape)
            .then(if (filled) Modifier.background(c.surface) else Modifier.border(1.dp, c.outline, shape))
            .then(if (onClick != null) Modifier.clickable(onClickLabel = stringResource(Res.string.serves_first), onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (filled) accent else c.muted))
        Text(text, style = ChronoTheme.type.label.copy(fontSize = 11.sp), color = if (filled) c.text else c.muted)
    }
}

// Bowling

/** Ten-pin bowling: a score sheet line for every bowler, and a pin keypad for the one on turn. */
@Composable
fun BowlingBoard(
    session: GameSession,
    outcome: Outcome,
    onRoll: (pins: Int) -> Unit,
    onUndo: () -> Unit,
    onEditSeat: (playerId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ChronoTheme.colors
    val rules = session.options.bowling ?: return
    val state = session.bowlingState() ?: return
    val players = session.players.sortedBy { it.seatIndex }
    val shape = RoundedCornerShape(10.dp)
    val standing = state.activeId?.let { state.lines[it]?.standing }
    Column(modifier.clip(shape).background(c.surface).border(1.dp, c.outline, shape)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            players.forEach { p ->
                val line = state.lines[p.id] ?: return@forEach
                BowlingLineCard(p, line, rules.frames, active = p.id == state.activeId, winner = p.id in outcome.winners) { onEditSeat(p.id) }
            }
        }
        if (!outcome.finished && standing != null) {
            PinKeypad(standing, canUndo = session.plays.isNotEmpty(), onRoll = onRoll, onUndo = onUndo)
        }
    }
}

@Composable
private fun BowlingLineCard(player: Player, line: BowlingLine, frames: Int, active: Boolean, winner: Boolean, onEdit: () -> Unit) {
    val c = ChronoTheme.colors
    val accent = parseHex(player.colorHex)
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (active) c.raised else c.surface)
            .border(if (active) 2.dp else 1.dp, if (active) accent else c.outline, shape)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(Res.string.edit_named, player.name), onClick = onEdit),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(width = 4.dp, height = 16.dp).background(accent))
            Text(
                player.name.uppercase() + if (active) (" " + stringResource(Res.string.bowling_active_suffix)) else if (winner) (" " + stringResource(Res.string.wins_suffix_caps)) else "",
                style = ChronoTheme.type.label.copy(fontWeight = if (active || winner) FontWeight.Bold else FontWeight.Medium),
                color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text("${line.score}", style = ChronoTheme.type.counter.copy(fontSize = 22.sp), color = c.text)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            (0 until frames).forEach { i ->
                val last = i == frames - 1
                val frame = line.frames.getOrNull(i).orEmpty()
                val marks = bowlingMarks(frame)
                val total = line.totals.getOrNull(i)
                val boxShape = RoundedCornerShape(4.dp)
                val frameSpeech = stringResource(
                    Res.string.frame_speech, i + 1,
                    if (frame.isEmpty()) stringResource(Res.string.not_bowled) else marks.joinToString(" "),
                ) + (total?.let { ", " + stringResource(Res.string.total_speech, it) } ?: "")
                Column(
                    Modifier.weight(if (last) 1.5f else 1f).clip(boxShape).border(1.dp, c.outline, boxShape)
                        .clearAndSetSemantics {
                            contentDescription = frameSpeech
                        }
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("${i + 1}", style = ChronoTheme.type.label.copy(fontSize = 8.sp), color = c.muted)
                    Text(
                        marks.joinToString(" ").ifEmpty { " " },
                        style = ChronoTheme.type.counter.copy(fontSize = 12.sp), color = c.text, maxLines = 1,
                    )
                    Text(total?.toString() ?: " ", style = ChronoTheme.type.counter.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold), color = c.text, maxLines = 1)
                }
            }
        }
    }
}

/** Pins 0 to 10; keys above the pins standing are off. All the standing pins read X (strike) or / (spare). */
@Composable
private fun PinKeypad(standing: Int, canUndo: Boolean, onRoll: (Int) -> Unit, onUndo: () -> Unit) {
    val c = ChronoTheme.colors
    Column(Modifier.fillMaxWidth().background(c.background).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(0..5, 6..10).forEach { range ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                range.forEach { pins ->
                    val label = when {
                        pins == standing && standing == 10 -> "X"
                        pins == standing && pins > 0 -> "/"
                        pins == 0 -> "–"
                        else -> "$pins"
                    }
                    val spoken = when (label) {
                        "X" -> stringResource(Res.string.strike)
                        "/" -> stringResource(Res.string.spare_pins, pins)
                        "–" -> stringResource(Res.string.no_pins)
                        else -> stringResource(Res.string.pins_count, pins)
                    }
                    PinKey(label, spoken, enabled = pins <= standing, modifier = Modifier.weight(1f)) { onRoll(pins) }
                }
                if (range.first == 6) {
                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        Modifier.weight(1f).heightIn(min = MinTouch + 8.dp).clip(shape).border(1.dp, c.outline, shape)
                            .clickable(enabled = canUndo, onClickLabel = stringResource(Res.string.undo_last_ball), role = Role.Button, onClick = onUndo),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(ChronoIcons.Undo, stringResource(Res.string.undo_last_ball), Modifier.size(22.dp), tint = if (canUndo) c.muted else c.muted.copy(alpha = 0.35f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PinKey(label: String, spoken: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = ChronoTheme.colors
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier.heightIn(min = MinTouch + 8.dp).clip(shape).background(c.surface).border(1.dp, c.outline, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                if (!enabled) disabled()
                onClick(spoken) { if (enabled) onClick(); enabled }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, style = ChronoTheme.type.counter.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium),
            color = if (enabled) c.text else c.muted.copy(alpha = 0.45f),
        )
    }
}
