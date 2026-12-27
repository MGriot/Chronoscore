package io.chronoscore.ui

import io.chronoscore.ui.dialogs.InviteDialog
import io.chronoscore.party.PartyState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.data.matchCsv
import io.chronoscore.engine.BulkMode
import io.chronoscore.engine.GameAction
import io.chronoscore.engine.Outcome
import io.chronoscore.engine.Series
import io.chronoscore.engine.nowMillis
import io.chronoscore.engine.outcome
import io.chronoscore.engine.pointsIn
import io.chronoscore.engine.seriesOf
import io.chronoscore.engine.sheetState
import io.chronoscore.model.CounterTarget
import io.chronoscore.model.GamePreset
import io.chronoscore.model.GameSession
import io.chronoscore.model.Limits
import io.chronoscore.model.Player
import io.chronoscore.ui.board.BowlingBoard
import io.chronoscore.ui.board.CategorySheetBoard
import io.chronoscore.ui.board.ClockTiles
import io.chronoscore.ui.board.DartsBoard
import io.chronoscore.ui.board.PlayerGrid
import io.chronoscore.ui.board.RallyBoard
import io.chronoscore.ui.board.ResultBanner
import io.chronoscore.ui.board.RoundSheet
import io.chronoscore.ui.board.SeatCallbacks
import io.chronoscore.ui.board.SeatStatus
import io.chronoscore.ui.board.TurnBar
import io.chronoscore.ui.board.gridFor
import io.chronoscore.ui.board.rememberNow
import io.chronoscore.ui.board.showsTurnBar
import io.chronoscore.ui.dialogs.AppearanceDialog
import io.chronoscore.ui.dialogs.CategoryDialog
import io.chronoscore.ui.dialogs.CommanderDialog
import io.chronoscore.ui.dialogs.CountersAllSeatsDialog
import io.chronoscore.ui.dialogs.EditAllSeatsDialog
import io.chronoscore.ui.dialogs.EntryDialog
import io.chronoscore.ui.dialogs.HandDialog
import io.chronoscore.ui.dialogs.HistoryDialog
import io.chronoscore.ui.dialogs.IconTap
import io.chronoscore.ui.dialogs.KeypadDialog
import io.chronoscore.ui.dialogs.LibraryDialog
import io.chronoscore.ui.dialogs.MenuDialog
import io.chronoscore.ui.dialogs.NewGameDialog
import io.chronoscore.ui.dialogs.rematch
import io.chronoscore.ui.dialogs.OptionsDialog
import io.chronoscore.ui.dialogs.PlayerEditorDialog
import io.chronoscore.ui.dialogs.RecapDialog
import io.chronoscore.ui.dialogs.ShareDialog
import io.chronoscore.ui.dialogs.StartDialog
import io.chronoscore.ui.dialogs.StatsDialog
import io.chronoscore.ui.dialogs.UtilitiesDialog
import io.chronoscore.ui.dialogs.knownGames
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoShapes
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.ui.theme.ChronoscoreTheme
import io.chronoscore.viewmodel.GameViewModel
import io.chronoscore.resources.*
import org.jetbrains.compose.resources.stringResource

private sealed interface OpenDialog {
    data object None : OpenDialog
    data object Start : OpenDialog
    /** [preset] prefills the setup (long-press on a Home tile). */
    data class NewGame(val preset: GamePreset? = null) : OpenDialog
    data object Appearance : OpenDialog
    data object Utilities : OpenDialog
    /** [changes] opens it on the log itself; otherwise a decided match opens on its recap. */
    data class History(val changes: Boolean = false) : OpenDialog
    /** The end of a match: result, every round and the overall score. */
    data object Recap : OpenDialog
    data object Menu : OpenDialog
    data object EditAllSeats : OpenDialog
    data object CountersAllSeats : OpenDialog
    data object Library : OpenDialog
    data object Options : OpenDialog
    data object Stats : OpenDialog
    data class Keypad(val playerId: String, val target: CounterTarget, val rotated: Boolean) : OpenDialog
    data class Editor(val playerId: String, val rotated: Boolean) : OpenDialog
    data class Commander(val playerId: String, val rotated: Boolean) : OpenDialog
    /** [manual] types one seat's points even when the match has a hand calculator. */
    data class RoundPoints(val playerId: String, val round: Int, val manual: Boolean = false) : OpenDialog
    /** Score one box of a score sheet; [typing] goes straight to the keypad. */
    data class Category(val playerId: String, val categoryId: String, val typing: Boolean = false) : OpenDialog
    /** Correct or delete one match log entry; closing it returns to the log. */
    data class EntryEdit(val entryId: String) : OpenDialog
    data object Share : OpenDialog
    data object Invite : OpenDialog
}

