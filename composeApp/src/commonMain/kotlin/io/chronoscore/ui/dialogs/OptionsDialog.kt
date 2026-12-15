package io.chronoscore.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.ruleset
import io.chronoscore.engine.sanitized
import io.chronoscore.model.BowlingRules
import io.chronoscore.model.DartsGame
import io.chronoscore.model.DartsRules
import io.chronoscore.model.HandCalc
import io.chronoscore.model.Compare
import io.chronoscore.model.Limits
import io.chronoscore.model.Mark
import io.chronoscore.model.MatchOptions
import io.chronoscore.model.RallyRules
import io.chronoscore.model.RallySport
import io.chronoscore.model.ScoreSheet
import io.chronoscore.model.ResultRule
import io.chronoscore.model.TimeBonus
import io.chronoscore.model.TimeControl
import io.chronoscore.model.WinMode
import io.chronoscore.ui.board.bonusLabel
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.resources.*
import org.jetbrains.compose.resources.stringResource

private val TurnLimits = listOf(null, 30, 60, 120, 300)
private val TurnLimitLabels = listOf(null, "30s", "1m", "2m", "5m")

private val Compares = Compare.entries

private val BankMinutes = listOf(1, 3, 5, 10, 15, 30, 60)
private const val DEFAULT_ROUND_LIMIT = 10
private val BonusSeconds = listOf(2, 5, 10, 30)
/** "First to" legs and sets for darts. */
private val LegChoices = listOf(1, 2, 3, 4, 5, 6, 7)
private val SetChoices = listOf(1, 2, 3, 4, 5)

/**
 * Match options; every change applies immediately. The same screen edits the match on the
 * table ("Match options") and the setup of a new game, with a different [title].
 */
@Composable
fun OptionsDialog(
    options: MatchOptions,
    onChange: (MatchOptions) -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(Res.string.match_options),
) {
    DialogFrame(title, onDismiss, maxWidth = 440.dp, footer = { Pill(stringResource(Res.string.done), Modifier.fillMaxWidth(), style = PillStyle.PRIMARY, onClick = onDismiss) }) {
        OptionsEditor(options, onChange)
        Note(stringResource(Res.string.options_optional_note))
    }
}

