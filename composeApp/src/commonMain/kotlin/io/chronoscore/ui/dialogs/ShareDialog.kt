package io.chronoscore.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.Outcome
import io.chronoscore.engine.resultText
import io.chronoscore.engine.standings
import io.chronoscore.model.GameSession
import io.chronoscore.ui.FileBridge
import io.chronoscore.ui.ShareMode
import io.chronoscore.ui.formatDateTime
import io.chronoscore.ui.formatDuration
import io.chronoscore.ui.formatScore
import io.chronoscore.ui.isoDate
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.ui.theme.parseHex
import io.chronoscore.ui.toPng
import kotlinx.coroutines.launch

/**
 * Share the result (or the standings so far) as a picture or as text. Nothing leaves the
 * device unless the user picks where it goes: the share sheet on a phone, the clipboard or
 * a file on a computer.
 */
@Composable
fun ShareDialog(session: GameSession, outcome: Outcome, now: Long, files: FileBridge, onDismiss: () -> Unit) {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var notice by remember { mutableStateOf<String?>(null) }
    val duration = session.timing.liveMatchMillis(now).takeIf { session.options.usesClock && it > 0 }?.let(::formatDuration)
    val date = formatDateTime(session.timestamp)
    val mode = files.shareMode

    DialogFrame(if (outcome.finished) "Share result" else "Share standings", onDismiss, maxWidth = 440.dp) {
        // The card is drawn into a layer too, so "Share image" sends exactly what is on screen.
        Box(
            Modifier.fillMaxWidth().drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            },
        ) { ResultCard(session, outcome, date, duration) }

        val desktop = mode == ShareMode.DESKTOP
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(
                if (desktop) "Save image" else "Share image", Modifier.weight(1f), style = PillStyle.PRIMARY,
                leadingIcon = ChronoIcons.Share, enabled = mode != null,
            ) {
                scope.launch {
                    val png = layer.toImageBitmap().toPng()
                    val name = "chronoscore-${isoDate(session.timestamp)}.png"
                    files.shareImage(name, png) { ok -> notice = if (desktop) if (ok) "Image saved." else "Image not saved." else null }
                }
            }
            Pill(if (desktop) "Copy text" else "Share text", Modifier.weight(1f), enabled = mode != null) {
                files.shareText(session.resultText(date, duration, outcome)) { ok ->
                    notice = if (desktop) if (ok) "Copied. Paste it into any message." else "Couldn't copy." else null
                }
            }
        }
        notice?.let { Note(it) }
        if (mode == null) Note("Sharing isn't available here.")
    }
}

/** The picture that gets shared: game, date, the ranking, rounds and time. */
@Composable
internal fun ResultCard(session: GameSession, outcome: Outcome, date: String, duration: String?) {
    val c = ChronoTheme.colors
    val shape = RoundedCornerShape(12.dp)
    val standings = session.standings(outcome)
    Column(
        Modifier.fillMaxWidth().background(c.background).padding(4.dp).background(c.surface, shape)
            .border(1.dp, c.outline, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                session.title.uppercase(), style = ChronoTheme.type.label.copy(fontSize = 12.sp, letterSpacing = 1.sp),
                color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val headline = when {
                !outcome.finished -> "Standings so far"
                outcome.winners.isEmpty() -> "Draw"
                else -> outcome.winners.mapNotNull(session::player).joinToString(" & ") { it.name } +
                    if (outcome.winners.size > 1) " tie" else " wins"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (outcome.finished && outcome.winners.isNotEmpty()) {
                    Icon(ChronoIcons.Trophy, null, Modifier.size(22.dp), tint = c.text)
                    Spacer(Modifier.width(8.dp))
                }
                Text(headline, style = ChronoTheme.type.body.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold), color = c.text)
            }
            Text(date, style = ChronoTheme.type.body.copy(fontSize = 13.sp), color = c.muted)
        }
        standings.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${s.place}", style = ChronoTheme.type.counter.copy(fontSize = 15.sp), color = c.muted,
                    modifier = Modifier.widthIn(min = 18.dp),
                )
                Box(Modifier.size(width = 4.dp, height = 28.dp).background(parseHex(s.player.colorHex)))
                Column(Modifier.weight(1f)) {
                    Text(
                        s.player.name, style = ChronoTheme.type.body.copy(fontWeight = if (s.winner) FontWeight.Bold else FontWeight.Normal),
                        color = if (s.out) c.muted else c.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (s.player.isTeam) {
                        Text(
                            s.player.members.joinToString(" · ") { it.name }, style = ChronoTheme.type.body.copy(fontSize = 12.sp),
                            color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (s.out) Text("OUT", style = ChronoTheme.type.label.copy(fontSize = 10.sp), color = c.muted)
                Text(formatScore(s.player.primaryScore), style = ChronoTheme.type.counter.copy(fontSize = 22.sp), color = c.text)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            val played = listOfNotNull(if (session.options.darts == null) "Round ${session.round}" else null, duration)
            Text(played.joinToString(" · "), style = ChronoTheme.type.body.copy(fontSize = 12.sp), color = c.muted, modifier = Modifier.weight(1f))
            Text("CHRONOSCORE", style = ChronoTheme.type.label.copy(fontSize = 10.sp, letterSpacing = 1.5.sp), color = c.muted)
        }
        Spacer(Modifier.height(0.dp))
    }
}
