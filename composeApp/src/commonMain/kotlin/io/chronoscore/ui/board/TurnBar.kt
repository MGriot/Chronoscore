package io.chronoscore.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.Outcome
import io.chronoscore.model.DayNight
import io.chronoscore.model.GameSession
import io.chronoscore.model.TimeBonus
import io.chronoscore.ui.dialogs.IconTap
import io.chronoscore.ui.dialogs.Pill
import io.chronoscore.ui.dialogs.PillStyle
import io.chronoscore.ui.formatDuration
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoShapes
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.ui.theme.MinTouch
import io.chronoscore.ui.theme.parseHex
import io.chronoscore.resources.*
import org.jetbrains.compose.resources.stringResource

/** True when the session shows anything in the turn bar. */
fun GameSession.showsTurnBar(): Boolean =
    // Bowling shows whose frame it is on its own sheet, and the frames move the turn.
    (options.turnTracking && options.bowling == null) || options.matchClock || (options.mtgExtras && dayNight != null)

/**
 * Turn controls on the center line: Previous · whose turn (with turn time or countdown) ·
 * match clock with pause · Next. Parts appear only for the options that are on.
 */
@Composable
fun TurnBar(
    session: GameSession,
    now: Long,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleClock: () -> Unit,
) {
    val c = ChronoTheme.colors
    val o = session.options
    val active = session.activePlayerId?.let(session::player)
    val timing = session.timing
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
        val narrow = maxWidth < 360.dp
        Row(
            Modifier.widthIn(max = 520.dp).fillMaxWidth()
                .clip(ChronoShapes.hub).background(c.surface).border(1.dp, c.outline, ChronoShapes.hub)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // In darts, Undo on the keypad takes the turn back with the last dart; the arrow stays,
            // disabled, so the bar keeps the same shape in every game.
            if (o.turnTracking) IconTap(ChronoIcons.ChevronLeft, stringResource(Res.string.previous_turn), enabled = o.darts == null, onClick = onPrevious)
            Row(Modifier.weight(1f).heightIn(min = MinTouch), verticalAlignment = Alignment.CenterVertically) {
                if (o.turnTracking && active != null) {
                    Box(Modifier.size(width = 4.dp, height = 22.dp).background(parseHex(active.colorHex)))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            active.name, style = ChronoTheme.type.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
                            color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        val clock = session.turnClock(active, now)
                        // A delay applies to the whole table, so it shows here once instead of on every tile.
                        val delay = o.timeControl?.takeIf { it.bonus == TimeBonus.DELAY }?.bonusLabel()
                        val detail = (if (narrow) "R" else "Round ") + session.round +
                            (o.winRule.roundLimit?.takeIf { o.darts == null }?.let { " / $it" } ?: "") +
                            (if (o.usesClock && clock != null) " · " + formatDuration(clock.millis) else "") +
                            (delay?.let { " · $it" } ?: "")
                        Text(
                            detail, style = ChronoTheme.type.counter.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            color = if (clock?.overtime == true) c.negative else c.muted,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (o.mtgExtras && session.dayNight != null) {
                    DayNightChip(session.dayNight == DayNight.DAY, showText = !narrow)
                    Spacer(Modifier.width(6.dp))
                }
                if (o.usesClock) ClockButton(o.matchClock, timing.liveMatchMillis(now), timing.isRunning, onToggleClock)
            }
            if (o.turnTracking) IconTap(ChronoIcons.ChevronRight, stringResource(Res.string.next_turn), onClick = onNext)
        }
    }
}

/**
 * Running: the match time (when the match clock is on) with a pause icon. Paused: a filled
 * Start button, since starting the clock is the most important control while it's stopped.
 */
@Composable
private fun ClockButton(showTime: Boolean, matchMillis: Long, running: Boolean, onClick: () -> Unit) {
    val c = ChronoTheme.colors
    Row(
        Modifier.heightIn(min = MinTouch).clip(ChronoShapes.control)
            .clickable(onClickLabel = if (running) stringResource(Res.string.pause_clock) else stringResource(Res.string.start_clock), onClick = onClick)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.clip(ChronoShapes.control).then(if (running) Modifier else Modifier.background(c.primary))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fg = if (running) c.text else c.onPrimary
            // Named only when no text beside it says what the button is.
            Icon(
                if (running) ChronoIcons.Pause else ChronoIcons.Play,
                when {
                    running && showTime -> stringResource(Res.string.match_clock_running)
                    running -> stringResource(Res.string.pause_clock)
                    else -> null
                },
                Modifier.size(18.dp), tint = if (running) c.muted else fg,
            )
            if (showTime) {
                Spacer(Modifier.width(6.dp))
                Text(formatDuration(matchMillis), style = ChronoTheme.type.counter.copy(fontSize = 15.sp), color = fg)
            } else if (!running) {
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.start), style = ChronoTheme.type.body.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = fg)
            }
        }
    }
}