/** Toggles for the optional features; shared by Match options and New game. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OptionsEditor(options: MatchOptions, onChange: (MatchOptions) -> Unit) {
    val set = { o: MatchOptions -> onChange(o.sanitized()) }

    if (options.ruleset != null) {
        // Set sports and bowling bring their own turns and result: only the match clock applies.
        SectionLabel(stringResource(Res.string.section_time), topGap = 0.dp)
        SwitchRow(stringResource(Res.string.match_clock), stringResource(Res.string.match_clock_note), options.matchClock) {
            set(options.copy(matchClock = it))
        }
        SportEditor(options, set)
        SheetEditor(options.scoreSheet) { set(options.withSheet(it)) }
        DartsEditor(options, set)
        return
    }

    SectionLabel(stringResource(Res.string.section_turns_time), topGap = 0.dp)
    SwitchRow(stringResource(Res.string.turn_tracker), stringResource(Res.string.turn_tracker_note), options.turnTracking) {
        set(options.copy(turnTracking = it))
    }
    if (options.darts == null && options.ruleset == null) {
        SwitchRow(
            stringResource(Res.string.pass_the_deal), stringResource(Res.string.pass_the_deal_note),
            options.rotateDealer,
        ) { set(options.copy(rotateDealer = it)) }
    }
    SwitchRow(stringResource(Res.string.match_clock), stringResource(Res.string.match_clock_note), options.matchClock) {
        set(options.copy(matchClock = it))
    }
    SwitchRow(
        stringResource(Res.string.seat_timers), stringResource(Res.string.seat_timers_note), options.seatTimers,
        enabled = options.turnTracking,
    ) { set(options.copy(seatTimers = it)) }
    Text(
        stringResource(Res.string.turn_limit), style = ChronoTheme.type.body,
        color = if (options.turnTracking) ChronoTheme.colors.text else ChronoTheme.colors.muted,
    )
    Segmented(
        options = TurnLimitLabels.map { it ?: stringResource(Res.string.off) },
        selectedIndex = TurnLimits.indexOf(options.turnLimitSeconds).coerceAtLeast(0),
        onSelect = { if (options.turnTracking) set(options.copy(turnLimitSeconds = TurnLimits[it])) },
    )
    if (!options.turnTracking) Note(stringResource(Res.string.turn_limit_note))

    TimerModeEditor(options, set)

    DartsEditor(options, set)
    SportEditor(options, set)
    SheetEditor(null) { set(options.withSheet(it)) }
    // Darts decide the result themselves.
    if (options.darts != null) return

    SectionLabel(stringResource(Res.string.section_winning))
    val rule = options.winRule
    Segmented(
        options = listOf(stringResource(Res.string.none), stringResource(Res.string.win_target), stringResource(Res.string.win_low_out), stringResource(Res.string.win_high_out)),
        selectedIndex = rule.mode.ordinal,
        onSelect = { i ->
            val mode = WinMode.entries[i]
            val target = when {
                mode == rule.mode -> rule.target
                mode == WinMode.TARGET_SCORE -> 10
                mode == WinMode.ELIMINATION_ABOVE -> 101
                else -> 0
            }
            set(options.copy(winRule = rule.copy(mode = mode, target = target)))
        },
    )
    when (rule.mode) {
        WinMode.NONE -> Note(stringResource(Res.string.win_none_note))
        WinMode.TARGET_SCORE -> {
            NumberField(stringResource(Res.string.target_score), rule.target) { set(options.copy(winRule = rule.copy(target = it))) }
            Segmented(
                options = listOf(stringResource(Res.string.highest_wins), stringResource(Res.string.lowest_wins)),
                selectedIndex = if (rule.lowestWins) 1 else 0,
                onSelect = { set(options.copy(winRule = rule.copy(lowestWins = it == 1))) },
            )
            Note(stringResource(Res.string.target_note))
        }
        WinMode.ELIMINATION -> {
            NumberField(stringResource(Res.string.out_at_or_below), rule.target) { set(options.copy(winRule = rule.copy(target = it))) }
            Note(stringResource(Res.string.out_below_note))
        }
        WinMode.ELIMINATION_ABOVE -> {
            NumberField(stringResource(Res.string.out_at_or_above), rule.target) { set(options.copy(winRule = rule.copy(target = it))) }
            Note(stringResource(Res.string.out_above_note))
        }
    }
    val limit = rule.roundLimit
    SwitchRow(
        stringResource(Res.string.round_limit),
        stringResource(Res.string.round_limit_note),
        limit != null,
    ) { on -> set(options.copy(winRule = rule.copy(roundLimit = if (on) DEFAULT_ROUND_LIMIT else null))) }
    if (limit != null) {
        NumberField(stringResource(Res.string.rounds), limit) { set(options.copy(winRule = rule.copy(roundLimit = it))) }
        // A target score already says which way wins; elimination games keep the most (or fewest penalty) points.
        if (rule.mode == WinMode.NONE) {
            Segmented(
                options = listOf(stringResource(Res.string.highest_wins), stringResource(Res.string.lowest_wins)),
                selectedIndex = if (rule.lowestWins) 1 else 0,
                onSelect = { set(options.copy(winRule = rule.copy(lowestWins = it == 1))) },
            )
        }
    }

    SectionLabel(stringResource(Res.string.result_rules))
    options.resultRules.forEachIndexed { index, r ->
        val update = { n: ResultRule -> set(options.copy(resultRules = options.resultRules.mapIndexed { i, old -> if (i == index) n else old })) }
        Text(stringResource(Res.string.rule_if_score), style = ChronoTheme.type.body, color = ChronoTheme.colors.text)
        Segmented(Compares.map { it.symbol }, Compares.indexOf(r.compare), onSelect = { update(r.copy(compare = Compares[it])) })
        NumberField(stringResource(Res.string.score), r.value) { update(r.copy(value = it)) }
        Segmented(listOf(stringResource(Res.string.winner), stringResource(Res.string.loser)), if (r.mark == Mark.WINNER) 0 else 1, onSelect = { update(r.copy(mark = if (it == 0) Mark.WINNER else Mark.LOSER)) })
        Pill(stringResource(Res.string.remove_rule), Modifier.fillMaxWidth()) { set(options.copy(resultRules = options.resultRules.filterIndexed { i, _ -> i != index })) }
    }
    if (options.resultRules.size < Limits.MAX_RESULT_RULES) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // A shortcut, not a rule; hidden when "out at or below" already knocks out a 0 score.
            val zeroAlreadyOut = rule.mode == WinMode.ELIMINATION && rule.target >= 0
            if (options.resultRules.isEmpty() && !zeroAlreadyOut) {
                Pill(stringResource(Res.string.rule_example), leadingIcon = ChronoIcons.Plus) { set(options.copy(resultRules = listOf(ResultRule(Compare.EQ, 0, Mark.LOSER)))) }
            }
            Pill(stringResource(Res.string.add_rule), leadingIcon = ChronoIcons.Plus) { set(options.copy(resultRules = options.resultRules + ResultRule())) }
        }
    }
    Note(stringResource(Res.string.result_rules_note))

    SectionLabel(stringResource(Res.string.section_game_extras))
    SwitchRow(
        stringResource(Res.string.mtg_extras),
        stringResource(Res.string.mtg_extras_note),
        options.mtgExtras,
    ) { set(options.copy(mtgExtras = it)) }

    SectionLabel(stringResource(Res.string.section_layout))
    SwitchRow(stringResource(Res.string.round_sheet), stringResource(Res.string.round_sheet_note), options.sheetMode) {
        set(options.copy(sheetMode = it))
    }
    if (options.sheetMode) {
        Text(stringResource(Res.string.hand_calculator), style = ChronoTheme.type.body, color = ChronoTheme.colors.text)
        val calcs = listOf<HandCalc?>(null) + HandCalc.entries
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            calcs.forEach { calc ->
                Pill(calc?.title ?: stringResource(Res.string.off), selected = options.handCalculator == calc) { set(options.copy(handCalculator = calc)) }
            }
        }
        Note(stringResource(Res.string.hand_calculator_note))
    }
}

/** Short description of the options that are on, e.g. "Turns · Clock · Target 10". */
@Composable
fun MatchOptions.summary(): String {
    val parts = summaryParts()
    return if (parts.isEmpty()) stringResource(Res.string.options_off) else parts.joinToString(" · ")
}

