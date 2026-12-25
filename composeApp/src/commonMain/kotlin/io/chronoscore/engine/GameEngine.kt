package io.chronoscore.engine

import io.chronoscore.model.Accents
import io.chronoscore.model.CounterTarget
import io.chronoscore.model.Dart
import io.chronoscore.model.DartsGame
import io.chronoscore.model.DartsRules
import io.chronoscore.model.GameSession
import io.chronoscore.model.Limits
import io.chronoscore.model.Mark
import io.chronoscore.model.MatchOptions
import io.chronoscore.model.Play
import io.chronoscore.model.ScoreSheet
import io.chronoscore.model.Player
import io.chronoscore.model.ScoreHistoryEntry
import io.chronoscore.model.SubCounter
import io.chronoscore.model.TeamMember
import io.chronoscore.model.TimeBonus
import io.chronoscore.model.Timing
import io.chronoscore.model.WinRule
import io.chronoscore.model.storedId
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalTime::class)
fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

@OptIn(ExperimentalUuidApi::class)
fun randomId(): String = Uuid.random().toHexString().take(16)

/**
 * Pure state reducer for a match. All mutations go through [reduce]; the engine never
 * mutates its input. Clock and id generation are injectable so tests are deterministic.
 */
class GameEngine(
    private val clock: () -> Long = ::nowMillis,
    private val newId: () -> String = ::randomId,
    /** Consecutive adjustments to the same counter within this window merge into one log entry. */
    private val coalesceWindowMs: Long = 1_500,
) {

    fun newSession(
        playerCount: Int = 4,
        startingScore: Int = 20,
        gameName: String? = null,
        options: MatchOptions = MatchOptions(),
        counters: List<String> = emptyList(),
    ): GameSession {
        val opts = options.sanitized()
        // A set sport is played between two sides.
        val count = if (opts.rally != null) 2 else playerCount.coerceIn(Limits.MIN_PLAYERS, Limits.MAX_PLAYERS)
        val game = gameName.cleanGameName()
        val score = opts.darts?.startScore ?: if (opts.ruleset != null) 0 else startingScore.clampValue()
        val now = clock()
        val layout = counters.cleanCounterNames()
        val players = List(count) { seat ->
            newPlayer(seat, score, opts).copy(subCounters = layout.map { SubCounter(newId(), it) })
        }
        val session = GameSession(
            id = newId(),
            players = players,
            startingScore = score,
            timestamp = now,
            gameName = game,
            options = opts,
            activePlayerId = if (opts.turnTracking) players.first().id else null,
            timing = freshTiming(opts, now),
        )
        return if (opts.ruleset != null) withPlayScores(session, batch = null) else session
    }

    fun reduce(session: GameSession, action: GameAction): GameSession = when (action) {
        GameAction.Undo -> when {
            session.options.darts != null && session.darts.isNotEmpty() -> undoDart(session)
            session.options.ruleset != null && session.plays.isNotEmpty() -> undoPlay(session)
            else -> undo(session)
        }
        GameAction.Redo -> when {
            session.options.darts != null && session.redoDarts.isNotEmpty() -> redoDart(session)
            session.options.ruleset != null && session.redoPlays.isNotEmpty() -> redoPlay(session)
            else -> redo(session)
        }
        else -> change(session, action).let { next ->
            // Redo only follows Undo: a new change to the log, the darts or the plays makes what was undone stale.
            val stale = next.canRedo &&
                (next.historyLog != session.historyLog || next.darts != session.darts || next.plays != session.plays)
            if (stale) next.copy(redo = emptyList(), redoDarts = emptyList(), redoPlays = emptyList()) else next
        }
    }

    private fun change(session: GameSession, action: GameAction): GameSession = when (action) {
        GameAction.Undo, GameAction.Redo -> reduce(session, action)

        is GameAction.Adjust -> when (val t = action.target) {
            is CounterTarget.Commander -> commanderDamage(session, action.playerId, t, action.delta)
            else -> adjust(session, action.playerId, t, action.delta, coalesce = true)
        }
        is GameAction.SetValue -> {
            val current = session.player(action.playerId)?.valueOf(action.target)
            when {
                current == null -> session
                action.target is CounterTarget.Commander ->
                    commanderDamage(session, action.playerId, action.target, action.value - current)
                else -> adjust(session, action.playerId, action.target, action.value.clampValue() - current, coalesce = false)
            }
        }

        is GameAction.AddSubCounter -> session.updatePlayer(action.playerId) { p ->
            if (p.subCounters.size >= Limits.MAX_SUB_COUNTERS) p
            else p.copy(subCounters = p.subCounters + SubCounter(newId(), action.name.cleanName("Counter")))
        }

        is GameAction.RemoveSubCounter -> session.updatePlayer(action.playerId) { p ->
            p.copy(subCounters = p.subCounters.filterNot { it.id == action.subCounterId })
        }.let { s ->
            s.copy(historyLog = s.historyLog.filterNot {
                it.playerId == action.playerId && it.subCounterId == action.subCounterId
            })
        }

        is GameAction.RenameSubCounter -> session.updatePlayer(action.playerId) { p ->
            p.copy(subCounters = p.subCounters.map {
                if (it.id == action.subCounterId) it.copy(name = action.name.cleanName(it.name)) else it
            })
        }

        is GameAction.RotateSeat -> session.updatePlayer(action.playerId) { it.copy(rotation = normalizedRotation(it.rotation + action.degrees)) }
        is GameAction.RenamePlayer -> session.updatePlayer(action.playerId) { it.copy(name = action.name.cleanName(it.name)) }
        is GameAction.SetColor -> session.updatePlayer(action.playerId) { it.copy(colorHex = action.colorHex) }

        GameAction.AddPlayer -> {
            if (session.players.size >= Limits.MAX_PLAYERS || (session.options.rally != null && session.players.size >= 2)) session
            else {
                val seat = session.players.size
                val used = session.players.map { it.colorHex }.toSet()
                val color = Accents.all.firstOrNull { it !in used } ?: Accents.all[seat % Accents.all.size]
                session.copy(players = session.players + newPlayer(seat, session.startingScore, session.options).copy(colorHex = color))
            }
        }

        is GameAction.RemovePlayer -> removePlayer(session, action.playerId)

        is GameAction.BulkEdit -> bulkEdit(session, action)

        is GameAction.SetCounterOnAllSeats -> {
            val name = action.name.cleanName("Counter")
            if (action.enabled) session.copy(players = session.players.map { p ->
                if (p.hasCounter(name) || p.subCounters.size >= Limits.MAX_SUB_COUNTERS) p
                else p.copy(subCounters = p.subCounters + SubCounter(newId(), name))
            })
            else {
                val removed = session.players.flatMap { p ->
                    p.subCounters.filter { it.name.equals(name, ignoreCase = true) }.map { p.id to it.id }
                }.toSet()
                session.copy(
                    players = session.players.map { p ->
                        p.copy(subCounters = p.subCounters.filterNot { it.name.equals(name, ignoreCase = true) })
                    },
                    historyLog = session.historyLog.filterNot { (it.playerId to it.subCounterId) in removed },
                )
            }
        }

        is GameAction.SetGameName -> {
            val game = action.gameName.cleanGameName()
            session.copy(gameName = game)
        }

        is GameAction.SetOptions -> setOptions(session, action.options.sanitized())

        GameAction.ToggleClock -> {
            val now = clock()
            val t = session.timing
            session.copy(timing = if (t.isRunning) t.paused(now) else t.copy(runningSince = now))
        }

        // In bowling the frames decide whose turn it is.
        GameAction.NextTurn -> if (session.options.ruleset != null) session else passTurn(session, forward = true)
        is GameAction.EndTurnOf -> if (session.activePlayerId != action.playerId) session else reduce(session, GameAction.NextTurn)
        GameAction.PreviousTurn -> if (session.options.ruleset != null) session else passTurn(session, forward = false)
        is GameAction.SetActivePlayer ->
            if (!session.options.turnTracking || session.options.ruleset != null || session.player(action.playerId) == null) session
            else handOver(session, action.playerId)

        GameAction.TimeOut -> timeOut(session)

        is GameAction.AdjustClock -> session.updatePlayer(action.playerId) { p ->
            p.copy(clockMillis = p.clockMillis?.let { (it + action.deltaMillis).coerceIn(-MAX_CLOCK_MILLIS, MAX_CLOCK_MILLIS) })
        }

        is GameAction.SetConceded -> {
            // Out and a hand-set Winner/Loser exclude each other: going out or coming back in clears the mark.
            val updated = session.updatePlayer(action.playerId) { it.copy(conceded = action.conceded, mark = Mark.NONE) }
            // A seat that concedes on its own turn hands the turn on.
            if (action.conceded && session.activePlayerId == action.playerId) passTurn(updated, forward = true) else updated
        }

        is GameAction.SetMark -> session.updatePlayer(action.playerId) { p ->
            val index = action.memberIndex
            when {
                // Marking a seat Winner brings it back in if it had conceded.
                index == null -> p.copy(mark = action.mark, conceded = p.conceded && action.mark != Mark.WINNER)
                index in p.members.indices ->
                    p.copy(members = p.members.mapIndexed { i, m -> if (i == index) m.copy(mark = action.mark) else m })
                else -> p
            }
        }

        is GameAction.SetProfile -> session.updatePlayer(action.playerId) { p ->
            val profile = action.profile
            if (profile == null) p.copy(profileId = null)
            else p.copy(name = profile.name.cleanName(p.name), colorHex = profile.colorHex, profileId = profile.id)
        }

        is GameAction.SetTeamMembers -> session.updatePlayer(action.playerId) { p ->
            p.copy(members = action.members.cleanMembers())
        }

        is GameAction.SetRoundPoints -> {
            val round = action.round.coerceIn(1, session.round)
            val current = session.pointsIn(round, action.playerId)
            adjust(session, action.playerId, CounterTarget.Primary, action.points - current, coalesce = false, round = round)
        }

        is GameAction.SetRoundPointsBatch -> setRoundPointsBatch(session, action)

        is GameAction.SetMonarch -> session.copy(monarchId = action.playerId?.takeIf { session.player(it) != null })
        is GameAction.SetDealer -> setDealer(session, action.playerId)
        is GameAction.SetCounterHidden -> session.updatePlayer(action.playerId) { p ->
            p.copy(subCounters = p.subCounters.map { if (it.id == action.subCounterId) it.copy(hidden = action.hidden) else it })
        }
        is GameAction.SetPattern -> session.updatePlayer(action.playerId) { it.copy(pattern = action.pattern) }
        is GameAction.SetInitiative -> session.copy(initiativeId = action.playerId?.takeIf { session.player(it) != null })
        is GameAction.SetDayNight -> session.copy(dayNight = action.dayNight)

        is GameAction.ThrowDart -> throwDart(session, action.segment, action.multiplier)
        GameAction.EndVisit -> endVisit(session)
        is GameAction.Play -> play(session, action.playerId, action.value, action.key, action.cleared)

        GameAction.NextRound -> session.copy(round = session.round + 1)

        is GameAction.EditEntry -> editEntry(session, action.entryId, action.delta)

        is GameAction.SetStep -> {
            val step = action.step.coerceIn(1, Limits.MAX_STEP)
            val ids = action.playerIds.toSet()
            session.copy(players = session.players.map { p ->
                when {
                    p.id !in ids -> p
                    action.counterName == null -> p.copy(scoreStep = step)
                    else -> p.copy(subCounters = p.subCounters.map {
                        if (it.name.equals(action.counterName, ignoreCase = true)) it.copy(step = step) else it
                    })
                }
            })
        }

        GameAction.ResetScores -> {
            val now = clock()
            session.copy(
                players = session.players.map { p ->
                    p.copy(
                        primaryScore = session.startingScore,
                        subCounters = p.subCounters.map { it.copy(value = 0) },
                        timeMillis = 0,
                        conceded = false,
                        mark = Mark.NONE,
                        members = p.members.map { it.copy(mark = Mark.NONE) },
                        commanderDamage = emptyMap(),
                        clockMillis = session.options.timeControl?.bankMillis,
                    )
                },
                historyLog = emptyList(),
                round = 1,
                activePlayerId = if (session.options.turnTracking) session.players.minBy { it.seatIndex }.id else null,
                dealerOffset = 0,
                timing = freshTiming(session.options, now),
                monarchId = null,
                initiativeId = null,
                dayNight = null,
                darts = emptyList(),
                redo = emptyList(),
                redoDarts = emptyList(),
                plays = emptyList(),
                redoPlays = emptyList(),
            ).let { if (it.options.ruleset != null) withPlayScores(it, batch = null) else it }
        }

        is GameAction.NewGame -> {
            val options = action.options ?: session.options
            val fresh = newSession(action.playerCount, action.startingScore, action.gameName, options, action.counters.orEmpty())
            val teamSize = action.teamSize?.coerceIn(1, Limits.MAX_TEAM_MEMBERS)
            // Tap steps belong to a game (Uno counts in tens), so they carry over only into the same game.
            val sameGame = fresh.gameName.equals(session.gameName, ignoreCase = true)
            // Keep names, colors, profiles and (unless counters were given) counter layout for seats that carry over.
            val players = fresh.players.map { p ->
                val old = session.players.getOrNull(p.seatIndex)
                val carried = if (old == null) p else p.copy(
                    id = if (action.sameSeries) old.id else p.id,
                    name = old.name,
                    colorHex = old.colorHex,
                    rotation = old.rotation,
                    profileId = old.profileId,
                    subCounters = if (action.counters == null) {
                        old.subCounters.map { it.copy(value = 0, step = if (sameGame) it.step else 1) }
                    } else p.subCounters,
                    members = old.members,
                    scoreStep = if (sameGame) old.scoreStep else 1,
                )
                when {
                    teamSize == null -> carried
                    teamSize == 1 -> carried.copy(name = soloSeatName(old, p.seatIndex), members = emptyList())
                    // A team of the same size carries over as it was.
                    carried.members.size == teamSize -> carried
                    else -> carried.copy(
                        name = "Team ${p.seatIndex + 1}",
                        profileId = null,
                        members = List(teamSize) { TeamMember("Player ${p.seatIndex * teamSize + it + 1}") },
                    )
                }
            }
            fresh.copy(
                players = players,
                activePlayerId = fresh.activePlayerId?.let { players.first().id },
                seriesId = if (action.sameSeries) session.seriesKey else null,
            )
        }
    }

    private fun adjust(
        session: GameSession,
        playerId: String,
        target: CounterTarget,
        delta: Int,
        coalesce: Boolean,
        round: Int = session.round,
    ): GameSession {
        val player = session.player(playerId) ?: return session
        val current = player.valueOf(target) ?: return session
        val next = (current.toLong() + delta).coerceIn(Limits.MIN_VALUE.toLong(), Limits.MAX_VALUE.toLong()).toInt()
        val applied = next - current
        if (applied == 0) return session

        val now = clock()
        val subId = target.storedId
        val last = session.historyLog.lastOrNull()
        val merge = coalesce && last != null && last.batchId == null &&
            last.playerId == playerId &&
            last.subCounterId == subId &&
            last.round == round &&
            now - last.timestamp in 0..coalesceWindowMs

        val history = if (merge) {
            val mergedDelta = last!!.delta + applied
            val rest = session.historyLog.dropLast(1)
            if (mergedDelta == 0) rest
            else rest + last.copy(timestamp = now, delta = mergedDelta, resultingValue = next)
        } else {
            session.historyLog + ScoreHistoryEntry(
                id = newId(),
                timestamp = now,
                round = round,
                playerId = playerId,
                subCounterId = subId,
                delta = applied,
                resultingValue = next,
            )
        }

        return session.withValue(playerId, target, next).copy(historyLog = history)
    }

    /** Commander damage also costs that much life; both are logged as one undoable batch. */
    private fun commanderDamage(
        session: GameSession,
        playerId: String,
        target: CounterTarget.Commander,
        delta: Int,
    ): GameSession {
        val player = session.player(playerId) ?: return session
        if (target.fromPlayerId == playerId || session.player(target.fromPlayerId) == null) return session
        val current = player.valueOf(target) ?: 0
        val next = (current + delta).coerceIn(0, MAX_COMMANDER_DAMAGE)
        val applied = next - current
        if (applied == 0) return session
        val life = (player.primaryScore - applied).clampValue()

        val batch = newId()
        val now = clock()
        val entries = listOf(
            ScoreHistoryEntry(newId(), now, session.round, playerId, target.storedId, applied, next, batch),
            ScoreHistoryEntry(newId(), now, session.round, playerId, null, life - player.primaryScore, life, batch),
        ).filter { it.delta != 0 }
        return session
            .withValue(playerId, target, next)
            .withValue(playerId, CounterTarget.Primary, life)
            .copy(historyLog = session.historyLog + entries)
    }

    private fun bulkEdit(session: GameSession, action: GameAction.BulkEdit): GameSession {
        val batch = newId()
        val now = clock()
        val ids = action.playerIds.toSet()
        var result = session
        val entries = mutableListOf<ScoreHistoryEntry>()
        session.players.filter { it.id in ids }.forEach { p ->
            val target = if (action.counterName == null) CounterTarget.Primary
            else p.subCounters.firstOrNull { it.name.equals(action.counterName, ignoreCase = true) }
                ?.let { CounterTarget.Sub(it.id) } ?: return@forEach
            val current = p.valueOf(target) ?: return@forEach
            val next = when (action.mode) {
                BulkMode.SET -> action.value
                BulkMode.ADD -> current + action.value
            }.clampValue()
            if (next == current) return@forEach
            result = result.withValue(p.id, target, next)
            entries += ScoreHistoryEntry(
                id = newId(),
                timestamp = now,
                round = session.round,
                playerId = p.id,
                subCounterId = target.storedId,
                delta = next - current,
                resultingValue = next,
                batchId = batch,
            )
        }
        return result.copy(historyLog = session.historyLog + entries)
    }

    private fun setRoundPointsBatch(session: GameSession, action: GameAction.SetRoundPointsBatch): GameSession {
        val round = action.round.coerceIn(1, session.round)
        val batch = newId()
        val now = clock()
        var result = session
        val entries = mutableListOf<ScoreHistoryEntry>()
        session.players.filter { it.id in action.points }.forEach { p ->
            val scored = session.pointsIn(round, p.id)
            val next = (p.primaryScore + action.points.getValue(p.id) - scored).clampValue()
            if (next == p.primaryScore) return@forEach
            result = result.withValue(p.id, CounterTarget.Primary, next)
            entries += ScoreHistoryEntry(newId(), now, round, p.id, null, next - p.primaryScore, next, batch)
        }
        return result.copy(historyLog = session.historyLog + entries)
    }

    private fun undo(session: GameSession): GameSession {
        val step = session.historyLog.lastStep() ?: return session
        var result = session.copy(historyLog = session.historyLog.dropLast(step.size), redo = session.redo + step)
        step.asReversed().forEach { e ->
            val current = result.player(e.playerId)?.valueOf(e.target) ?: return@forEach
            result = result.withValue(e.playerId, e.target, current - e.delta)
        }
        return result
    }

    /** Re-applies the last undone step; changes to counters or seats that are gone are skipped. */
    private fun redo(session: GameSession): GameSession {
        val step = session.redo.lastStep() ?: return session
        var result = session.copy(redo = session.redo.dropLast(step.size))
        val restored = mutableListOf<ScoreHistoryEntry>()
        step.forEach { e ->
            val current = result.player(e.playerId)?.valueOf(e.target) ?: return@forEach
            val next = clampFor(e.target, current + e.delta)
            if (next == current) return@forEach
            result = result.withValue(e.playerId, e.target, next)
            restored += e.copy(delta = next - current, resultingValue = next)
        }
        return result.copy(historyLog = result.historyLog + restored)
    }

    /**
     * Sets entry [entryId]'s change to [delta] (0 removes it). The counter moves by the
     * difference and later entries on that counter shift with it, so the log still adds up.
     * Commander damage keeps its life loss in step.
     */
    private fun editEntry(session: GameSession, entryId: String, delta: Int): GameSession {
        if (session.options.darts != null) return session
        val index = session.historyLog.indexOfFirst { it.id == entryId }
        if (index < 0) return session
        val entry = session.historyLog[index]
        val current = session.player(entry.playerId)?.valueOf(entry.target) ?: return session
        val next = clampFor(entry.target, current.toLong() + delta - entry.delta)
        val shift = next - current
        val edited = entry.delta + shift
        if (shift == 0 && edited != 0) return session
        val log = session.historyLog.mapIndexedNotNull { i, e ->
            when {
                i == index -> if (edited == 0) null else e.copy(delta = edited, resultingValue = clampFor(e.target, e.resultingValue.toLong() + shift))
                i > index && e.playerId == entry.playerId && e.subCounterId == entry.subCounterId ->
                    e.copy(resultingValue = clampFor(e.target, e.resultingValue.toLong() + shift))
                else -> e
            }
        }
        val result = session.withValue(entry.playerId, entry.target, next).copy(historyLog = log)
        if (entry.target !is CounterTarget.Commander || entry.batchId == null) return result
        // Commander damage also cost that much life, logged in the same batch: keep the two in step.
        val life = result.historyLog.firstOrNull { it.batchId == entry.batchId && it.playerId == entry.playerId && it.subCounterId == null }
            ?: return result
        return editEntry(result, life.id, life.delta - shift)
    }

    private fun removePlayer(session: GameSession, playerId: String): GameSession {
        if (session.players.size <= Limits.MIN_PLAYERS || session.player(playerId) == null) return session
        // The turn moves on first, so the removed seat's turn time is credited before it goes.
        val passed = if (session.activePlayerId == playerId) passTurn(session, forward = true, countRound = false) else session
        val damageId = CounterTarget.Commander(playerId).storedId
        val remaining = passed.players
            .filterNot { it.id == playerId }
            .mapIndexed { index, p -> p.copy(seatIndex = index, commanderDamage = p.commanderDamage - playerId) }
        return passed.copy(
            players = remaining,
            darts = passed.darts.filterNot { it.playerId == playerId },
            plays = passed.plays.filterNot { it.playerId == playerId },
            redoPlays = passed.redoPlays.filterNot { it.playerId == playerId },
            historyLog = passed.historyLog.filterNot { it.playerId == playerId || it.subCounterId == damageId },
            activePlayerId = passed.activePlayerId?.takeIf { it != playerId } ?: remaining.first().id.takeIf { passed.options.turnTracking },
            monarchId = passed.monarchId?.takeIf { it != playerId },
            initiativeId = passed.initiativeId?.takeIf { it != playerId },
        )
    }

    private fun setOptions(session: GameSession, options: MatchOptions): GameSession {
        val now = clock()
        var s = session
        if (!options.turnTracking && s.activePlayerId != null) {
            // Credit the turn in progress before tracking stops.
            s = creditTurn(s, s.timing.settled(now)).copy(activePlayerId = null)
        }
        if (options.turnTracking && s.activePlayerId == null) {
            val out = s.outcome().eliminated
            s = s.copy(activePlayerId = (s.players.firstOrNull { it.id !in out } ?: s.players.first()).id)
        }
        val timing = when {
            options.usesClock && !s.options.usesClock && !s.timing.isRunning -> s.timing.copy(runningSince = now)
            !options.usesClock && s.timing.isRunning -> s.timing.paused(now)
            else -> s.timing
        }
        val control = options.timeControl
        val players = when {
            control == null -> s.players.map { it.copy(clockMillis = null) }
            // A new or resized bank starts every seat over; bonus changes apply from the next turn.
            control.bankSeconds != s.options.timeControl?.bankSeconds -> s.players.map { it.copy(clockMillis = control.bankMillis) }
            else -> s.players
        }
        // Turning dealer rotation on keeps the seat on turn (or the first seat) as this round's opener.
        val dealerOffset = if (options.rotateDealer && !s.options.rotateDealer && s.players.isNotEmpty()) {
            val order = s.players.sortedBy { it.seatIndex }
            val opener = order.indexOfFirst { it.id == s.activePlayerId }.coerceAtLeast(0)
            (opener - (s.round - 1)).mod(order.size)
        } else s.dealerOffset
        val updated = s.copy(options = options, timing = timing, players = players, dealerOffset = dealerOffset)
        val rules = options.ruleset
        if (rules != null || session.options.ruleset != null) {
            // The points of a set sport still stand under other rules of the same kind (golden
            // point, best of five); a different kind of game starts the scores over.
            // A score sheet keeps its boxes when categories are renamed, added or removed.
            val sameKind = (options.rally != null && options.rally.sport == session.options.rally?.sport) ||
                (options.bowling != null && session.options.bowling != null && options.bowling == session.options.bowling) ||
                (options.scoreSheet != null && session.options.scoreSheet != null)
            val start = if (rules != null) 0 else session.startingScore
            val reset = if (sameKind) updated else updated.copy(
                players = updated.players.map { it.copy(primaryScore = start) },
                startingScore = start,
                plays = emptyList(),
                redoPlays = emptyList(),
                historyLog = emptyList(),
                round = 1,
                redo = emptyList(),
            )
            if (rules != null) return withPlayScores(reset, batch = null)
            if (options.darts == null) return reset.copy(activePlayerId = reset.activePlayerId.takeIf { options.turnTracking })
        }
        // New darts rules start the scores over: old darts and points don't carry into another game.
        val darts = options.darts
        if (darts == null || darts == session.options.darts) return updated
        // Legs and sets only change how far the match goes: the darts so far still count.
        val previous = session.options.darts
        if (previous != null && darts.copy(legs = 1, sets = 1) == previous.copy(legs = 1, sets = 1)) {
            return withDartScores(updated, batch = null)
        }
        val start = darts.startScore
        return updated.copy(
            players = updated.players.map { it.copy(primaryScore = start) },
            startingScore = start,
            darts = emptyList(),
            historyLog = emptyList(),
            round = 1,
            redo = emptyList(),
            redoDarts = emptyList(),
            dealerOffset = 0,
        )
    }

    private fun throwDart(session: GameSession, segment: Int, multiplier: Int): GameSession {
        if (session.options.darts == null || session.outcome().finished) return session
        val active = session.activePlayerId?.let(session::player) ?: return session
        if (segment !in 0..20 && segment != BULL) return session
        val ring = when (segment) {
            0 -> 1
            BULL -> multiplier.coerceIn(1, 2)
            else -> multiplier.coerceIn(1, 3)
        }
        val before = session.dartsState()
        val open = before.openVisit?.takeIf { it.playerId == active.id }
        val visit = open?.number ?: ((session.darts.maxOfOrNull { it.visit } ?: 0) + 1)
        val dart = Dart(newId(), active.id, visit, session.round, segment, ring, leg = before.leg)
        val thrown = withDartScores(session.copy(darts = session.darts + dart), batch = dart.id)
        val after = thrown.dartsState()
        return when {
            after.finished -> thrown
            // A won leg: the next one opens with the seat after the last leg's opener, from round 1.
            after.leg != before.leg -> handOver(thrown, legOpener(thrown)).copy(round = 1)
            after.visits.last().closed -> passTurn(thrown, forward = true)
            else -> thrown
        }
    }

    /** The seat that throws first in the current leg, skipping seats that are out. */
    private fun legOpener(session: GameSession): String {
        val order = session.players.sortedBy { it.seatIndex }
        val first = session.firstSeatIndex()
        return (0 until order.size).map { order[(first + it) % order.size] }.firstOrNull { !it.conceded }?.id ?: order[first].id
    }

    /** Fills the active seat's visit with misses, which passes the turn. */
    private fun endVisit(session: GameSession): GameSession {
        if (session.options.darts == null) return session
        val active = session.activePlayerId ?: return session
        val thrown = session.dartsState().openVisit?.takeIf { it.playerId == active }?.darts?.size ?: 0
        return (thrown until DARTS_PER_VISIT).fold(session) { s, _ ->
            if (s.activePlayerId == active) throwDart(s, 0, 1) else s
        }
    }

    /** Set sports and bowling: records one play if the rules allow it, and rescores the match. */
    private fun play(session: GameSession, playerId: String?, value: Int, key: String? = null, cleared: Boolean = false): GameSession {
        val rules = session.options.ruleset ?: return session
        // A score sheet can still be corrected once every box is filled.
        if (session.outcome().finished && session.options.scoreSheet == null) return session
        val by = playerId ?: rules.replay(session).activeId ?: return session
        val play = Play(newId(), by, value, key, cleared)
        if (!rules.accepts(session, play)) return session
        return withPlayScores(session.copy(plays = session.plays + play), batch = play.id)
    }

    private fun undoPlay(session: GameSession): GameSession {
        val last = session.plays.last()
        return withPlayScores(
            session.copy(
                plays = session.plays.dropLast(1),
                historyLog = session.historyLog.filterNot { it.batchId == last.id },
                redoPlays = session.redoPlays + last,
            ),
            batch = null,
        )
    }

    private fun redoPlay(session: GameSession): GameSession {
        val last = session.redoPlays.last()
        val rest = session.redoPlays.dropLast(1)
        return play(session.copy(redoPlays = rest), last.playerId, last.value, last.key, last.cleared).copy(redoPlays = rest)
    }

    /**
     * Sets every seat's score, the turn and the round from the plays; with a [batch], logs the
     * score changes under it (a set won, pins in bowling).
     */
    private fun withPlayScores(session: GameSession, batch: String?): GameSession {
        val state = session.options.ruleset?.replay(session) ?: return session
        val now = clock()
        val entries = mutableListOf<ScoreHistoryEntry>()
        val players = session.players.map { p ->
            val score = state.scores[p.id] ?: return@map p
            if (batch != null && score != p.primaryScore) {
                entries += ScoreHistoryEntry(newId(), now, state.round, p.id, null, score - p.primaryScore, score, batch)
            }
            p.copy(primaryScore = score)
        }
        return session.copy(
            players = players,
            historyLog = session.historyLog + entries,
            round = state.round,
            activePlayerId = if (session.options.turnTracking) state.activeId ?: session.activePlayerId else null,
        )
    }

    /** Takes back the last dart and gives the turn back to whoever threw it. */
    private fun undoDart(session: GameSession): GameSession {
        val last = session.darts.last()
        val trimmed = withDartScores(
            session.copy(
                darts = session.darts.dropLast(1),
                historyLog = session.historyLog.filterNot { it.batchId == last.id },
                redoDarts = session.redoDarts + last,
            ),
            batch = null,
        )
        val back = if (trimmed.activePlayerId == last.playerId || trimmed.player(last.playerId) == null) trimmed
        else handOver(trimmed, last.playerId)
        return back.copy(round = last.round)
    }

    /** Throws the last undone dart again, by the seat that threw it. */
    private fun redoDart(session: GameSession): GameSession {
        val dart = session.redoDarts.last()
        val rest = session.redoDarts.dropLast(1)
        val base = session.copy(redoDarts = rest)
        if (base.player(dart.playerId) == null) return base
        val ready = if (base.activePlayerId == dart.playerId) base else handOver(base, dart.playerId)
        return throwDart(ready.copy(round = dart.round), dart.segment, dart.multiplier).copy(redoDarts = rest)
    }

    /**
     * Sets every seat's score from its darts; with a [batch], logs the changes under it. The
     * leg's opener moves one seat each leg, so it follows the leg being played.
     */
    private fun withDartScores(session: GameSession, batch: String?): GameSession {
        val state = session.dartsState()
        val seats = state.seats
        val now = clock()
        val entries = mutableListOf<ScoreHistoryEntry>()
        // The dart that wins a leg is logged with the leg's last scores (e.g. down to 0); the
        // next leg starting over is not a score change anyone made.
        val legWon = batch != null && session.darts.lastOrNull()?.let { it.id == batch && it.leg < state.leg } == true
        val logged = if (legWon) state.lastLegScores else seats.mapValues { it.value.score }
        val players = session.players.map { p ->
            val score = seats[p.id]?.score ?: return@map p
            val shown = logged[p.id] ?: score
            if (batch != null && shown != p.primaryScore) {
                entries += ScoreHistoryEntry(newId(), now, session.round, p.id, null, shown - p.primaryScore, shown, batch)
            }
            p.copy(primaryScore = score)
        }
        return session.copy(
            players = players,
            historyLog = session.historyLog + entries,
            dealerOffset = (state.leg - 1).mod(session.players.size.coerceAtLeast(1)),
        )
    }

    /** Timer mode: knocks the active seat out once its bank is empty, if the match says so. */
    private fun timeOut(session: GameSession): GameSession {
        val control = session.options.timeControl ?: return session
        val active = session.activePlayerId?.let(session::player) ?: return session
        val now = clock()
        val left = session.liveClockMillis(active, now) ?: return session
        if (!control.outOnTimeout || left > 0) return session
        val settled = creditTurn(session, session.timing.settled(now))
        val flagged = settled.updatePlayer(active.id) { it.copy(clockMillis = 0) }
        val passed = passTurn(flagged, forward = true, countRound = false)
        return if (passed.outcome().finished) passed.copy(timing = passed.timing.paused(now)) else passed
    }

    /**
     * Moves the turn one seat (skipping seats that are out) and rolls the round over once every
     * seat has had its turn. With dealer rotation the next round opens one seat further on.
     */
    private fun passTurn(session: GameSession, forward: Boolean, countRound: Boolean = true): GameSession {
        if (!session.options.turnTracking || session.players.isEmpty()) return session
        val order = session.players.sortedBy { it.seatIndex }
        val n = order.size
        val start = order.indexOfFirst { it.id == session.activePlayerId }
        if (start < 0) return handOver(session, order[session.firstSeatIndex()].id)

        val out = session.outcome().eliminated
        val skip = if (order.all { it.id in out }) emptySet() else out
        // Positions counted from the seat that opened this round, so passing it ends the round.
        val opener = session.firstSeatIndex()
        fun rel(i: Int) = (i - opener).mod(n)
        var index = start
        var wrapped = false
        do {
            val next = if (forward) (index + 1) % n else (index - 1 + n) % n
            if (forward && rel(next) <= rel(index) || !forward && rel(next) >= rel(index)) wrapped = true
            index = next
        } while (order[index].id in skip && index != start)

        val round = when {
            !countRound || !wrapped -> session.round
            forward -> session.round + 1
            else -> (session.round - 1).coerceAtLeast(1)
        }
        if (round != session.round && session.options.rotateDealer) {
            // The new round opens with its own first seat (or, going back, ends with the seat before it).
            val first = session.firstSeatIndex(round)
            val step = if (forward) 1 else -1
            var seat = if (forward) first else (first - 1).mod(n)
            repeat(n) { if (order[seat].id in skip) seat = (seat + step).mod(n) }
            return handOver(session, order[seat].id).copy(round = round)
        }
        return handOver(session, order[index].id).copy(round = round)
    }

    /**
     * Dealer rotation: [playerId] deals this round. If the turn still sits with the round's old
     * opener, it moves to the new one (the seat after the dealer).
     */
    private fun setDealer(session: GameSession, playerId: String): GameSession {
        if (!session.options.rotateDealer) return session
        val order = session.players.sortedBy { it.seatIndex }
        val dealer = order.indexOfFirst { it.id == playerId }
        if (dealer < 0) return session
        val n = order.size
        val oldOpener = order[session.firstSeatIndex()].id
        val moved = session.copy(dealerOffset = (dealer + 1 - (session.round - 1)).mod(n))
        val newOpener = order[moved.firstSeatIndex()].id
        return if (session.options.turnTracking && session.activePlayerId == oldOpener && newOpener != oldOpener) {
            handOver(moved, newOpener)
        } else moved
    }

    /** Credits the outgoing seat's turn time and starts a fresh turn for [playerId]. */
    private fun handOver(session: GameSession, playerId: String): GameSession {
        val credited = creditTurn(session, session.timing.settled(clock()))
        return credited.copy(activePlayerId = playerId)
    }

    private fun creditTurn(session: GameSession, settled: Timing): GameSession {
        val active = session.activePlayerId
        val control = session.options.timeControl
        val turn = settled.turnMillis
        val withTime = if (active == null) session
        else session.updatePlayer(active) { p ->
            val bank = p.clockMillis
            val left = if (control == null || bank == null) bank else {
                val charged = bank - (turn - control.delayMillis).coerceAtLeast(0)
                // The increment rewards finishing in time; a seat already out of time gets none.
                if (charged > 0) charged + control.incrementMillis else charged
            }
            p.copy(timeMillis = p.timeMillis + turn, clockMillis = left)
        }
        return withTime.copy(timing = settled.copy(turnMillis = 0))
    }

    private fun newPlayer(seat: Int, score: Int, options: MatchOptions) = Player(
        id = newId(),
        name = "Player ${seat + 1}",
        colorHex = Accents.all[seat % Accents.all.size],
        primaryScore = score,
        seatIndex = seat,
        clockMillis = options.timeControl?.bankMillis,
    )

    /** Timer mode starts paused, so the first tap on the clock starts the match. */
    private fun freshTiming(options: MatchOptions, now: Long) =
        Timing(runningSince = if (options.usesClock && options.timeControl == null) now else null)

    companion object {
        const val MAX_COMMANDER_DAMAGE = 99
        private const val MAX_CLOCK_MILLIS = Limits.MAX_BANK_SECONDS * 1000L
    }
}

