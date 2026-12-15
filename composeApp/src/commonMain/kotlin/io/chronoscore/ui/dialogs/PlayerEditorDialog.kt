package io.chronoscore.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.GameAction
import io.chronoscore.model.Accents
import io.chronoscore.model.SeatPattern
import io.chronoscore.model.Limits
import io.chronoscore.model.Mark
import io.chronoscore.model.MatchOptions
import io.chronoscore.model.Player
import io.chronoscore.model.Profile
import io.chronoscore.model.SubCounterPresets
import io.chronoscore.model.TeamMember
import io.chronoscore.ui.builtInName
import io.chronoscore.ui.formatDuration
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoShapes
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.ui.theme.parseHex
import io.chronoscore.resources.*
import org.jetbrains.compose.resources.stringResource

private const val CLOCK_STEP_MS = 60_000L

/** Edit one seat: name, color, counters, direct entry, rotation, removal. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerEditorDialog(
    player: Player,
    canRemove: Boolean,
    rotated: Boolean,
    dispatch: (GameAction) -> Unit,
    onSetScore: () -> Unit,
    onDismiss: () -> Unit,
    options: MatchOptions = MatchOptions(),
    isActive: Boolean = false,
    isMonarch: Boolean = false,
    isInitiative: Boolean = false,
    profiles: List<Profile> = emptyList(),
    onSaveProfile: () -> Unit = {},
    /** Every seat at the table, for "Use these steps on every seat". */
    seatIds: List<String> = listOf(player.id),
    /** Dealer rotation: this seat deals the current round. */
    isDealer: Boolean = false,
) {
    var name by remember(player.id) { mutableStateOf(player.name) }
    var customCounter by remember { mutableStateOf("") }
    var confirmRemove by remember { mutableStateOf(false) }
    val c = ChronoTheme.colors

    val commitName = { if (name != player.name) dispatch(GameAction.RenamePlayer(player.id, name)) }
    val close = {
        commitName()
        onDismiss()
    }

    DialogFrame(stringResource(Res.string.edit_seat), close, rotated = rotated, maxWidth = 420.dp) {
        ChronoTextField(value = name, onValueChange = { name = it }, label = stringResource(Res.string.name), maxLength = Limits.MAX_NAME_LENGTH)

        // In darts the score comes from the darts thrown; a typed score would be overwritten by the next dart.
        val darts = options.darts != null
        SectionLabel(stringResource(Res.string.seat))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!darts) {
                Pill(stringResource(Res.string.set_score), Modifier.weight(1f), leadingIcon = ChronoIcons.Keypad) {
                    commitName()
                    onSetScore()
                }
            }
            Pill(stringResource(Res.string.flip_180), Modifier.weight(1f), leadingIcon = ChronoIcons.Rotate) {
                dispatch(GameAction.RotateSeat(player.id, 180))
                close()
            }
        }
        Row(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.angle, player.rotation), style = ChronoTheme.type.body, color = c.text, modifier = Modifier.weight(1f))
            Pill("−${Limits.ROTATION_STEP}°", Modifier.weight(1f)) { dispatch(GameAction.RotateSeat(player.id, -Limits.ROTATION_STEP)) }
            Pill("+${Limits.ROTATION_STEP}°", Modifier.weight(1f)) { dispatch(GameAction.RotateSeat(player.id, Limits.ROTATION_STEP)) }
        }

        SectionLabel(stringResource(Res.string.in_this_match))
        // Darts pass the turn after each visit; Undo on the keypad gives it back.
        if (options.turnTracking && !darts) {
            Pill(if (isActive) stringResource(Res.string.their_turn) else stringResource(Res.string.give_turn), Modifier.fillMaxWidth(), enabled = !isActive) {
                dispatch(GameAction.SetActivePlayer(player.id))
                close()
            }
        }
        // One control for the seat's result: Out (conceded, or marked Loser) and Winner exclude each other.
        val out = player.conceded || player.mark == Mark.LOSER
        Segmented(
            options = listOf(stringResource(Res.string.result_auto), stringResource(Res.string.winner), stringResource(Res.string.result_out)),
            selectedIndex = when {
                out -> 2
                player.mark == Mark.WINNER -> 1
                else -> 0
            },
            onSelect = { i ->
                when (i) {
                    0 -> if (player.conceded) dispatch(GameAction.SetConceded(player.id, false))
                         else dispatch(GameAction.SetMark(player.id, null, Mark.NONE))
                    1 -> dispatch(GameAction.SetMark(player.id, null, Mark.WINNER))
                    else -> if (!out) dispatch(GameAction.SetConceded(player.id, true))
                }
            },
        )
        Note(stringResource(Res.string.result_note))
        player.clockMillis?.let { bank ->
            // Timer mode: penalties, handicaps, or reviving a seat that ran out by mistake.
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    (stringResource(Res.string.summary_chess_clock) + " ") + formatDuration(bank), style = ChronoTheme.type.counter.copy(fontSize = 15.sp),
                    color = if (bank <= 0) c.negative else c.text, modifier = Modifier.weight(1f),
                )
                Pill(stringResource(Res.string.minus_one_min), Modifier.weight(1f)) { dispatch(GameAction.AdjustClock(player.id, -CLOCK_STEP_MS)) }
                Pill(stringResource(Res.string.plus_one_min), Modifier.weight(1f)) { dispatch(GameAction.AdjustClock(player.id, CLOCK_STEP_MS)) }
            }
        }
        if (options.rotateDealer && !darts) {
            Pill(if (isDealer) stringResource(Res.string.deals_this_round) else stringResource(Res.string.deal_this_round), Modifier.fillMaxWidth(), enabled = !isDealer) {
                dispatch(GameAction.SetDealer(player.id))
            }
        }
        if (options.mtgExtras) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(stringResource(Res.string.monarch), Modifier.weight(1f), selected = isMonarch, leadingIcon = ChronoIcons.Crown) {
                    dispatch(GameAction.SetMonarch(if (isMonarch) null else player.id))
                }
                Pill(stringResource(Res.string.initiative), Modifier.weight(1f), selected = isInitiative) {
                    dispatch(GameAction.SetInitiative(if (isInitiative) null else player.id))
                }
            }
        }

        if (player.isTeam) TeamEditor(player, profiles, dispatch)
        else SavedPlayer(player, name, profiles, dispatch, commitName, onSaveProfile) { name = it }

        SectionLabel(stringResource(Res.string.seat_color))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Accents.all.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { hex -> Swatch(hex, hex == player.colorHex, Modifier.weight(1f)) { dispatch(GameAction.SetColor(player.id, hex)) } }
                }
            }
        }
        SectionLabel(stringResource(Res.string.pattern))
        Segmented(
            options = SeatPattern.entries.map { it.label },
            selectedIndex = player.pattern.ordinal,
            onSelect = { dispatch(GameAction.SetPattern(player.id, SeatPattern.entries[it])) },
        )

        SectionLabel(stringResource(Res.string.counters_count, player.subCounters.size, Limits.MAX_SUB_COUNTERS))
        player.subCounters.forEach { counter ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    builtInName(counter.name), style = ChronoTheme.type.body, color = if (counter.hidden) c.muted else c.text,
                    modifier = Modifier.weight(1f),
                )
                Text("${counter.value}", style = ChronoTheme.type.counter.copy(fontSize = 17.sp), color = c.text)
                // Hidden counters keep counting but leave the table, e.g. Energy until it matters.
                IconTap(
                    if (counter.hidden) ChronoIcons.EyeOff else ChronoIcons.Eye,
                    if (counter.hidden) stringResource(Res.string.show_counter, builtInName(counter.name)) else stringResource(Res.string.hide_counter, builtInName(counter.name)),
                    tint = c.muted,
                ) { dispatch(GameAction.SetCounterHidden(player.id, counter.id, !counter.hidden)) }
                IconTap(ChronoIcons.Trash, stringResource(Res.string.remove_named, builtInName(counter.name)), tint = c.muted) {
                    dispatch(GameAction.RemoveSubCounter(player.id, counter.id))
                }
            }
        }
        if (player.subCounters.size < Limits.MAX_SUB_COUNTERS) {
            val existing = player.subCounters.map { it.name.lowercase() }.toSet()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SubCounterPresets.filter { it.lowercase() !in existing }.forEach { preset ->
                    Pill(preset) { dispatch(GameAction.AddSubCounter(player.id, preset)) }
                }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChronoTextField(
                    value = customCounter,
                    onValueChange = { customCounter = it },
                    placeholder = stringResource(Res.string.custom_counter),
                    maxLength = Limits.MAX_NAME_LENGTH,
                    showCounter = false,
                    modifier = Modifier.weight(1f),
                )
                Pill(stringResource(Res.string.add), enabled = customCounter.isNotBlank()) {
                    dispatch(GameAction.AddSubCounter(player.id, customCounter))
                    customCounter = ""
                }
            }
        }

        // Taps count on the seat itself; the round sheet and darts enter scores another way.
        if (!darts && !options.sheetMode) StepEditor(player, seatIds, dispatch)

        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canRemove) {
                Pill(
                    if (confirmRemove) stringResource(Res.string.tap_to_confirm) else stringResource(Res.string.remove_seat), Modifier.weight(1f),
                    style = if (confirmRemove) PillStyle.DESTRUCTIVE else PillStyle.SECONDARY,
                ) {
                    if (confirmRemove) {
                        dispatch(GameAction.RemovePlayer(player.id))
                        onDismiss()
                    } else confirmRemove = true
                }
            }
            Pill(stringResource(Res.string.done), Modifier.weight(1f), style = PillStyle.PRIMARY, onClick = close)
        }
    }
}

