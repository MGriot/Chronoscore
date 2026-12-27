package io.chronoscore.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.chronoscore.data.BackupCodec
import io.chronoscore.data.SessionRepository
import io.chronoscore.engine.GameAction
import io.chronoscore.engine.GameEngine
import io.chronoscore.engine.randomId
import io.chronoscore.model.BuiltInPresets
import io.chronoscore.model.GamePreset
import io.chronoscore.model.GameSession
import io.chronoscore.model.Limits
import io.chronoscore.model.Profile
import io.chronoscore.model.SessionSummary
import io.chronoscore.party.PartyHost
import io.chronoscore.party.PartyHosting
import io.chronoscore.party.partyHost
import io.chronoscore.random.CoinSide
import io.chronoscore.random.TableRng
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UtilityResult {
    data class Dice(val sides: Int, val values: List<Int>) : UtilityResult {
        val total get() = values.sum()
    }
    data class Coin(val side: CoinSide) : UtilityResult
    data class FirstPlayer(val playerName: String) : UtilityResult
    data class TurnOrder(val playerNames: List<String>) : UtilityResult
}

data class UtilityState(
    val last: UtilityResult? = null,
    /** Most recent first; in-memory only, separate from the score history. */
    val log: List<UtilityResult> = emptyList(),
    val highlightedPlayerId: String? = null,
)

enum class ThemeMode { SYSTEM, DARK, LIGHT }

/** Neutral: zinc seats with an accent bar. Colored: each seat filled with its accent. */
enum class SeatStyle { NEUTRAL, COLORED }