/**
 * Seat timers, the turn limit and timer mode only make sense with an active seat. Darts
 * always track turns, use the board instead of the round sheet, and decide the result themselves.
 */
fun MatchOptions.sanitized(): MatchOptions = (darts?.let { copy(rally = null, bowling = null, scoreSheet = null) } ?: this).let { o ->
    // One play-by-play mode at a time; set sports, bowling and score sheets bring their own result.
    val rally = o.rally
    val bowling = o.bowling.takeIf { rally == null }
    val sheet = o.scoreSheet.takeIf { rally == null && bowling == null }
    if (rally == null && bowling == null && sheet == null) o
    else o.copy(
        rally = rally?.copy(setsToWin = rally.setsToWin.coerceIn(1, 4), firstServer = rally.firstServer.coerceIn(0, 1)),
        bowling = bowling?.copy(frames = bowling.frames.coerceIn(1, 10)),
        scoreSheet = sheet?.sanitized(),
        turnTracking = bowling != null,
        sheetMode = false,
        winRule = WinRule(),
        resultRules = emptyList(),
        rotateDealer = false,
        handCalculator = null,
    )
}.dartsSanitized()

private fun MatchOptions.dartsSanitized(): MatchOptions = (darts?.let { d ->
    copy(
        turnTracking = true,
        sheetMode = false,
        winRule = WinRule(),
        resultRules = emptyList(),
        rotateDealer = false,
        darts = d.copy(
            start = d.start.coerceIn(MIN_X01_START, MAX_X01_START),
            rounds = d.rounds.coerceIn(1, 20),
            legs = if (d.playsLegs) d.legs.coerceIn(1, Limits.MAX_LEGS) else 1,
            sets = if (d.playsLegs) d.sets.coerceIn(1, Limits.MAX_SETS) else 1,
        ),
    )
} ?: this).run { copy(
    handCalculator = handCalculator?.takeIf { sheetMode },
    seatTimers = seatTimers && turnTracking,
    turnLimitSeconds = turnLimitSeconds?.takeIf { turnTracking }?.coerceIn(5, Limits.MAX_TURN_LIMIT_SECONDS),
    timeControl = timeControl?.takeIf { turnTracking }?.let {
        it.copy(
            bankSeconds = it.bankSeconds.coerceIn(Limits.MIN_BANK_SECONDS, Limits.MAX_BANK_SECONDS),
            bonusSeconds = if (it.bonus == TimeBonus.NONE) 0 else it.bonusSeconds.coerceIn(0, Limits.MAX_BONUS_SECONDS),
        )
    },
    winRule = winRule.copy(
        target = winRule.target.coerceIn(Limits.MIN_VALUE, Limits.MAX_VALUE),
        roundLimit = winRule.roundLimit?.coerceIn(1, Limits.MAX_ROUND_LIMIT),
    ),
    resultRules = resultRules.filter { it.mark != Mark.NONE }.take(Limits.MAX_RESULT_RULES)
        .map { it.copy(value = it.value.coerceIn(Limits.MIN_VALUE, Limits.MAX_VALUE)) },
) }

