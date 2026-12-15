package io.chronoscore.model

/** Presets shipped with the app. Saved presets live in the database next to these. */
object BuiltInPresets {
    const val ID_PREFIX = "builtin:"

    val all: List<GamePreset> = listOf(
        GamePreset(
            id = ID_PREFIX + "commander",
            name = "Commander",
            gameName = "Commander",
            playerCount = 4,
            startingScore = 40,
            // Casts counts how often the commander was cast from the command zone (tax is 2 per cast).
            counters = listOf("Poison", "Casts"),
            options = MatchOptions(turnTracking = true, mtgExtras = true, winRule = WinRule(WinMode.ELIMINATION, 0)),
        ),
        GamePreset(
            id = ID_PREFIX + "magic",
            name = "Magic 1v1",
            gameName = "Magic",
            playerCount = 2,
            startingScore = 20,
            counters = listOf("Poison"),
            options = MatchOptions(mtgExtras = true, winRule = WinRule(WinMode.ELIMINATION, 0)),
        ),
        GamePreset(
            id = ID_PREFIX + "hearts",
            name = "Hearts",
            gameName = "Hearts",
            playerCount = 4,
            startingScore = 0,
            options = MatchOptions(sheetMode = true, winRule = WinRule(WinMode.TARGET_SCORE, 100, lowestWins = true), rotateDealer = true),
        ),
        GamePreset(
            id = ID_PREFIX + "race10",
            name = "Race to 10",
            playerCount = 4,
            startingScore = 0,
            options = MatchOptions(turnTracking = true, winRule = WinRule(WinMode.TARGET_SCORE, 10)),
        ),
        GamePreset(
            id = ID_PREFIX + "clock",
            name = "Chess clock",
            playerCount = 2,
            startingScore = 0,
            options = MatchOptions(
                turnTracking = true,
                timeControl = TimeControl(bankSeconds = 10 * 60, bonus = TimeBonus.INCREMENT, bonusSeconds = 5),
            ),
        ),
        GamePreset(
            id = ID_PREFIX + "boardtimer",
            name = "Board game timer",
            playerCount = 4,
            startingScore = 0,
            options = MatchOptions(
                turnTracking = true,
                matchClock = true,
                timeControl = TimeControl(bankSeconds = 20 * 60, bonus = TimeBonus.DELAY, bonusSeconds = 10, outOnTimeout = false),
            ),
        ),
        GamePreset(
            id = ID_PREFIX + "catan",
            name = "Catan",
            gameName = "Catan",
            playerCount = 4,
            startingScore = 0,
            options = MatchOptions(turnTracking = true, winRule = WinRule(WinMode.TARGET_SCORE, 10)),
        ),
        GamePreset(
            id = ID_PREFIX + "carcassonne",
            name = "Carcassonne",
            gameName = "Carcassonne",
            playerCount = 4,
            startingScore = 0,
            options = MatchOptions(turnTracking = true),
        ),
        sheet(id = "uno", name = "Uno", seats = 4, target = 500),
        sheet(id = "rummy500", name = "Rummy 500", seats = 4, target = 500),
        // Penalty points: the match ends when a seat reaches 100, and the lowest total wins.
        sheet(id = "skyjo", name = "Skyjo", seats = 4, target = 100, lowestWins = true),
        sheet(id = "raffa", name = "Bocce · Raffa", seats = 2, target = 12, calc = HandCalc.BOCCE),
        sheet(id = "petanque", name = "Pétanque", seats = 2, target = 13, calc = HandCalc.BOCCE),
        // Points are hands won: the hand goes to whoever takes 61 of the 120 card points.
        sheet(id = "briscola", name = "Briscola", seats = 2, target = 2, calc = HandCalc.BRISCOLA),
        sheet(id = "scopa", name = "Scopa", seats = 2, target = 11, calc = HandCalc.SCOPA),
        sheet(id = "scopone", name = "Scopone", seats = 2, target = 11, calc = HandCalc.SCOPA, teamSize = 2),
        // Penalty points: a seat at 101 or more is out, the last one in wins.
        sheet(id = "scala40", name = "Scala 40", seats = 4, target = 101, calc = HandCalc.SCALA40, mode = WinMode.ELIMINATION_ABOVE),
        sheet(id = "burraco", name = "Burraco", seats = 2, target = 2005, calc = HandCalc.BURRACO, teamSize = 2),
        darts(id = "501", name = "Darts 501", rules = DartsRules(DartsGame.X01, start = 501)),
        darts(id = "301", name = "Darts 301", rules = DartsRules(DartsGame.X01, start = 301)),
        darts(id = "cricket", name = "Cricket", rules = DartsRules(DartsGame.CRICKET)),
        darts(id = "clock", name = "Around the Clock", rules = DartsRules(DartsGame.AROUND_THE_CLOCK)),
        darts(id = "shanghai", name = "Shanghai", rules = DartsRules(DartsGame.SHANGHAI, rounds = 7)),
        sport(id = "tennis", name = "Tennis", rally = RallyRules(RallySport.TENNIS, setsToWin = 2)),
        sport(id = "padel", name = "Padel", rally = RallyRules(RallySport.PADEL, setsToWin = 2, goldenPoint = true), teamSize = 2),
        sport(id = "pingpong", name = "Table tennis", rally = RallyRules(RallySport.TABLE_TENNIS, setsToWin = 3)),
        sport(id = "badminton", name = "Badminton", rally = RallyRules(RallySport.BADMINTON, setsToWin = 2)),
        sport(id = "volleyball", name = "Volleyball", rally = RallyRules(RallySport.VOLLEYBALL, setsToWin = 3)),
        sport(id = "beachvolley", name = "Beach volleyball", rally = RallyRules(RallySport.BEACH_VOLLEYBALL, setsToWin = 2), teamSize = 2),
        GamePreset(
            id = ID_PREFIX + "sport-bowling",
            name = "Bowling",
            gameName = "Bowling",
            playerCount = 2,
            startingScore = 0,
            options = MatchOptions(turnTracking = true, bowling = BowlingRules()),
        ),
    )