/** "3 on", or "Off": fits on a menu row where the full summary would be cut. */
@Composable
fun MatchOptions.shortSummary(): String = summaryParts().size.let { if (it == 0) stringResource(Res.string.options_off) else stringResource(Res.string.options_on_count, it) }

@Composable
private fun MatchOptions.summaryParts(): List<String> =
    buildList {
        if (turnTracking) add(stringResource(Res.string.summary_turns))
        if (rotateDealer) add(stringResource(Res.string.summary_dealer))
        if (matchClock) add(stringResource(Res.string.summary_clock))
        if (seatTimers) add(stringResource(Res.string.seat_timers))
        turnLimitSeconds?.let { add(if (it % 60 == 0) stringResource(Res.string.summary_turn_limit_min, it / 60) else stringResource(Res.string.summary_turn_limit_sec, it)) }
        timeControl?.let { add((stringResource(Res.string.summary_chess_clock) + " ") + formatBank(it.bankSeconds) + (it.bonusLabel()?.let { b -> " $b" } ?: "")) }
        when (winRule.mode) {
            WinMode.TARGET_SCORE -> add(stringResource(Res.string.summary_target, winRule.target) + if (winRule.lowestWins) (" " + stringResource(Res.string.summary_low_wins)) else "")
            WinMode.ELIMINATION -> add(stringResource(Res.string.summary_elimination))
            WinMode.ELIMINATION_ABOVE -> add(stringResource(Res.string.summary_out_at, winRule.target))
            WinMode.NONE -> Unit
        }
        rally?.let { add(it.sport.title + (" " + stringResource(Res.string.summary_best_of, it.setsToWin * 2 - 1)) + if (it.goldenPoint) (" " + stringResource(Res.string.summary_golden_point)) else "") }
        bowling?.let { add(if (it.frames == 10) stringResource(Res.string.bowling) else stringResource(Res.string.summary_bowling_frames, it.frames)) }
        scoreSheet?.let { add(it.name.ifBlank { stringResource(Res.string.score_sheet) } + (" " + stringResource(Res.string.summary_sheet_suffix))) }
        winRule.roundLimit?.takeIf { darts == null && rally == null && bowling == null }?.let { add(stringResource(Res.string.summary_rounds, it) + if (winRule.mode == WinMode.NONE && winRule.lowestWins) (" " + stringResource(Res.string.summary_low_wins)) else "") }
        darts?.let { d ->
            add(
                when (d.game) {
                    DartsGame.X01 -> "${d.start}" + if (d.doubleOut) (" " + stringResource(Res.string.summary_double_out)) else ""
                    DartsGame.CRICKET -> "Cricket"
                    DartsGame.AROUND_THE_CLOCK -> "Around the Clock"
                    DartsGame.SHANGHAI -> "Shanghai ${d.rounds}"
                },
            )
            if (d.playsLegs && d.sets > 1) add(stringResource(Res.string.summary_sets_of_legs, d.sets, d.legs))
            else if (d.playsLegs && d.legs > 1) add(stringResource(Res.string.summary_first_to_legs, d.legs))
        }
        if (sheetMode) add(handCalculator?.let { stringResource(Res.string.summary_calc_sheet, it.title) } ?: stringResource(Res.string.round_sheet))
        if (mtgExtras) add("MTG")
        resultRules.forEach {
            add(stringResource(if (it.mark == Mark.WINNER) Res.string.rule_summary_wins else Res.string.rule_summary_loses, it.compare.symbol, it.value))
        }
    }

