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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.PlayerStats
import io.chronoscore.engine.HeadToHead
import io.chronoscore.engine.computeStats
import io.chronoscore.engine.headToHead
import io.chronoscore.engine.records
import io.chronoscore.ui.formatDateTime
import io.chronoscore.model.GameSession
import io.chronoscore.model.Profile
import io.chronoscore.ui.formatDuration
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.ui.theme.parseHex
import kotlin.math.roundToInt

/**
 * Players & stats across saved matches, optionally for one game. Wins count matches with a
 * result (a win rule, or everyone else marked out). Saved players can be removed here.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsDialog(
    sessions: List<GameSession>,
    profiles: List<Profile>,
    onDeleteProfile: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ChronoTheme.colors
    var game by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    // Up to two players picked for head to head; the oldest pick drops out for a third.
    var picked by remember { mutableStateOf(listOf<String>()) }
    val games = sessions.mapNotNull { it.gameName }.distinctBy { it.lowercase() }
    val stats = computeStats(sessions, profiles, game)
    val inScope = sessions.count { game == null || it.gameName.equals(game, ignoreCase = true) }

    DialogFrame("Players & stats", onDismiss, maxWidth = 480.dp) {
        if (games.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("All games", selected = game == null) { game = null }
                games.forEach { g -> Pill(g, selected = game.equals(g, ignoreCase = true)) { game = g } }
            }
        }
        Note("$inScope ${if (inScope == 1) "match" else "matches"} · wins count matches with a result.")

        if (stats.isEmpty()) Note("No matches yet.")
        if (stats.size >= 2) Note("Tap two players to compare them head to head.")
        val pair = picked.filter { key -> stats.any { it.key == key } }
        if (pair.size == 2) {
            val (a, b) = pair.map { key -> stats.first { it.key == key } }
            HeadToHeadCard(a, b, headToHead(sessions, profiles, a.key, b.key, game))
        }
        Column {
            stats.forEachIndexed { i, s ->
                if (i > 0) Hairline()
                StatsRow(s, selected = s.key in pair) {
                    picked = if (s.key in picked) picked - s.key else (picked + s.key).takeLast(2)
                }
            }
        }

        val best = records(sessions, profiles, game, ::formatDuration)
        if (best.isNotEmpty()) {
            SectionLabel("Records")
            Column {
                best.forEachIndexed { i, r ->
                    if (i > 0) Hairline()
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.size(width = 3.dp, height = 28.dp).background(if (r.colorHex.isEmpty()) c.outline else parseHex(r.colorHex)))
                        Column(Modifier.weight(1f)) {
                            Text(r.title, style = ChronoTheme.type.body.copy(fontSize = 13.sp), color = c.muted)
                            Text(
                                r.holder + if (r.timestamp > 0) " · " + formatDateTime(r.timestamp) else "",
                                style = ChronoTheme.type.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(r.value, style = ChronoTheme.type.counter.copy(fontSize = 17.sp), color = c.text)
                    }
                }
            }
        }

        if (profiles.isNotEmpty()) {
            SectionLabel("Saved players")
            Note("Pick a saved player from a seat's editor so stats follow them between matches.")
            profiles.forEach { profile ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(width = 3.dp, height = 18.dp).background(parseHex(profile.colorHex)))
                    Text(profile.name, style = ChronoTheme.type.body, color = c.text, modifier = Modifier.weight(1f))
                    if (confirmDelete == profile.id) {
                        Pill("Remove", style = PillStyle.DESTRUCTIVE) {
                            onDeleteProfile(profile.id)
                            confirmDelete = null
                        }
                    } else {
                        IconTap(ChronoIcons.Trash, "Remove ${profile.name}", tint = c.muted) { confirmDelete = profile.id }
                    }
                }
            }
        }
    }
}

/** "Mara 5 · 3 Theo": wins against each other in the matches both played. */
@Composable
private fun HeadToHeadCard(a: PlayerStats, b: PlayerStats, h: HeadToHead) {
    val c = ChronoTheme.colors
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier.fillMaxWidth().background(c.raised, shape).border(1.dp, c.outline, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("HEAD TO HEAD", style = ChronoTheme.type.label.copy(fontSize = 10.sp), color = c.muted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(width = 3.dp, height = 22.dp).background(parseHex(a.colorHex)))
            Text(a.name, style = ChronoTheme.type.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("${h.firstWins}  –  ${h.secondWins}", style = ChronoTheme.type.counter.copy(fontSize = 20.sp), color = c.text)
            Text(b.name, style = ChronoTheme.type.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Box(Modifier.size(width = 3.dp, height = 22.dp).background(parseHex(b.colorHex)))
        }
        Text(
            when (h.decided) {
                0 -> "No match with a result that both played yet."
                1 -> "1 match together" + if (h.level > 0) " · no winner between them" else ""
                else -> "${h.decided} matches together" + if (h.level > 0) " · ${h.level} without a winner between them" else ""
            },
            style = ChronoTheme.type.body.copy(fontSize = 12.sp), color = c.muted,
        )
    }
}

@Composable
private fun StatsRow(s: PlayerStats, selected: Boolean, onClick: () -> Unit) {
    val c = ChronoTheme.colors
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClickLabel = if (selected) "Unpick ${s.name}" else "Pick ${s.name} for head to head", onClick = onClick)
            .then(if (selected) Modifier.background(c.raised) else Modifier)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(width = 3.dp, height = 32.dp).background(parseHex(s.colorHex)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    s.name, style = ChronoTheme.type.body.copy(fontWeight = FontWeight.Medium), color = c.text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                // Counted by seat name rather than a saved player.
                if (!s.isProfile) {
                    Text(
                        "Unsaved", style = ChronoTheme.type.label.copy(fontSize = 10.sp, letterSpacing = 0.5.sp), color = c.muted,
                        modifier = Modifier.border(1.dp, c.outline, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            val avg = (s.averageScore * 10).roundToInt() / 10.0
            val time = if (s.timeMillis >= 1_000) " · ${formatDuration(s.timeMillis)} on turns" else ""
            Text(
                "${s.played} played · avg $avg · best ${s.bestScore}$time",
                style = ChronoTheme.type.body.copy(fontSize = 13.sp), color = c.muted,
                maxLines = 2,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                "${s.wins}", style = ChronoTheme.type.counter.copy(fontSize = 20.sp), color = c.text,
                textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 40.dp),
            )
            Text(
                s.winRate?.let { "${(it * 100).roundToInt()}% wins" } ?: "wins",
                style = ChronoTheme.type.body.copy(fontSize = 12.sp), color = c.muted,
            )
        }
    }
}
