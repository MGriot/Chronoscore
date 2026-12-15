package io.chronoscore.ui

import androidx.compose.runtime.Composable
import io.chronoscore.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Names the app ships with (presets, games, counters, score sheet categories) are stored in
 * English, so stats, preset matching and backups don't depend on the language. They are shown
 * in the app's language here; a name the player typed is shown as it is.
 */
@Composable
fun builtInName(name: String): String = BuiltInNames[name]?.let { stringResource(it) } ?: name

private val BuiltInNames: Map<String, StringResource> = mapOf(
    // Counters
    "Poison" to Res.string.name_poison,
    "Commander" to Res.string.name_commander,
    "Casts" to Res.string.name_casts,
    "Energy" to Res.string.name_energy,
    "VP" to Res.string.name_vp,
    "Fouls" to Res.string.name_fouls,
    "Tax" to Res.string.name_tax,
    "Experience" to Res.string.name_experience,
    "Treasure" to Res.string.name_treasure,
    // Presets and games
    "Race to 10" to Res.string.name_race_to_10,
    "Chess clock" to Res.string.name_chess_clock,
    "Board game timer" to Res.string.name_board_game_timer,
    "Darts 501" to Res.string.name_darts_501,
    "Darts 301" to Res.string.name_darts_301,
    "Table tennis" to Res.string.table_tennis,
    "Volleyball" to Res.string.volleyball,
    "Beach volleyball" to Res.string.beach_volleyball,
    // Score sheets
    "Score sheet" to Res.string.score_sheet,
    "My sheet" to Res.string.name_my_sheet,
    "Ones" to Res.string.name_ones,
    "Twos" to Res.string.name_twos,
    "Threes" to Res.string.name_threes,
    "Fours" to Res.string.name_fours,
    "Fives" to Res.string.name_fives,
    "Sixes" to Res.string.name_sixes,
    "Three of a kind" to Res.string.name_three_of_a_kind,
    "Four of a kind" to Res.string.name_four_of_a_kind,
    "Full house" to Res.string.name_full_house,
    "Small straight" to Res.string.name_small_straight,
    "Large straight" to Res.string.name_large_straight,
    "Yahtzee bonus" to Res.string.name_yahtzee_bonus,
    "Military" to Res.string.name_military,
    "Treasury" to Res.string.name_treasury,
    "Wonder" to Res.string.name_wonder,
    "Civilian" to Res.string.name_civilian,
    "Commerce" to Res.string.name_commerce,
    "Guilds" to Res.string.name_guilds,
    "Science" to Res.string.name_science,
    "Round 1" to Res.string.name_round_1,
    "Round 2" to Res.string.name_round_2,
    "Round 3" to Res.string.name_round_3,
)