/** Day / Night as a sun or moon, with the word when there is room. */
@Composable
private fun DayNightChip(day: Boolean, showText: Boolean) {
    val c = ChronoTheme.colors
    Row(
        Modifier.clip(RoundedCornerShape(4.dp)).border(1.dp, c.outline, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (day) ChronoIcons.Sun else ChronoIcons.Moon, if (day) stringResource(Res.string.day) else stringResource(Res.string.night), Modifier.size(14.dp), tint = c.text)
        if (showText) {
            Spacer(Modifier.width(4.dp))
            Text(
                if (day) stringResource(Res.string.day_caps) else stringResource(Res.string.night_caps), style = ChronoTheme.type.label.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = c.text, maxLines = 1,
            )
        }
    }
}

/** "Mara wins", "Mara & Theo tie" or a draw. */
@Composable
internal fun resultHeadline(session: GameSession, outcome: Outcome): String {
    val winners = outcome.winners.mapNotNull(session::player)
    return when (winners.size) {
        0 -> stringResource(Res.string.draw_nobody)
        1 -> stringResource(Res.string.named_wins, winners[0].name)
        else -> winners.joinToString(" & ") { it.name } + (" " + stringResource(Res.string.tie_suffix))
    }
}

/**
 * "Mara wins" (or a draw) once the win rule decides the match. It takes the turn bar's place,
 * with Rematch (same setup and players), End (the recap, then Home) and New game, so a finished
 * match isn't a dead end.
 */
@Composable
fun ResultBanner(
    session: GameSession,
    outcome: Outcome,
    onRematch: () -> Unit,
    onEnd: () -> Unit,
    onNewGame: () -> Unit,
    onShare: (() -> Unit)? = null,
) {
    if (!outcome.finished) return
    val c = ChronoTheme.colors
    val accent = outcome.winners.singleOrNull()?.let(session::player)?.colorHex?.let(::parseHex)
    val headline = @Composable { modifier: Modifier ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Icon(ChronoIcons.Trophy, null, Modifier.size(20.dp), tint = accent ?: c.text)
            Spacer(Modifier.width(8.dp))
            Text(
                resultHeadline(session, outcome), style = ChronoTheme.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            onShare?.let { IconTap(ChronoIcons.Share, stringResource(Res.string.share_result), onClick = it) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
        val frame = Modifier.widthIn(max = 560.dp).fillMaxWidth()
            .clip(ChronoShapes.hub).background(c.surface).border(1.dp, accent ?: c.outline, ChronoShapes.hub)
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
        if (maxWidth < 480.dp) {
            // On phones the actions take a second line, so the winner's name keeps the room.
            Column(frame) {
                headline(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().padding(end = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTap(ChronoIcons.Plus, stringResource(Res.string.new_game), onClick = onNewGame)
                    Spacer(Modifier.width(4.dp))
                    Pill(stringResource(Res.string.end_match), Modifier.weight(1f), onClick = onEnd)
                    Spacer(Modifier.width(8.dp))
                    Pill(stringResource(Res.string.rematch), Modifier.weight(1f), style = PillStyle.PRIMARY, onClick = onRematch)
                }
            }
        } else {
            Row(frame.padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                headline(Modifier.weight(1f))
                Pill(stringResource(Res.string.new_game), onClick = onNewGame)
                Spacer(Modifier.width(4.dp))
                Pill(stringResource(Res.string.end_match), onClick = onEnd)
                Spacer(Modifier.width(4.dp))
                Pill(stringResource(Res.string.rematch), style = PillStyle.PRIMARY, onClick = onRematch)
            }
        }
    }
}