    /** A set sport: two sides (teams of [teamSize] for doubles), scored point by point. */
    private fun sport(id: String, name: String, rally: RallyRules, teamSize: Int? = null) = GamePreset(
        id = ID_PREFIX + "sport-" + id,
        name = name,
        gameName = name,
        playerCount = 2,
        startingScore = 0,
        options = MatchOptions(rally = rally),
        teamSize = teamSize,
    )

    private fun darts(id: String, name: String, rules: DartsRules) = GamePreset(
        id = ID_PREFIX + "darts-" + id,
        name = name,
        gameName = name,
        playerCount = 2,
        startingScore = rules.startScore,
        options = MatchOptions(turnTracking = true, darts = rules),
    )

    /** A round-sheet game that starts at 0, with a hand calculator when [calc] is set. */
    private fun sheet(
        id: String,
        name: String,
        seats: Int,
        target: Int,
        calc: HandCalc? = null,
        mode: WinMode = WinMode.TARGET_SCORE,
        teamSize: Int? = null,
        lowestWins: Boolean = false,
    ) = GamePreset(
        id = ID_PREFIX + id,
        name = name,
        gameName = name.substringAfter("· "),
        playerCount = seats,
        startingScore = 0,
        // Card games pass the deal round by round; boules have no dealer.
        options = MatchOptions(
            sheetMode = true, winRule = WinRule(mode, target, lowestWins), handCalculator = calc,
            rotateDealer = calc != HandCalc.BOCCE,
        ),
        teamSize = teamSize,
    )

    fun isBuiltIn(preset: GamePreset) = preset.id.startsWith(ID_PREFIX)
}

/** Groups for the preset list, in display order. Saved presets come first. */
enum class PresetCategory(val title: String) {
    SAVED("Your presets"),
    CARDS("Card games"),
    BOARD("Board games"),
    DARTS("Darts"),
    SPORTS("Sports"),
    TIMERS("Timers"),
    BOULES("Bocce & boules"),
}

/** "4 players", or "2 teams of 2" for team games. */
fun GamePreset.seatsLabel(): String =
    teamSize?.takeIf { it > 1 }?.let { "$playerCount teams of $it" }
        ?: "$playerCount " + if (playerCount == 1) "player" else "players"

/** True when [other] sets up the same match: everything but the id and preset name matches. */
fun GamePreset.sameSetupAs(other: GamePreset): Boolean {
    fun GamePreset.setup() = copy(id = "", name = "", teamSize = teamSize?.takeIf { it > 1 })
    return setup() == other.setup()
}

/** Where a preset is listed, worked out from what it turns on. */
fun GamePreset.category(): PresetCategory = when {
    !BuiltInPresets.isBuiltIn(this) -> PresetCategory.SAVED
    options.darts != null -> PresetCategory.DARTS
    options.rally != null || options.bowling != null -> PresetCategory.SPORTS
    options.timeControl != null -> PresetCategory.TIMERS
    options.handCalculator == HandCalc.BOCCE -> PresetCategory.BOULES
    options.sheetMode || options.mtgExtras -> PresetCategory.CARDS
    else -> PresetCategory.BOARD
}