/** Dialogs used while playing; with any other open (setup, library, stats, menus) the match is on hold. */
private fun OpenDialog.duringPlay(): Boolean = when (this) {
    OpenDialog.None, is OpenDialog.History, OpenDialog.Utilities, OpenDialog.EditAllSeats, OpenDialog.CountersAllSeats,
    is OpenDialog.Keypad, is OpenDialog.Editor, is OpenDialog.Commander, is OpenDialog.RoundPoints, is OpenDialog.EntryEdit,
    is OpenDialog.Category -> true
    else -> false
}

/**
 * [keepScreenOn] is called with true while a match is being played (and the setting is on),
 * and with false otherwise; the platform keeps the display awake meanwhile.
 */
@Composable
fun App(viewModel: GameViewModel, files: FileBridge = NoFileBridge, keepScreenOn: (Boolean) -> Unit = {}) {
    val storedSession by viewModel.session.collectAsState()
    // The UI shows default seat names ("Player 3") in the app's language; dispatch turns them back.
    val seatNames = rememberSeatNames()
    val session = remember(storedSession, seatNames) { storedSession.withShownNames(seatNames) }
    val utility by viewModel.utility.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val seatStyle by viewModel.seatStyle.collectAsState()
    val library by viewModel.library.collectAsState()
    val presets by viewModel.presets.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val allSessions by viewModel.allSessions.collectAsState()
    val keepScreenOnSetting by viewModel.keepScreenOn.collectAsState()
    val haptics by viewModel.haptics.collectAsState()
    var dialog by remember {
        mutableStateOf(if (viewModel.consumeStartScreen()) OpenDialog.Start else OpenDialog.None)
    }
    // Worded in composition, so it follows the app's language.
    var libraryNotice by remember { mutableStateOf<(@Composable () -> String)?>(null) }
    // Score taps, darts and turn changes tick, so a count can be followed without looking.
    val feedback = LocalHapticFeedback.current
    val dispatch: (GameAction) -> Unit = remember(haptics, feedback, seatNames) {
        { action ->
            if (haptics && action.ticks()) feedback.performHapticFeedback(HapticFeedbackType.VirtualKey)
            viewModel.dispatch(action.withStoredNames(seatNames))
        }
    }
    val now = rememberNow(session.timing.isRunning)
    val outcome = remember(session) { session.outcome() }

    // Timer mode: knock the active seat out as its bank hits zero (the engine re-checks the clock).
    val timedOut = session.options.timeControl?.outOnTimeout == true && session.timing.isRunning &&
        session.activePlayerId?.let(session::player)?.let { session.liveClockMillis(it, now) }?.let { it <= 0 } == true
    LaunchedEffect(timedOut) { if (timedOut) dispatch(GameAction.TimeOut) }

    // The display stays on while the match is played; menus, setup and a decided match let it sleep.
    val awake = keepScreenOnSetting && dialog.duringPlay() && !outcome.finished
    DisposableEffect(awake) {
        keepScreenOn(awake)
        onDispose { keepScreenOn(false) }
    }

    // The library list is refreshed whenever a dialog that shows saved games opens.
    LaunchedEffect(dialog) {
        if (dialog == OpenDialog.Start || dialog == OpenDialog.Menu || dialog is OpenDialog.NewGame || dialog == OpenDialog.Library) {
            viewModel.refreshLibrary()
        }
        if (dialog == OpenDialog.Stats) viewModel.refreshStats()
        if (dialog is OpenDialog.History || dialog == OpenDialog.Recap) viewModel.refreshSeries()
        if (dialog != OpenDialog.Library) libraryNotice = null
    }

    // While hosting, the hub shows how many guests are in; null when not hosting.
    val partyHost by viewModel.party.current.collectAsState()
    val partyState by partyHost.state.collectAsState()
    val partyRoom by partyHost.room.collectAsState()
    val guestCount = partyRoom?.let { room -> room.guests.collectAsState().value.size }
    val hostingGuests = guestCount?.takeIf { partyState is PartyState.On }

    ChronoscoreTheme(themeMode) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(ChronoTheme.colors.background).safeDrawingPadding(),
        ) {
            val strip = @Composable {
                CenterStrip(
                    session = session,
                    outcome = outcome,
                    now = now,
                    dispatch = dispatch,
                    onDice = { dialog = OpenDialog.Utilities },
                    onEditAll = { dialog = OpenDialog.EditAllSeats },
                    onNewGame = { dialog = OpenDialog.NewGame() },
                    onEnd = { dialog = OpenDialog.Recap },
                    onLog = { dialog = OpenDialog.History() },
                    onMenu = { dialog = OpenDialog.Menu },
                    onShare = { dialog = OpenDialog.Share },
                    hostingGuests = hostingGuests,
                    onInvite = { dialog = OpenDialog.Invite },
                )
            }

            if (session.options.darts != null) {
                Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    strip()
                    DartsBoard(
                        session = session,
                        outcome = outcome,
                        onThrow = { segment, multiplier -> dispatch(GameAction.ThrowDart(segment, multiplier)) },
                        onUndo = { dispatch(GameAction.Undo) },
                        onEditSeat = { id -> dialog = OpenDialog.Editor(id, rotated = false) },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            } else if (session.options.rally != null) {
                val rally = session.options.rally!!
                Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    strip()
                    RallyBoard(
                        session = session,
                        outcome = outcome,
                        onPoint = { id -> dispatch(GameAction.Play(id)) },
                        onFirstServer = { side -> dispatch(GameAction.SetOptions(session.options.copy(rally = rally.copy(firstServer = side)))) },
                        onEditSeat = { id -> dialog = OpenDialog.Editor(id, rotated = false) },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            } else if (session.options.bowling != null) {
                Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    strip()
                    BowlingBoard(
                        session = session,
                        outcome = outcome,
                        onRoll = { pins -> dispatch(GameAction.Play(null, pins)) },
                        onUndo = { dispatch(GameAction.Undo) },
                        onEditSeat = { id -> dialog = OpenDialog.Editor(id, rotated = false) },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            } else if (session.options.scoreSheet != null) {
                Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    strip()
                    CategorySheetBoard(
                        session = session,
                        outcome = outcome,
                        onCell = { id, category -> dialog = OpenDialog.Category(id, category) },
                        onEditSeat = { id -> dialog = OpenDialog.Editor(id, rotated = false) },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            } else if (session.options.sheetMode) {
                Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    strip()
                    RoundSheet(
                        session = session,
                        outcome = outcome,
                        onCell = { id, round -> dialog = OpenDialog.RoundPoints(id, round) },
                        onNextRound = { dispatch(GameAction.NextRound) },
                        onEditSeat = { id -> dialog = OpenDialog.Editor(id, rotated = false) },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            } else {
                val grid = gridFor(session.players.size, isLandscape = maxWidth > maxHeight)
                PlayerGrid(
                    players = session.players,
                    grid = grid,
                    style = seatStyle,
                    highlightedPlayerId = utility.highlightedPlayerId,
                    lastEntry = session.historyLog.lastOrNull(),
                    callbacksFor = { player ->
                        // Dialogs face whoever sits on the far side when the card points away.
                        val rotated = grid.angleOf(player.seatIndex, player) in 91..269
                        SeatCallbacks(
                            onAdjust = { target, delta -> dispatch(GameAction.Adjust(player.id, target, delta)) },
                            onOpenKeypad = { target -> dialog = OpenDialog.Keypad(player.id, target, rotated) },
                            onRotate = { dispatch(GameAction.RotateSeat(player.id, Limits.ROTATION_STEP)) },
                            onEdit = { dialog = OpenDialog.Editor(player.id, rotated) },
                            onOpenCommander = { dialog = OpenDialog.Commander(player.id, rotated) },
                        )
                    },
                    statusFor = { player -> seatStatus(session, outcome, player, now) },
                    centerStrip = strip,
                    modifier = Modifier.fillMaxSize(),
                    clock = session.options.timeControl?.let { control ->
                        val paused = !session.timing.isRunning
                        ClockTiles(control, paused) {
                            dispatch(if (paused) GameAction.ToggleClock else GameAction.NextTurn)
                        }
                    },
                )
            }
        }

        val dismiss = { dialog = OpenDialog.None }
        when (val d = dialog) {
            OpenDialog.None -> Unit
            OpenDialog.Start -> StartDialog(
                session = session,
                summary = library.firstOrNull { it.id == session.id },
                onContinue = dismiss,
                onViewResult = { dialog = OpenDialog.Recap },
                onNewGame = { dialog = OpenDialog.NewGame() },
                onSavedMatches = { dialog = OpenDialog.Library },
                quickStarts = quickStartPresets(session, knownGames(library), presets),
                onQuickStart = {
                    dispatch(it)
                    dismiss()
                },
                onCustomize = { dialog = OpenDialog.NewGame(it) },
            )
            is OpenDialog.NewGame -> NewGameDialog(
                // The stored names: setup works out each seat's default name the way the engine does.
                session = storedSession,
                knownGames = knownGames(library),
                presets = presets,
                onStart = { setup ->
                    dispatch(setup.action)
                    // Names and colors typed in setup go onto the seats the engine just made.
                    val seats = viewModel.session.value.players
                    setup.names.forEach { (i, name) ->
                        val seat = seats.getOrNull(i) ?: return@forEach
                        if (name.trim() != seat.name) {
                            dispatch(GameAction.RenamePlayer(seat.id, name))
                            // A renamed seat is someone else, so its saved player no longer applies.
                            if (seat.profileId != null) dispatch(GameAction.SetProfile(seat.id, null))
                        }
                    }
                    setup.colors.forEach { (i, hex) -> seats.getOrNull(i)?.let { dispatch(GameAction.SetColor(it.id, hex)) } }
                },
                onDismiss = dismiss,
                onSavePreset = viewModel::savePreset,
                onDeletePreset = viewModel::deletePreset,
                initialPreset = d.preset,
            )
            OpenDialog.Appearance -> AppearanceDialog(
                themeMode = themeMode,
                seatStyle = seatStyle,
                onThemeMode = viewModel::setThemeMode,
                onSeatStyle = viewModel::setSeatStyle,
                onDismiss = dismiss,
                keepScreenOn = keepScreenOnSetting,
                onKeepScreenOn = viewModel::setKeepScreenOn,
                haptics = haptics,
                onHaptics = viewModel::setHaptics,
            )
            OpenDialog.Utilities -> UtilitiesDialog(
                state = utility,
                onRoll = viewModel::roll,
                onFlipCoin = viewModel::flipCoin,
                onPickFirst = viewModel::pickFirstPlayer,
                onShuffleOrder = viewModel::shuffleTurnOrder,
                onDismiss = dismiss,
                showDayNight = session.options.mtgExtras,
                dayNight = session.dayNight,
                onDayNight = { dispatch(GameAction.SetDayNight(it)) },
            )
            is OpenDialog.History -> HistoryDialog(
                session = session,
                onUndo = { dispatch(GameAction.Undo) },
                onNextRound = { dispatch(GameAction.NextRound) },
                onDismiss = dismiss,
                onRedo = { dispatch(GameAction.Redo) },
                onEditEntry = { dialog = OpenDialog.EntryEdit(it) },
                series = rememberSeries(viewModel, session, seatNames),
                initialRecap = outcome.finished && !d.changes,
            )
            OpenDialog.Recap -> RecapDialog(
                session = session,
                series = rememberSeries(viewModel, session, seatNames),
                onHome = { dialog = OpenDialog.Start },
                onNewGame = { dialog = OpenDialog.NewGame() },
                onShare = { dialog = OpenDialog.Share },
                onDismiss = dismiss,
            )
            is OpenDialog.EntryEdit -> {
                val entry = session.historyLog.firstOrNull { it.id == d.entryId }
                if (entry == null) {
                    LaunchedEffect(Unit) { dialog = OpenDialog.History(changes = true) }
                } else {
                    EntryDialog(
                        session = session,
                        entry = entry,
                        onApply = { delta -> dispatch(GameAction.EditEntry(entry.id, delta)) },
                        onDismiss = { dialog = OpenDialog.History(changes = true) },
                    )
                }
            }
            OpenDialog.Menu -> MenuDialog(
                session = session,
                knownGames = knownGames(library),
                dispatch = dispatch,
                onCountersAllSeats = { dialog = OpenDialog.CountersAllSeats },
                onOpenLibrary = { dialog = OpenDialog.Library },
                onDismiss = dismiss,
                onNewGame = { dialog = OpenDialog.NewGame() },
                onMatchOptions = { dialog = OpenDialog.Options },
                onStats = { dialog = OpenDialog.Stats },
                onAppearance = { dialog = OpenDialog.Appearance },
                onShare = { dialog = OpenDialog.Share },
                onInvite = { dialog = OpenDialog.Invite },
            )
            OpenDialog.Options -> OptionsDialog(
                options = session.options,
                onChange = { dispatch(GameAction.SetOptions(it)) },
                onDismiss = dismiss,
            )
            OpenDialog.Stats -> StatsDialog(
                sessions = allSessions,
                profiles = profiles,
                onDeleteProfile = viewModel::deleteProfile,
                onDismiss = dismiss,
            )
            OpenDialog.EditAllSeats -> EditAllSeatsDialog(session, dispatch, dismiss)
            OpenDialog.CountersAllSeats -> CountersAllSeatsDialog(session, dispatch, dismiss)
            OpenDialog.Library -> LibraryDialog(
                current = session,
                summaries = library,
                onSetGame = { dispatch(GameAction.SetGameName(it)) },
                onOpen = viewModel::openSession,
                onDelete = viewModel::deleteSession,
                onDeleteGame = viewModel::deleteGame,
                onDismiss = dismiss,
                filesAvailable = files.available,
                onExportBackup = {
                    viewModel.exportBackup { text ->
                        files.saveText("chronoscore-backup-${isoDate(nowMillis())}.json", "application/json", text) { ok ->
                            libraryNotice = { stringResource(if (ok) Res.string.backup_saved else Res.string.backup_not_saved) }
                        }
                    }
                },
                onImportBackup = {
                    files.openText(listOf("application/json", "text/plain", "application/octet-stream")) { text ->
                        if (text == null) libraryNotice = { stringResource(Res.string.nothing_imported) }
                        else viewModel.importBackup(text) { r ->
                            libraryNotice = {
                                if (r == null) stringResource(Res.string.not_a_backup)
                                else stringResource(Res.string.backup_imported, r.matches, r.presets, r.players)
                            }
                        }
                    }
                },
                onExportCsv = {
                    val name = (session.gameName ?: "match").filter { it.isLetterOrDigit() || it == ' ' || it == '-' }.trim()
                        .replace(' ', '-').lowercase().ifEmpty { "match" }
                    files.saveText("$name-${isoDate(session.timestamp)}.csv", "text/csv", matchCsv(session, ::formatDateTime)) { ok ->
                        libraryNotice = { stringResource(if (ok) Res.string.csv_saved else Res.string.csv_not_saved) }
                    }
                },
                notice = libraryNotice?.invoke(),
                onStats = { dialog = OpenDialog.Stats },
            )
            is OpenDialog.Keypad -> {
                val player = session.player(d.playerId)
                val current = player?.valueOf(d.target)
                if (player == null || current == null) {
                    LaunchedEffect(Unit) { dialog = OpenDialog.None }
                } else {
                    val counterName = (d.target as? CounterTarget.Sub)
                        ?.let { t -> player.subCounters.firstOrNull { it.id == t.subCounterId }?.name }
                    KeypadDialog(
                        playerName = player.name,
                        playerColor = player.colorHex,
                        targetLabel = counterName ?: stringResource(Res.string.score),
                        current = current,
                        rotated = d.rotated,
                        seatCount = session.players.size,
                        onDismiss = dismiss,
                        onApply = { allSeats, mode, value ->
                            when {
                                allSeats -> dispatch(
                                    GameAction.BulkEdit(session.players.map { it.id }, counterName, mode, value),
                                )
                                mode == BulkMode.SET -> dispatch(GameAction.SetValue(player.id, d.target, value))
                                else -> dispatch(GameAction.Adjust(player.id, d.target, value))
                            }
                        },
                    )
                }
            }
            is OpenDialog.RoundPoints -> {
                val player = session.player(d.playerId)
                val calc = session.options.handCalculator
                if (player == null) {
                    LaunchedEffect(Unit) { dialog = OpenDialog.None }
                } else if (calc != null && !d.manual) {
                    HandDialog(
                        players = session.players,
                        round = d.round,
                        calc = calc,
                        onApply = { points ->
                            dispatch(GameAction.SetRoundPointsBatch(d.round, points))
                            // Scoring the current hand moves the sheet on to the next one.
                            val after = viewModel.session.value
                            if (d.round == after.round && !after.outcome().finished) dispatch(GameAction.NextRound)
                            dismiss()
                        },
                        onManual = { dialog = d.copy(manual = true) },
                        onDismiss = dismiss,
                    )
                } else {
                    val current = session.pointsIn(d.round, d.playerId)
                    KeypadDialog(
                        playerName = player.name,
                        playerColor = player.colorHex,
                        targetLabel = stringResource(Res.string.round_n, d.round),
                        current = current,
                        rotated = false,
                        seatCount = 1,
                        onDismiss = dismiss,
                        onApply = { _, mode, value ->
                            val points = if (mode == BulkMode.SET) value else current + value
                            dispatch(GameAction.SetRoundPoints(player.id, d.round, points))
                        },
                    )
                }
            }
            is OpenDialog.Category -> {
                val player = session.player(d.playerId)
                val category = session.options.scoreSheet?.categories?.firstOrNull { it.id == d.categoryId }
                if (player == null || category == null) {
                    LaunchedEffect(Unit) { dialog = OpenDialog.None }
                } else {
                    val current = session.sheetState()?.lines?.get(player.id)?.values?.get(category.id)
                    val score = { value: Int -> dispatch(GameAction.Play(player.id, value, key = category.id)) }
                    // Fixed values and clearing need the choice dialog; otherwise type straight away.
                    if (!d.typing && (category.choices.isNotEmpty() || current != null)) {
                        CategoryDialog(
                            playerName = player.name,
                            category = category,
                            current = current,
                            onPick = { score(it); dismiss() },
                            onType = { dialog = d.copy(typing = true) },
                            onClear = { dispatch(GameAction.Play(player.id, 0, key = category.id, cleared = true)); dismiss() },
                            onDismiss = dismiss,
                        )
                    } else {
                        KeypadDialog(
                            playerName = player.name,
                            playerColor = player.colorHex,
                            targetLabel = category.name,
                            current = current ?: 0,
                            rotated = false,
                            seatCount = 1,
                            onDismiss = dismiss,
                            onApply = { _, mode, value -> score(if (mode == BulkMode.SET) value else (current ?: 0) + value) },
                        )
                    }
                }
            }
            is OpenDialog.Editor -> {
                val player = session.player(d.playerId)
                if (player == null) {
                    LaunchedEffect(Unit) { dialog = OpenDialog.None }
                } else {
                    PlayerEditorDialog(
                        player = player,
                        canRemove = session.players.size > 1,
                        rotated = d.rotated,
                        dispatch = dispatch,
                        onSetScore = { dialog = OpenDialog.Keypad(player.id, CounterTarget.Primary, d.rotated) },
                        onDismiss = dismiss,
                        options = session.options,
                        isActive = session.activePlayerId == player.id,
                        isMonarch = session.monarchId == player.id,
                        isInitiative = session.initiativeId == player.id,
                        profiles = profiles,
                        onSaveProfile = { viewModel.saveProfileFromSeat(player.id) },
                        seatIds = session.players.map { it.id },
                        isDealer = session.dealerId == player.id,
                    )
                }
            }
            is OpenDialog.Commander -> CommanderDialog(session, d.playerId, d.rotated, dispatch, dismiss)
            OpenDialog.Share -> ShareDialog(session, outcome, now, files, dismiss)
            OpenDialog.Invite -> InviteDialog(viewModel.party, storedSession, dismiss)
        }
    }
}

/** The match on the table with its saved rematches, named as the UI shows them. */
@Composable
private fun rememberSeries(viewModel: GameViewModel, session: GameSession, names: SeatNames): Series {
    val saved by viewModel.series.collectAsState()
    return remember(saved, session, names) { seriesOf(session, saved.map { it.withShownNames(names) }) }
}

/**
 * Home's quick-start tiles: presets for the games played most recently (other than the one on
 * the table, which has its own tile), topped up with the first presets.
 */
private fun quickStartPresets(session: GameSession, recentGames: List<String>, presets: List<GamePreset>): List<GamePreset> {
    val current = session.gameName?.lowercase()
    val recent = recentGames.filter { it.lowercase() != current }.mapNotNull { game ->
        presets.firstOrNull { it.gameName.equals(game, ignoreCase = true) || it.name.equals(game, ignoreCase = true) }
    }
    val fill = presets.filter { it.gameName?.lowercase() != current }
    return (recent + fill).distinctBy { it.id }.take(3)
}

/** Actions a tap or a dart makes; these vibrate when "Vibrate on taps" is on. */
private fun GameAction.ticks(): Boolean = when (this) {
    is GameAction.Adjust, is GameAction.ThrowDart, is GameAction.Play, GameAction.EndVisit, GameAction.NextTurn, GameAction.PreviousTurn,
    GameAction.Undo, GameAction.Redo, GameAction.NextRound -> true
    else -> false
}

/** What a seat shows for the optional features that are on. */
private fun seatStatus(session: GameSession, outcome: Outcome, player: Player, now: Long): SeatStatus {
    val o = session.options
    val active = o.turnTracking && player.id == session.activePlayerId
    val clock = session.turnClock(player, now)
    // Seat timers show the seat's total time on turns; timer mode and the turn limit show the turn clock.
    val timeLabel = when {
        o.timeControl == null && o.seatTimers ->
            formatDuration(player.timeMillis + if (active) session.timing.liveTurnMillis(now) else 0)
        o.timeControl != null || o.turnLimitSeconds != null -> clock?.let { formatDuration(it.millis) }
        else -> null
    }
    return SeatStatus(
        active = active,
        out = player.id in outcome.eliminated,
        winner = player.id in outcome.winners,
        monarch = o.mtgExtras && session.monarchId == player.id,
        initiative = o.mtgExtras && session.initiativeId == player.id,
        timeLabel = timeLabel,
        overtime = clock?.overtime == true,
        clockMillis = session.liveClockMillis(player, now),
        commanderDamage = if (o.mtgExtras) player.commanderDamage.values.maxOrNull() ?: 0 else null,
        dealer = player.id == session.dealerId,
    )
}

/** Center line: result banner, turn bar and hub, each only when there is something to show. */
@Composable
private fun CenterStrip(
    session: GameSession,
    outcome: Outcome,
    now: Long,
    dispatch: (GameAction) -> Unit,
    onDice: () -> Unit,
    onEditAll: () -> Unit,
    onNewGame: () -> Unit,
    onEnd: () -> Unit,
    onLog: () -> Unit,
    onMenu: () -> Unit,
    onShare: () -> Unit,
    hostingGuests: Int? = null,
    onInvite: () -> Unit = {},
) {
    Column {
        ResultBanner(session, outcome, onRematch = { dispatch(session.rematch(sameSeries = true)) }, onEnd = onEnd, onNewGame = onNewGame, onShare = onShare)
        if (session.showsTurnBar() && !outcome.finished) {
            TurnBar(
                session = session,
                now = now,
                onPrevious = { dispatch(GameAction.PreviousTurn) },
                // In darts, Next ends the visit, so darts not thrown count as misses.
                onNext = { dispatch(if (session.options.darts != null) GameAction.EndVisit else GameAction.NextTurn) },
                onToggleClock = { dispatch(GameAction.ToggleClock) },
            )
        }
        CenterHub(
            gameName = session.gameName?.let { builtInName(it) },
            canUndo = session.canUndo,
            canRedo = session.canRedo,
            // Darts, points and rolls decide the scores, so they can't be edited by hand.
            canEditAll = !session.scoredByPlays,
            onUndo = { dispatch(GameAction.Undo) },
            onRedo = { dispatch(GameAction.Redo) },
            onDice = onDice,
            onEditAll = onEditAll,
            onLog = onLog,
            onMenu = onMenu,
            hostingGuests = hostingGuests,
            onInvite = onInvite,
        )
    }
}

/** Floating hub pill on the table's center line (UI kit · Controls · Center hub). */
@Composable
private fun CenterHub(
    gameName: String?,
    canUndo: Boolean,
    canRedo: Boolean,
    canEditAll: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onDice: () -> Unit,
    onEditAll: () -> Unit,
    onLog: () -> Unit,
    onMenu: () -> Unit,
    /** Guests in while this table is hosted; null when it isn't. */
    hostingGuests: Int? = null,
    onInvite: () -> Unit = {},
) {
    val c = ChronoTheme.colors
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
        val showName = gameName != null && maxWidth >= 400.dp
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // The game this match is filed under, as a title above the toolbar, so a rename shows on the table.
            if (showName) {
                Text(
                    gameName!!.uppercase(),
                    style = ChronoTheme.type.label.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                    color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 240.dp).padding(bottom = 2.dp).clickable(onClickLabel = stringResource(Res.string.open_menu), onClick = onMenu),
                )
            }
            Row(
                Modifier
                    .clip(ChronoShapes.hub)
                    .background(c.surface)
                    .border(1.dp, c.outline, ChronoShapes.hub)
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTap(ChronoIcons.Undo, stringResource(Res.string.undo), enabled = canUndo, onClick = onUndo)
                // Only after an Undo, so the hub stays narrow the rest of the time.
                if (canRedo) IconTap(ChronoIcons.Redo, stringResource(Res.string.redo), onClick = onRedo)
                IconTap(ChronoIcons.Dice, stringResource(Res.string.dice_utilities), onClick = onDice)
                if (canEditAll) IconTap(ChronoIcons.Grid, stringResource(Res.string.edit_all_seats), onClick = onEditAll)
                IconTap(ChronoIcons.Log, stringResource(Res.string.match_log), onClick = onLog)
                IconTap(ChronoIcons.Menu, stringResource(Res.string.menu), onClick = onMenu)
                // Hosting: back to the QR code and the guest list.
                if (hostingGuests != null) IconTap(ChronoIcons.Invite, stringResource(Res.string.guests_live, hostingGuests), onClick = onInvite)
            }
        }
    }
}