/** A single-player seat: link it to a saved player, or turn it into a team. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedPlayer(
    player: Player,
    name: String,
    profiles: List<Profile>,
    dispatch: (GameAction) -> Unit,
    commitName: () -> Unit,
    onSaveProfile: () -> Unit,
    onName: (String) -> Unit,
) {
    SectionLabel(stringResource(Res.string.saved_player))
    val linked = profiles.firstOrNull { it.id == player.profileId }
    if (linked != null) {
        Note(stringResource(Res.string.stats_count_toward, linked.name))
        Pill(stringResource(Res.string.unlink_from, linked.name), Modifier.fillMaxWidth()) { dispatch(GameAction.SetProfile(player.id, null)) }
    } else {
        Pill(stringResource(Res.string.save_as_player, name.trim().ifEmpty { player.name }), Modifier.fillMaxWidth(), leadingIcon = ChronoIcons.Person) {
            commitName()
            onSaveProfile()
        }
    }
    val others = profiles.filter { it.id != player.profileId }
    if (others.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            others.forEach { profile ->
                Pill(profile.name, accent = parseHex(profile.colorHex)) {
                    onName(profile.name)
                    dispatch(GameAction.SetProfile(player.id, profile))
                }
            }
        }
    }

    Pill(stringResource(Res.string.make_team), Modifier.fillMaxWidth(), leadingIcon = ChronoIcons.Plus) {
        commitName()
        // The current player becomes the first member; the seat name becomes the team name.
        dispatch(GameAction.SetTeamMembers(player.id, listOf(TeamMember(name.trim().ifEmpty { player.name }, player.profileId))))
        dispatch(GameAction.SetProfile(player.id, null))
    }
}

/** A team seat: its members share the score, and stats count for each of them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeamEditor(player: Player, profiles: List<Profile>, dispatch: (GameAction) -> Unit) {
    val c = ChronoTheme.colors
    var newMember by remember(player.id) { mutableStateOf("") }
    val set = { members: List<TeamMember> -> dispatch(GameAction.SetTeamMembers(player.id, members)) }

    SectionLabel(stringResource(Res.string.team_count, player.members.size, Limits.MAX_TEAM_MEMBERS))
    player.members.forEachIndexed { index, member ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(member.name, style = ChronoTheme.type.body, color = c.text, modifier = Modifier.weight(1f))
            if (member.profileId != null) Text(stringResource(Res.string.saved), style = ChronoTheme.type.body.copy(fontSize = 13.sp), color = c.muted)
            IconTap(ChronoIcons.Trash, stringResource(Res.string.remove_named, member.name), tint = c.muted) {
                set(player.members.filterIndexed { i, _ -> i != index })
            }
        }
        MarkPicker(member.mark, neutral = stringResource(Res.string.seat)) { dispatch(GameAction.SetMark(player.id, index, it)) }
    }
    if (player.members.size < Limits.MAX_TEAM_MEMBERS) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChronoTextField(
                value = newMember,
                onValueChange = { newMember = it },
                placeholder = stringResource(Res.string.add_member),
                maxLength = Limits.MAX_NAME_LENGTH,
                showCounter = false,
                modifier = Modifier.weight(1f),
            )
            Pill(stringResource(Res.string.add), enabled = newMember.isNotBlank()) {
                set(player.members + TeamMember(newMember))
                newMember = ""
            }
        }
        val linked = player.members.mapNotNull { it.profileId }.toSet()
        val others = profiles.filter { it.id !in linked }
        if (others.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                others.forEach { profile ->
                    Pill(profile.name, accent = parseHex(profile.colorHex)) { set(player.members + TeamMember(profile.name, profile.id)) }
                }
            }
        }
    }
    Note(stringResource(Res.string.team_note))
}

/** Steps a counter can take: every one up to 10, then the round numbers games count in. */
private val StepLadder = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 15, 20, 25, 50, 100, 250, 500, 1000)