/**
 * Timer mode: a chess clock for every seat. Turning it on also turns on the turn tracker,
 * since the clock follows the active seat.
 */
@Composable
private fun TimerModeEditor(options: MatchOptions, set: (MatchOptions) -> Unit) {
    val control = options.timeControl
    SwitchRow(
        stringResource(Res.string.timer_mode), stringResource(Res.string.timer_mode_note),
        control != null,
    ) { on -> set(options.copy(turnTracking = options.turnTracking || on, timeControl = if (on) TimeControl() else null)) }
    if (control == null) return
    val update = { t: TimeControl -> set(options.copy(timeControl = t)) }

    Text(stringResource(Res.string.time_per_seat), style = ChronoTheme.type.body, color = ChronoTheme.colors.text)
    Segmented(
        options = BankMinutes.map { "${it}m" },
        selectedIndex = BankMinutes.indexOf(control.bankSeconds / 60).coerceAtLeast(0),
        onSelect = { update(control.copy(bankSeconds = BankMinutes[it] * 60)) },
    )
    Text(stringResource(Res.string.bonus_per_turn), style = ChronoTheme.type.body, color = ChronoTheme.colors.text)
    Segmented(
        options = listOf(stringResource(Res.string.none), stringResource(Res.string.increment), stringResource(Res.string.delay)),
        selectedIndex = control.bonus.ordinal,
        onSelect = { i ->
            val bonus = TimeBonus.entries[i]
            update(control.copy(bonus = bonus, bonusSeconds = if (bonus == TimeBonus.NONE) 0 else control.bonusSeconds.takeIf { it > 0 } ?: 5))
        },
    )
    if (control.bonus != TimeBonus.NONE) {
        Segmented(
            options = BonusSeconds.map { "${it}s" },
            selectedIndex = BonusSeconds.indexOf(control.bonusSeconds).coerceAtLeast(0),
            onSelect = { update(control.copy(bonusSeconds = BonusSeconds[it])) },
        )
    }
    Text(stringResource(Res.string.when_time_runs_out), style = ChronoTheme.type.body, color = ChronoTheme.colors.text)
    Segmented(
        options = listOf(stringResource(Res.string.seat_is_out), stringResource(Res.string.overtime)),
        selectedIndex = if (control.outOnTimeout) 0 else 1,
        onSelect = { update(control.copy(outOnTimeout = it == 0)) },
    )
    Note(
        when (control.bonus) {
            TimeBonus.NONE -> stringResource(Res.string.clock_starts_paused)
            TimeBonus.INCREMENT -> stringResource(Res.string.increment_note)
            TimeBonus.DELAY -> stringResource(Res.string.delay_note)
        } + if (control.outOnTimeout) (" " + stringResource(Res.string.timeout_out_note))
        else (" " + stringResource(Res.string.timeout_overtime_note)),
    )
}