/** Names trimmed, ids unique, at most [Limits.MAX_SHEET_CATEGORIES] categories. */
fun ScoreSheet.sanitized(): ScoreSheet {
    val seen = mutableSetOf<String>()
    return copy(
        // Names are only capped: they are typed live, so trimming would eat the space being typed.
        name = name.take(Limits.MAX_GAME_NAME_LENGTH),
        categories = categories.filter { it.id.isNotBlank() && seen.add(it.id) }.take(Limits.MAX_SHEET_CATEGORIES).map {
            it.copy(name = it.name.take(Limits.MAX_NAME_LENGTH), choices = it.choices.distinct().take(12))
        },
        bonusAt = bonusAt?.coerceIn(1, Limits.MAX_VALUE),
        bonus = bonus.coerceIn(0, Limits.MAX_VALUE),
        bonusName = bonusName.trim().take(Limits.MAX_NAME_LENGTH).ifEmpty { "Bonus" },
    )
}

/** Low starts are allowed for checkout practice. */
private const val MIN_X01_START = 2
private const val MAX_X01_START = 1001

/** Points each seat scored in each round, from the score changes logged in that round. */
fun GameSession.roundPoints(): Map<Pair<Int, String>, Int> =
    historyLog.filter { it.subCounterId == null }
        .groupBy { it.round to it.playerId }
        .mapValues { (_, entries) -> entries.sumOf { it.delta } }