/** How much one tap adds or takes away, for the score and each counter of this seat. */
@Composable
private fun StepEditor(player: Player, seatIds: List<String>, dispatch: (GameAction) -> Unit) {
    SectionLabel(stringResource(Res.string.tap_step))
    StepRow(stringResource(Res.string.score), player.scoreStep) { dispatch(GameAction.SetStep(listOf(player.id), null, it)) }
    player.subCounters.forEach { counter ->
        StepRow(builtInName(counter.name), counter.step) { dispatch(GameAction.SetStep(listOf(player.id), counter.name, it)) }
    }
    if (seatIds.size > 1) {
        Pill(stringResource(Res.string.steps_every_seat), Modifier.fillMaxWidth()) {
            dispatch(GameAction.SetStep(seatIds, null, player.scoreStep))
            player.subCounters.forEach { dispatch(GameAction.SetStep(seatIds, it.name, it.step)) }
        }
    }
    Note(stringResource(Res.string.tap_step_note))
}

@Composable
private fun StepRow(label: String, step: Int, onStep: (Int) -> Unit) {
    val lower = StepLadder.lastOrNull { it < step }
    val higher = StepLadder.firstOrNull { it > step }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            label, style = ChronoTheme.type.body, color = ChronoTheme.colors.text, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Stepper(
            value = "±$step",
            onDecrement = { lower?.let(onStep) },
            onIncrement = { higher?.let(onStep) },
            decrementEnabled = lower != null,
            incrementEnabled = higher != null,
            label = stringResource(Res.string.step_of, label),
        )
    }
}

