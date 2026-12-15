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
import io.chronoscore.resources.*
import io.chronoscore.ui.builtInName
import org.jetbrains.compose.resources.stringResource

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
    DialogFrame("$playerName · ${builtInName(category.name)}", onDismiss, maxWidth = 400.dp) {
        if (current != null) Note(stringResource(Res.string.scored_value, formatScore(current)))
        if (category.choices.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                category.choices.forEach { v ->
                    Pill(formatScore(v), selected = v == current) { onPick(v) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(Res.string.type_a_value), Modifier.weight(1f), leadingIcon = ChronoIcons.Keypad, onClick = onType)
            if (current != null) Pill(stringResource(Res.string.clear), Modifier.weight(1f), onClick = onClear)
        }
    }
}

/** Score sheet section of match options: pick a sheet, then name it and edit its categories. */
@Composable
internal fun SheetEditor(sheet: ScoreSheet?, onChange: (ScoreSheet?) -> Unit) {
    val c = ChronoTheme.colors
    SectionLabel(stringResource(Res.string.score_sheet))
    val built = ScoreSheets.all
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(Res.string.off), Modifier.weight(1f), selected = sheet == null) { if (sheet != null) onChange(null) }
            built.forEach { s -> Pill(builtInName(s.name), Modifier.weight(1f), selected = sheet?.name == s.name && sheet.categories == s.categories) { onChange(s) } }
        }
        Pill(stringResource(Res.string.new_own_sheet), Modifier.fillMaxWidth(), leadingIcon = ChronoIcons.Plus) { onChange(ScoreSheets.custom()) }
    }
    if (sheet == null) {
        Note(stringResource(Res.string.sheet_editor_note))
        return
    }
    ChronoTextField(
        value = sheet.name,
        onValueChange = { onChange(sheet.copy(name = it.take(Limits.MAX_GAME_NAME_LENGTH))) },
        label = stringResource(Res.string.sheet_name),
        maxLength = Limits.MAX_GAME_NAME_LENGTH,
    )
    Text(stringResource(Res.string.categories), style = ChronoTheme.type.body, color = c.text)
    sheet.categories.forEachIndexed { i, category ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ChronoTextField(
                value = builtInName(category.name),
                onValueChange = { name ->
                    onChange(sheet.copy(categories = sheet.categories.mapIndexed { j, old -> if (j == i) old.copy(name = name.take(Limits.MAX_NAME_LENGTH)) else old }))
                },
                modifier = Modifier.weight(1f),
                placeholder = stringResource(Res.string.category),
            )
            IconTap(ChronoIcons.Close, stringResource(Res.string.remove_named, builtInName(category.name)), enabled = sheet.categories.size > 1) {
                onChange(sheet.copy(categories = sheet.categories.filterIndexed { j, _ -> j != i }))
            }
        }
    }
    if (sheet.categories.size < Limits.MAX_SHEET_CATEGORIES) {
        // New ids never reuse an old one, so boxes already scored stay with their category.
        val next = (sheet.categories.mapNotNull { it.id.removePrefix("c").toIntOrNull() }.maxOrNull() ?: 0) + 1
        val newName = stringResource(Res.string.category_n, next)
        Pill(stringResource(Res.string.add_category), Modifier.fillMaxWidth(), leadingIcon = ChronoIcons.Plus) {
            onChange(sheet.copy(categories = sheet.categories + SheetCategory("c$next", newName)))
        }
    }
    SwitchRow(stringResource(Res.string.lowest_total_wins), stringResource(Res.string.lowest_total_note), sheet.lowestWins) {
        onChange(sheet.copy(lowestWins = it))
    }
    Note(stringResource(Res.string.sheet_edit_note))
}