/** Set sports and bowling: the sport, how long the match is, and its scoring options. */
@Composable
private fun SportEditor(options: MatchOptions, set: (MatchOptions) -> Unit) {
    val rally = options.rally
    val bowling = options.bowling
    var picking by remember { mutableStateOf(false) }
    SectionLabel(stringResource(Res.string.section_sports))
    val current = when {
        rally != null -> rally.sport.title
        bowling != null -> stringResource(Res.string.bowling)
        else -> stringResource(Res.string.off)
    }
    Pill(
        stringResource(Res.string.sport_row, current), Modifier.fillMaxWidth(), textAlign = TextAlign.Start,
        trailingIcon = if (picking) ChronoIcons.ChevronUp else ChronoIcons.ArrowRight,
    ) { picking = !picking }
    if (picking) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(stringResource(Res.string.off), Modifier.fillMaxWidth(), selected = rally == null && bowling == null, textAlign = TextAlign.Start) {
                set(options.copy(rally = null, bowling = null)); picking = false
            }
            RallySport.entries.forEach { sport ->
                Pill(sport.title, Modifier.fillMaxWidth(), selected = rally?.sport == sport, textAlign = TextAlign.Start) {
                    set(options.copy(rally = sport.defaultRules(), bowling = null, darts = null, scoreSheet = null)); picking = false
                }
            }
            Pill(stringResource(Res.string.bowling), Modifier.fillMaxWidth(), selected = bowling != null, textAlign = TextAlign.Start) {
                set(options.copy(rally = null, bowling = BowlingRules(), darts = null, scoreSheet = null)); picking = false
            }
        }
    }
    when {
        rally != null -> {
            val update = { r: RallyRules -> set(options.copy(rally = r)) }
            Text(stringResource(Res.string.best_of), style = ChronoTheme.type.body, color = ChronoTheme.colors.text)
            val choices = rally.sport.setChoices
            Segmented(
                options = choices.map { "${it * 2 - 1}" },
                selectedIndex = choices.indexOf(rally.setsToWin).coerceAtLeast(0),
                onSelect = { update(rally.copy(setsToWin = choices[it])) },
            )
            if (rally.sport.countsGames) {
                SwitchRow(stringResource(Res.string.golden_point), stringResource(Res.string.golden_point_note), rally.goldenPoint) {
                    update(rally.copy(goldenPoint = it))
                }
                SwitchRow(stringResource(Res.string.match_tie_break), stringResource(Res.string.match_tie_break_note), rally.superTieBreak, enabled = rally.setsToWin > 1) {
                    update(rally.copy(superTieBreak = it))
                }
            }
            Note(rally.sport.rulesNote + (" " + stringResource(Res.string.rally_tap_note)))
        }
        bowling != null -> {
            Text(stringResource(Res.string.frames), style = ChronoTheme.type.body, color = ChronoTheme.colors.text)
            Segmented(
                options = FrameChoices.map { "$it" },
                selectedIndex = FrameChoices.indexOf(bowling.frames).coerceAtLeast(0),
                onSelect = { set(options.copy(bowling = bowling.copy(frames = FrameChoices[it]))) },
            )
            Note(stringResource(Res.string.bowling_note))
        }
        else -> Note(stringResource(Res.string.sports_note))
    }
}

private val FrameChoices = listOf(10, 5, 3)

