package io.chronoscore.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.chronoscore.model.ScoreSheet
import io.chronoscore.model.ScoreSheets
import io.chronoscore.model.SheetCategory
import io.chronoscore.ui.formatScore
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.model.Limits

/**
 * Scores one box of a score sheet: the category's fixed values as buttons (Full house: 0 or
 * 25), Type a value for anything else, and Clear for a box already filled.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryDialog(
    playerName: String,
    category: SheetCategory,
    current: Int?,
    onPick: (Int) -> Unit,
    onType: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogFrame("$playerName · ${category.name}", onDismiss, maxWidth = 400.dp) {
        if (current != null) Note("Scored ${formatScore(current)}.")
        if (category.choices.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                category.choices.forEach { v ->
                    Pill(formatScore(v), selected = v == current) { onPick(v) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Type a value", Modifier.weight(1f), leadingIcon = ChronoIcons.Keypad, onClick = onType)
            if (current != null) Pill("Clear", Modifier.weight(1f), onClick = onClear)
        }
    }
}

/** Score sheet section of match options: pick a sheet, then name it and edit its categories. */
@Composable
internal fun SheetEditor(sheet: ScoreSheet?, onChange: (ScoreSheet?) -> Unit) {
    val c = ChronoTheme.colors
    SectionLabel("Score sheet")
    val built = ScoreSheets.all
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Off", Modifier.weight(1f), selected = sheet == null) { if (sheet != null) onChange(null) }
            built.forEach { s -> Pill(s.name, Modifier.weight(1f), selected = sheet?.name == s.name && sheet.categories == s.categories) { onChange(s) } }
        }
        Pill("New sheet of your own", Modifier.fillMaxWidth(), leadingIcon = ChronoIcons.Plus) { onChange(ScoreSheets.custom()) }
    }
    if (sheet == null) {
        Note("Every seat scores each category once, like Yahtzee or 7 Wonders. Make your own for any game scored by category.")
        return
    }
    ChronoTextField(
        value = sheet.name,
        onValueChange = { onChange(sheet.copy(name = it.take(Limits.MAX_GAME_NAME_LENGTH))) },
        label = "Sheet name",
        maxLength = Limits.MAX_GAME_NAME_LENGTH,
    )
    Text("Categories", style = ChronoTheme.type.body, color = c.text)
    sheet.categories.forEachIndexed { i, category ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ChronoTextField(
                value = category.name,
                onValueChange = { name ->
                    onChange(sheet.copy(categories = sheet.categories.mapIndexed { j, old -> if (j == i) old.copy(name = name.take(Limits.MAX_NAME_LENGTH)) else old }))
                },
                modifier = Modifier.weight(1f),
                placeholder = "Category",
            )
            IconTap(ChronoIcons.Close, "Remove ${category.name}", enabled = sheet.categories.size > 1) {
                onChange(sheet.copy(categories = sheet.categories.filterIndexed { j, _ -> j != i }))
            }
        }
    }
    if (sheet.categories.size < Limits.MAX_SHEET_CATEGORIES) {
        Pill("Add category", Modifier.fillMaxWidth(), leadingIcon = ChronoIcons.Plus) {
            // New ids never reuse an old one, so boxes already scored stay with their category.
            val next = (sheet.categories.mapNotNull { it.id.removePrefix("c").toIntOrNull() }.maxOrNull() ?: 0) + 1
            onChange(sheet.copy(categories = sheet.categories + SheetCategory("c$next", "Category $next")))
        }
    }
    SwitchRow("Lowest total wins", "For games where points count against you, like golf.", sheet.lowestWins) {
        onChange(sheet.copy(lowestWins = it))
    }
    Note("Renaming, adding or removing a category keeps the boxes already scored. Save the match as a preset to keep your sheet.")
}