/** Short name of a seat pattern, for the picker. */
internal val SeatPattern.label: String
    @Composable get() = when (this) {
        SeatPattern.NONE -> stringResource(Res.string.none_pattern)
        SeatPattern.STRIPES -> stringResource(Res.string.stripes)
        SeatPattern.DOTS -> stringResource(Res.string.dots)
        SeatPattern.GRID -> stringResource(Res.string.grid)
        SeatPattern.WAVES -> stringResource(Res.string.waves)
    }

/** Auto/Seat · Winner · Loser, for a seat or one team member. */
@Composable
private fun MarkPicker(mark: Mark, neutral: String, onSelect: (Mark) -> Unit) {
    val marks = listOf(Mark.NONE, Mark.WINNER, Mark.LOSER)
    Segmented(
        options = listOf(neutral, stringResource(Res.string.winner), stringResource(Res.string.loser)),
        selectedIndex = marks.indexOf(mark),
        onSelect = { onSelect(marks[it]) },
    )
}

/** Rounded color swatch; the selected one takes a text-colored ring with a gap. */
@Composable
private fun Swatch(hex: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = ChronoTheme.colors
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(ChronoShapes.control)
            .border(2.dp, if (selected) c.text else androidx.compose.ui.graphics.Color.Transparent, ChronoShapes.control)
            .padding(4.dp)
            .clickable(onClickLabel = stringResource(Res.string.color_hex, hex), onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(4.dp)).background(parseHex(hex)))
    }
}