/** A sheet replaces a sport or darts game; clearing it leaves the rest as it was. */
private fun MatchOptions.withSheet(sheet: ScoreSheet?) =
    if (sheet == null) copy(scoreSheet = null) else copy(scoreSheet = sheet, rally = null, bowling = null, darts = null)

val RallySport.title: String
    @Composable get() = when (this) {
        RallySport.TENNIS -> "Tennis"
        RallySport.PADEL -> "Padel"
        RallySport.TABLE_TENNIS -> stringResource(Res.string.table_tennis)
        RallySport.BADMINTON -> "Badminton"
        RallySport.VOLLEYBALL -> stringResource(Res.string.volleyball)
        RallySport.BEACH_VOLLEYBALL -> stringResource(Res.string.beach_volleyball)
    }

/** Sets (or games) to win that the sport is played to: best of 1, 3, 5 (and 7 in table tennis). */
private val RallySport.setChoices: List<Int>
    get() = if (this == RallySport.TABLE_TENNIS) listOf(1, 2, 3, 4) else listOf(1, 2, 3)

/** The usual match for the sport. */
fun RallySport.defaultRules(): RallyRules = when (this) {
    RallySport.TENNIS -> RallyRules(this, setsToWin = 2)
    RallySport.PADEL -> RallyRules(this, setsToWin = 2, goldenPoint = true)
    RallySport.TABLE_TENNIS -> RallyRules(this, setsToWin = 3)
    RallySport.BADMINTON -> RallyRules(this, setsToWin = 2)
    RallySport.VOLLEYBALL -> RallyRules(this, setsToWin = 3)
    RallySport.BEACH_VOLLEYBALL -> RallyRules(this, setsToWin = 2)
}

private val RallySport.rulesNote: String
    @Composable get() = when (this) {
        RallySport.TENNIS, RallySport.PADEL -> stringResource(Res.string.tennis_rules_note)
        RallySport.TABLE_TENNIS -> stringResource(Res.string.table_tennis_rules_note)
        RallySport.BADMINTON -> stringResource(Res.string.badminton_rules_note)
        RallySport.VOLLEYBALL -> stringResource(Res.string.volleyball_rules_note)
        RallySport.BEACH_VOLLEYBALL -> stringResource(Res.string.beach_rules_note)
    }