@OptIn(FlowPreview::class)
class GameViewModel(
    private val repository: SessionRepository?,
    private val ioDispatcher: CoroutineDispatcher,
    private val engine: GameEngine = GameEngine(),
    private val rng: TableRng = TableRng(),
    /** The ways this device can host a party table; Android adds Bluetooth. */
    private val partyHosts: (StateFlow<GameSession>, (GameAction) -> Unit) -> List<PartyHost> =
        { session, dispatch -> listOf(partyHost(session, dispatch)) },
) : ViewModel() {

    private val _session = MutableStateFlow(repository?.loadLatest() ?: engine.newSession())
    val session: StateFlow<GameSession> = _session.asStateFlow()

    private val partyHosting = lazy { PartyHosting(partyHosts(session, ::dispatch)) }

    /**
     * Hosting this table for guests' phones (Invite players). Made on first use; guest commands
     * come in through [dispatch] like taps on this screen.
     */
    val party: PartyHosting by partyHosting

    private val _utility = MutableStateFlow(UtilityState())
    val utility: StateFlow<UtilityState> = _utility.asStateFlow()

    private val _themeMode = MutableStateFlow(readSetting(KEY_THEME, ThemeMode.SYSTEM))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _seatStyle = MutableStateFlow(readSetting(KEY_SEAT_STYLE, SeatStyle.NEUTRAL))
    val seatStyle: StateFlow<SeatStyle> = _seatStyle.asStateFlow()

    /** Keep the screen on while a match is being played (not in menus or once it is decided). */
    private val _keepScreenOn = MutableStateFlow(repository?.setting(KEY_KEEP_SCREEN_ON)?.toBooleanStrictOrNull() ?: true)
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _haptics = MutableStateFlow(repository?.setting(KEY_HAPTICS)?.toBooleanStrictOrNull() ?: true)
    /** A short vibration on score taps, darts and turn changes (where the device has one). */
    val haptics: StateFlow<Boolean> = _haptics.asStateFlow()

    /** Saved matches, most recently played first. Refresh with [refreshLibrary]. */
    private val _library = MutableStateFlow<List<SessionSummary>>(emptyList())
    val library: StateFlow<List<SessionSummary>> = _library.asStateFlow()

    /** Built-in presets first, then saved ones by name. */
    private val _presets = MutableStateFlow(BuiltInPresets.all + (repository?.presets().orEmpty()))
    val presets: StateFlow<List<GamePreset>> = _presets.asStateFlow()

    private val _profiles = MutableStateFlow(repository?.profiles().orEmpty())
    val profiles: StateFlow<List<Profile>> = _profiles.asStateFlow()

    /** Every saved match in full, for the stats view. Refresh with [refreshStats]. */
    private val _allSessions = MutableStateFlow<List<GameSession>>(emptyList())
    val allSessions: StateFlow<List<GameSession>> = _allSessions.asStateFlow()

    /** The match on the table with its rematches, as saved. Refresh with [refreshSeries]. */
    private val _series = MutableStateFlow<List<GameSession>>(emptyList())
    val series: StateFlow<List<GameSession>> = _series.asStateFlow()

    private var highlightJob: Job? = null

    // Lives here, not in the UI, so an Android rotation doesn't show the start screen again.
    private var startPending = repository != null

    /** True once per launch: the UI then asks whether to continue the last match or start another. */
    fun consumeStartScreen(): Boolean = startPending.also { startPending = false }

    init {
        if (repository != null) {
            viewModelScope.launch {
                _session.drop(1).debounce(AUTOSAVE_DEBOUNCE_MS).collect { snapshot ->
                    withContext(ioDispatcher) { repository.save(snapshot) }
                }
            }
        }
        refreshLibrary()
    }

    fun dispatch(action: GameAction) {
        // The debounced autosave only sees the latest value, so persist the outgoing match first.
        if (action is GameAction.NewGame) flush()
        _session.update { engine.reduce(it, action) }
        if (action is GameAction.NewGame) refreshLibrary()
    }

    /** Switches to a saved match; it continues with its own players, counters and log. */
    fun openSession(sessionId: String) {
        if (sessionId == _session.value.id) return
        val repo = repository ?: return
        flush()
        repo.load(sessionId)?.let { _session.value = it }
        refreshLibrary()
    }

    fun deleteSession(sessionId: String) {
        if (sessionId == _session.value.id) return
        val repo = repository ?: return
        viewModelScope.launch {
            withContext(ioDispatcher) { repo.delete(sessionId) }
            refreshLibrary()
        }
    }

    /** Deletes every match of a game. If the table's match was one, continues the latest remaining match or starts fresh. */
    fun deleteGame(gameName: String) {
        val repo = repository ?: return
        flush() // the current match's game may have just been edited
        val removed = repo.deleteGame(gameName)
        if (_session.value.id in removed) _session.value = repo.loadLatest() ?: engine.newSession()
        refreshLibrary()
    }

    fun refreshLibrary() {
        val repo = repository ?: return
        viewModelScope.launch {
            _library.value = withContext(ioDispatcher) {
                // Read the live state here, not at call time: a stale snapshot would overwrite newer edits.
                repo.save(_session.value)
                repo.summaries()
            }
        }
    }

    fun refreshStats() {
        val repo = repository ?: return
        viewModelScope.launch {
            _allSessions.value = withContext(ioDispatcher) {
                repo.save(_session.value)
                repo.allSessions()
            }
        }
    }

    fun refreshSeries() {
        val repo = repository ?: return
        viewModelScope.launch {
            _series.value = withContext(ioDispatcher) { repo.series(_session.value.seriesKey) }
        }
    }

    /** Saves a preset (a new one when [GamePreset.id] is blank); built-ins can't be overwritten. */
    /** Saves [preset] (a new id unless it is already a saved one) and returns it as stored. */
    fun savePreset(preset: GamePreset): GamePreset {
        val toSave = if (preset.id.isBlank() || BuiltInPresets.isBuiltIn(preset)) preset.copy(id = randomId()) else preset
        val repo = repository ?: return toSave
        repo.savePreset(toSave)
        _presets.value = BuiltInPresets.all + repo.presets()
        return toSave
    }

    fun deletePreset(id: String) {
        val repo = repository ?: return
        repo.deletePreset(id)
        _presets.value = BuiltInPresets.all + repo.presets()
    }

    /** Saves a seat as a reusable player and links the seat to it. */
    fun saveProfileFromSeat(playerId: String) {
        val player = _session.value.player(playerId) ?: return
        val existing = _profiles.value.firstOrNull { it.name.equals(player.name, ignoreCase = true) }
        val profile = (existing ?: Profile(randomId(), player.name.take(Limits.MAX_NAME_LENGTH), player.colorHex))
            .copy(colorHex = player.colorHex)
        repository?.saveProfile(profile)
        _profiles.value = repository?.profiles() ?: (_profiles.value.filterNot { it.id == profile.id } + profile)
        dispatch(GameAction.SetProfile(playerId, profile))
    }

    fun deleteProfile(id: String) {
        val repo = repository ?: return
        repo.deleteProfile(id)
        _profiles.value = repo.profiles()
    }

    /** Full backup as JSON text, built off the main thread. */
    fun exportBackup(onReady: (String) -> Unit) {
        val repo = repository ?: return
        viewModelScope.launch {
            val text = withContext(ioDispatcher) {
                repo.save(_session.value)
                BackupCodec.encode(repo.exportBackup())
            }
            onReady(text)
        }
    }

    /** What a backup brought in: matches, presets and saved players. */
    data class BackupImport(val matches: Int, val presets: Int, val players: Int)

    /** Imports a backup; [onDone] gets what came in, or null when the file isn't a backup. */
    fun importBackup(text: String, onDone: (BackupImport?) -> Unit) {
        val repo = repository ?: return
        viewModelScope.launch {
            val result = withContext(ioDispatcher) {
                try {
                    val backup = BackupCodec.decode(text)
                    val count = repo.importBackup(backup, keepSessionId = _session.value.id)
                    BackupImport(count, backup.presets.size, backup.profiles.size)
                } catch (e: IllegalArgumentException) {
                    null
                }
            }
            _presets.value = BuiltInPresets.all + repo.presets()
            _profiles.value = repo.profiles()
            refreshLibrary()
            onDone(result)
        }
    }

    /** Stops the clock when the app goes to the background, so time isn't counted while away. */
    fun pauseClock() {
        if (_session.value.timing.isRunning) dispatch(GameAction.ToggleClock)
    }

    fun roll(sides: Int, count: Int = 1) = pushUtility(UtilityResult.Dice(sides, rng.rollMany(count, sides)))

    fun flipCoin() = pushUtility(UtilityResult.Coin(rng.flipCoin()))

    fun pickFirstPlayer() {
        val player = rng.pickFirstPlayer(_session.value.players)
        pushUtility(UtilityResult.FirstPlayer(player.name))
        highlightJob?.cancel()
        _utility.update { it.copy(highlightedPlayerId = player.id) }
        highlightJob = viewModelScope.launch {
            delay(HIGHLIGHT_MS)
            _utility.update { it.copy(highlightedPlayerId = null) }
        }
    }

    fun shuffleTurnOrder() =
        pushUtility(UtilityResult.TurnOrder(rng.shuffleTurnOrder(_session.value.players).map { it.name }))

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        repository?.putSetting(KEY_THEME, mode.name)
    }

    fun setSeatStyle(style: SeatStyle) {
        _seatStyle.value = style
        repository?.putSetting(KEY_SEAT_STYLE, style.name)
    }

    fun setKeepScreenOn(on: Boolean) {
        _keepScreenOn.value = on
        repository?.putSetting(KEY_KEEP_SCREEN_ON, on.toString())
    }

    fun setHaptics(on: Boolean) {
        _haptics.value = on
        repository?.putSetting(KEY_HAPTICS, on.toString())
    }

    /** Synchronously persists the current state; call on app pause / window close. */
    fun flush() {
        repository?.save(_session.value)
    }

    private fun pushUtility(result: UtilityResult) = _utility.update {
        it.copy(last = result, log = (listOf(result) + it.log).take(UTILITY_LOG_SIZE))
    }

    private inline fun <reified E : Enum<E>> readSetting(key: String, default: E): E =
        repository?.setting(key)?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: default

    override fun onCleared() {
        if (partyHosting.isInitialized()) party.stop()
        flush()
        repository?.close()
    }

    companion object {
        const val AUTOSAVE_DEBOUNCE_MS = 250L
        const val HIGHLIGHT_MS = 4_000L
        const val UTILITY_LOG_SIZE = 10
        private const val KEY_THEME = "theme"
        private const val KEY_SEAT_STYLE = "seat_style"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_HAPTICS = "haptics"
    }
}