/** Points [playerId] scored in [round]. */
fun GameSession.pointsIn(round: Int, playerId: String): Int =
    historyLog.filter { it.playerId == playerId && it.subCounterId == null && it.round == round }.sumOf { it.delta }

private fun GameSession.updatePlayer(id: String, transform: (Player) -> Player): GameSession =
    copy(players = players.map { if (it.id == id) transform(it) else it })

private fun GameSession.withValue(playerId: String, target: CounterTarget, value: Int): GameSession =
    updatePlayer(playerId) { p ->
        when (target) {
            CounterTarget.Primary -> p.copy(primaryScore = value)
            is CounterTarget.Sub -> p.copy(subCounters = p.subCounters.map {
                if (it.id == target.subCounterId) it.copy(value = value) else it
            })
            is CounterTarget.Commander -> p.copy(
                commanderDamage = if (value == 0) p.commanderDamage - target.fromPlayerId
                else p.commanderDamage + (target.fromPlayerId to value),
            )
        }
    }

private fun Int.clampValue() = coerceIn(Limits.MIN_VALUE, Limits.MAX_VALUE)

/** [value] within what [target] can hold: commander damage runs 0–99, everything else the score limits. */
private fun clampFor(target: CounterTarget, value: Long): Int = when (target) {
    is CounterTarget.Commander -> value.coerceIn(0L, GameEngine.MAX_COMMANDER_DAMAGE.toLong())
    else -> value.coerceIn(Limits.MIN_VALUE.toLong(), Limits.MAX_VALUE.toLong())
}.toInt()