/** Darts mode: the game, and its rules. Changing them starts the scores over. */
@Composable
private fun DartsEditor(options: MatchOptions, set: (MatchOptions) -> Unit) {
    val darts = options.darts
    var picking by remember { mutableStateOf(false) }
    SectionLabel(stringResource(Res.string.darts))
    val current = darts?.let { d -> DartsGames.first { it.first == d.game }.second } ?: stringResource(Res.string.off)
    Pill(
        stringResource(Res.string.darts_game_row, current), Modifier.fillMaxWidth(), textAlign = TextAlign.Start,
        trailingIcon = if (picking) ChronoIcons.ChevronUp else ChronoIcons.ArrowRight,
    ) { picking = !picking }
    if (picking) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (listOf<Pair<DartsGame?, String>>(null to stringResource(Res.string.off)) + DartsGames).forEach { (game, label) ->
                Pill(label, Modifier.fillMaxWidth(), selected = darts?.game == game, textAlign = TextAlign.Start) {
                    set(options.copy(darts = game?.let { (darts ?: DartsRules()).copy(game = it) }))
                    picking = false
                }
            }
        }
    }
    if (darts == null) {
        Note(stringResource(Res.string.darts_note))
        return
    }
    val update = { d: DartsRules -> set(options.copy(darts = d)) }
    when (darts.game) {
        DartsGame.X01 -> {
            Segmented(
                options = X01Starts.map { "$it" },
                selectedIndex = X01Starts.indexOf(darts.start).coerceAtLeast(0),
                onSelect = { update(darts.copy(start = X01Starts[it])) },
            )
            SwitchRow(stringResource(Res.string.double_out), stringResource(Res.string.double_out_note), darts.doubleOut) { update(darts.copy(doubleOut = it)) }
            SwitchRow(stringResource(Res.string.double_in), stringResource(Res.string.double_in_note), darts.doubleIn) { update(darts.copy(doubleIn = it)) }
        }
        DartsGame.SHANGHAI -> Segmented(
            options = ShanghaiRounds.map { stringResource(Res.string.summary_rounds, it) },
            selectedIndex = ShanghaiRounds.indexOf(darts.rounds).coerceAtLeast(0),
            onSelect = { update(darts.copy(rounds = ShanghaiRounds[it])) },
        )
        else -> Unit
    }
    if (darts.playsLegs) {
        Text(stringResource(Res.string.legs_to_win) + if (darts.sets > 1) (" " + stringResource(Res.string.legs_a_set)) else "", style = ChronoTheme.type.body, color = ChronoTheme.colors.text)
        Segmented(
            options = LegChoices.map { "$it" },
            selectedIndex = LegChoices.indexOf(darts.legs).coerceAtLeast(0),
            onSelect = { update(darts.copy(legs = LegChoices[it])) },
        )
        Text(stringResource(Res.string.sets), style = ChronoTheme.type.body, color = ChronoTheme.colors.text)
        Segmented(
            options = SetChoices.map { if (it == 1) stringResource(Res.string.none) else "$it" },
            selectedIndex = SetChoices.indexOf(darts.sets).coerceAtLeast(0),
            onSelect = { update(darts.copy(sets = SetChoices[it])) },
        )
    }
    Note(
        when (darts.game) {
            DartsGame.X01 -> stringResource(Res.string.x01_note)
            DartsGame.CRICKET -> stringResource(Res.string.cricket_note)
            DartsGame.AROUND_THE_CLOCK -> stringResource(Res.string.around_the_clock_note)
            DartsGame.SHANGHAI -> stringResource(Res.string.shanghai_note)
        } + if (darts.playsLegs) (" " + stringResource(Res.string.legs_note)) else (" " + stringResource(Res.string.darts_reset_note)),
    )
}

private val DartsGames = listOf(
    DartsGame.X01 to "X01",
    DartsGame.CRICKET to "Cricket",
    DartsGame.AROUND_THE_CLOCK to "Around the Clock",
    DartsGame.SHANGHAI to "Shanghai",
)
private val X01Starts = listOf(301, 501, 701)
private val ShanghaiRounds = listOf(7, 20)

private fun formatBank(seconds: Int): String =
    if (seconds % 60 == 0) "${seconds / 60}m" else "${seconds / 60}m${seconds % 60}s"

/** Title and explanation on the left, a switch on the right. */
@Composable
fun SwitchRow(title: String, note: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = ChronoTheme.colors
    // The whole row toggles, so the title is a target too and a screen reader reads it as one switch.
    Row(
        Modifier.toggleable(value = checked && enabled, enabled = enabled, role = Role.Switch) { onChange(it) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = ChronoTheme.type.body, color = if (enabled) c.text else c.muted)
            if (note != null) Text(note, style = ChronoTheme.type.body.copy(fontSize = 13.sp), color = c.muted)
        }
        ChronoSwitch(
            state = if (checked && enabled) SwitchState.ON else SwitchState.OFF,
            onToggle = { if (enabled) onChange(!checked) },
            description = title,
            interactive = false,
        )
    }
}

/** Whole-number field that accepts a leading minus; applies as soon as the text parses. */
@Composable
private fun NumberField(label: String, value: Int, onValue: (Int) -> Unit) {
    var text by remember { mutableStateOf(value.toString()) }
    // Follow outside changes (another preset picked), but leave text being typed ("-", "") alone.
    if (text.toIntOrNull()?.let { it != value } == true) text = value.toString()
    ChronoTextField(
        value = text,
        onValueChange = { v ->
            val cleaned = v.filterIndexed { i, ch -> ch.isDigit() || (i == 0 && ch == '-') }.take(6)
            text = cleaned
            cleaned.toIntOrNull()?.let(onValue)
        },
        label = label,
        keyboardType = KeyboardType.Number,
        showCounter = false,
        modifier = Modifier.fillMaxWidth(),
    )
}
