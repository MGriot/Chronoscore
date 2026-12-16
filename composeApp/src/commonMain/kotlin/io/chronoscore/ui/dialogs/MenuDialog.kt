package io.chronoscore.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.GameAction
import io.chronoscore.model.Accents
import io.chronoscore.model.GameSession
import io.chronoscore.model.Limits
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoShapes
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.ui.theme.parseHex
import io.chronoscore.ui.theme.seatFill
import io.chronoscore.viewmodel.SeatStyle
import io.chronoscore.viewmodel.ThemeMode
import io.chronoscore.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Menu (UI kit · Menu & all seats), short enough for one phone screen: this match's game and
 * tools, then rows to New game, Saved matches, stats and Appearance. Reset scores sits apart
 * at the bottom, since it is the one action here that discards data.
 */
@Composable
fun MenuDialog(
    session: GameSession,
    knownGames: List<String>,
    dispatch: (GameAction) -> Unit,
    onCountersAllSeats: () -> Unit,
    onOpenLibrary: () -> Unit,
    onDismiss: () -> Unit,
    onNewGame: () -> Unit = {},
    onMatchOptions: () -> Unit = {},
    onStats: () -> Unit = {},
    onAppearance: () -> Unit = {},
    onShare: () -> Unit = {},
    onInvite: () -> Unit = {},
) {
    var currentGame by remember { mutableStateOf(session.gameName.orEmpty()) }
    var currentGameChanged by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var seatsAdded by remember { mutableIntStateOf(0) }

    DialogFrame(stringResource(Res.string.menu), onDismiss, maxWidth = 420.dp) {
        SectionLabel(stringResource(Res.string.this_match), topGap = 0.dp)
        GamePicker(
            value = currentGame,
            onValueChange = {
                currentGame = it
                currentGameChanged = true
                dispatch(GameAction.SetGameName(it.ifBlank { null }))
            },
            knownGames = knownGames,
            label = stringResource(Res.string.this_match_game),
        )
        if (currentGameChanged) {
            val name = currentGame.trim()
            Note(
                if (name.isEmpty()) stringResource(Res.string.filed_no_game)
                else stringResource(Res.string.filed_under, name),
            )
        }
        NavRow(stringResource(Res.string.match_options_row, session.options.shortSummary()), ChronoIcons.Options, onClick = onMatchOptions)
        NavRow(stringResource(Res.string.counters_every_seat), ChronoIcons.Plus, onClick = onCountersAllSeats)
        NavRow(stringResource(Res.string.share_standings), ChronoIcons.Share, onClick = onShare)
        NavRow(stringResource(Res.string.invite_players), ChronoIcons.Invite, onClick = onInvite)
        val seats = session.players.size
        val full = seats >= Limits.MAX_PLAYERS
        Pill(
            if (full) stringResource(Res.string.table_full, seats, Limits.MAX_PLAYERS) else stringResource(Res.string.add_seat_count, seats, Limits.MAX_PLAYERS),
            Modifier.fillMaxWidth(), leadingIcon = ChronoIcons.Person, enabled = !full,
        ) {
            dispatch(GameAction.AddPlayer)
            seatsAdded++
        }
        // The Menu covers the board, so say what the tap did.
        if (seatsAdded > 0) {
            Note(
                if (seatsAdded == 1) stringResource(Res.string.added_seat_named, session.players.last().name)
                else stringResource(Res.string.added_seats_count, seatsAdded),
            )
        }

        SectionLabel("Chronoscore")
        NavRow(stringResource(Res.string.new_game), ChronoIcons.Play, onClick = onNewGame)
        NavRow(stringResource(Res.string.saved_matches), ChronoIcons.Library, onClick = onOpenLibrary)
        NavRow(stringResource(Res.string.players_stats), ChronoIcons.Person, onClick = onStats)
        NavRow(stringResource(Res.string.appearance), ChronoIcons.Palette, onClick = onAppearance)

        Spacer(Modifier.height(12.dp))
        Pill(
            if (confirmReset) stringResource(Res.string.tap_to_confirm) else stringResource(Res.string.reset_scores), Modifier.fillMaxWidth(),
            style = if (confirmReset) PillStyle.DESTRUCTIVE else PillStyle.SECONDARY,
        ) {
            if (confirmReset) {
                dispatch(GameAction.ResetScores)
                onDismiss()
            } else confirmReset = true
        }
    }
}

/** Seat style, theme and screen; device settings, not part of the match. */
@Composable
fun AppearanceDialog(
    themeMode: ThemeMode,
    seatStyle: SeatStyle,
    onThemeMode: (ThemeMode) -> Unit,
    onSeatStyle: (SeatStyle) -> Unit,
    onDismiss: () -> Unit,
    keepScreenOn: Boolean = true,
    onKeepScreenOn: (Boolean) -> Unit = {},
    haptics: Boolean = true,
    onHaptics: (Boolean) -> Unit = {},
) {
    DialogFrame(stringResource(Res.string.appearance), onDismiss, maxWidth = 420.dp) {
        SectionLabel(stringResource(Res.string.seat_style), topGap = 0.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SeatStylePreview(SeatStyle.NEUTRAL, seatStyle == SeatStyle.NEUTRAL, Modifier.weight(1f)) { onSeatStyle(SeatStyle.NEUTRAL) }
            SeatStylePreview(SeatStyle.COLORED, seatStyle == SeatStyle.COLORED, Modifier.weight(1f)) { onSeatStyle(SeatStyle.COLORED) }
        }
        SectionLabel(stringResource(Res.string.theme))
        Segmented(
            options = listOf(stringResource(Res.string.theme_system), stringResource(Res.string.theme_dark), stringResource(Res.string.theme_light)),
            selectedIndex = themeMode.ordinal,
            onSelect = { onThemeMode(ThemeMode.entries[it]) },
        )
        SectionLabel(stringResource(Res.string.screen))
        SwitchRow(
            stringResource(Res.string.keep_screen_on),
            stringResource(Res.string.keep_screen_on_note),
            keepScreenOn,
            onChange = onKeepScreenOn,
        )
        SwitchRow(
            stringResource(Res.string.vibrate_on_taps),
            stringResource(Res.string.vibrate_note),
            haptics,
            onChange = onHaptics,
        )
    }
}

/** Mini 2×2 table preview for the seat style choice. */
@Composable
private fun SeatStylePreview(style: SeatStyle, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = ChronoTheme.colors
    val accents = listOf(Accents.BLUE, Accents.ROSE, Accents.GREEN, Accents.AMBER).map(::parseHex)
    Column(
        modifier
            .clip(ChronoShapes.dialog)
            .background(c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.text else c.outline, ChronoShapes.dialog)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        accents.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { accent ->
                    Row(
                        Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(4.dp))
                            .background(if (style == SeatStyle.COLORED) seatFill(accent) else c.raised),
                    ) {
                        Box(Modifier.width(3.dp).height(26.dp).background(if (style == SeatStyle.COLORED) Color.Transparent else accent))
                    }
                }
            }
        }
        Spacer(Modifier.size(2.dp))
        Text(
            if (style == SeatStyle.NEUTRAL) stringResource(Res.string.style_neutral) else stringResource(Res.string.style_colored),
            style = ChronoTheme.type.body.copy(fontSize = 14.sp), color = c.text,
        )
    }
}