private fun clampFor(target: CounterTarget, value: Int): Int = clampFor(target, value.toLong())

/** The last undo step: the last entry, or the whole batch it belongs to. */
private fun List<ScoreHistoryEntry>.lastStep(): List<ScoreHistoryEntry>? {
    val last = lastOrNull() ?: return null
    return if (last.batchId == null) listOf(last) else takeLastWhile { it.batchId == last.batchId }
}

/** Snaps [degrees] to a rotation step in 0 until 360. */
fun normalizedRotation(degrees: Int): Int {
    val step = Limits.ROTATION_STEP
    val snapped = kotlin.math.round(degrees.toDouble() / step).toInt() * step
    return ((snapped % 360) + 360) % 360
}

private val AutoTeamName = Regex("""Team \d+""")

/**
 * Name of seat [seat] in a one-per-seat game: [old]'s name carries over, unless [old] was a team
 * or still has an automatic "Team n" name — a team's name isn't a player's.
 */
fun soloSeatName(old: Player?, seat: Int): String = when {
    old == null || old.isTeam || AutoTeamName.matches(old.name.trim()) -> "Player ${seat + 1}"
    else -> old.name
}

private fun String.cleanName(fallback: String): String =
    trim().take(Limits.MAX_NAME_LENGTH).ifEmpty { fallback }

private fun String?.cleanGameName(): String? =
    this?.trim()?.take(Limits.MAX_GAME_NAME_LENGTH)?.ifEmpty { null }

private fun List<String>.cleanCounterNames(): List<String> =
    map { it.cleanName("Counter") }.distinctBy { it.lowercase() }.take(Limits.MAX_SUB_COUNTERS)

/** Trimmed, non-empty names, at most [Limits.MAX_TEAM_MEMBERS]. */
internal fun List<TeamMember>.cleanMembers(): List<TeamMember> =
    mapNotNull { m -> m.name.trim().take(Limits.MAX_NAME_LENGTH).takeIf { it.isNotEmpty() }?.let { m.copy(name = it) } }
        .take(Limits.MAX_TEAM_MEMBERS)

private fun Player.hasCounter(name: String) = subCounters.any { it.name.equals(name, ignoreCase = true) }
