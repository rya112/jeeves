package io.github.rya112.jeeves.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rya112.jeeves.R

enum class StopTime {
    OVER,
    NOW,
    AHEAD,
}

/** One point of a line in time: what is at its left, the mark on it and what it says. */
class Stop(
    val label: String,
    val time: StopTime,
    /** In the place of the usual one: the butler now, a dot at the other times. */
    val mark: (@Composable () -> Unit)? = null,
    val content: @Composable () -> Unit,
)

/** The day or the month as a line, with the butler at the current time: grey on the side that is over. */
@Composable
fun Line(stops: List<Stop>) =
    Column {
        // Grows with the text, so that the labels fit.
        val labelWidth = with(LocalDensity.current) { 50.sp.toDp() }
        val over = MaterialTheme.colorScheme.outlineVariant
        val ahead = MaterialTheme.colorScheme.primary

        fun colorBetween(
            a: Stop,
            b: Stop,
        ) = if (a.time == StopTime.OVER || b.time == StopTime.OVER) over else ahead

        for ((i, stop) in stops.withIndex()) {
            val above = stops.getOrNull(i - 1)?.let { colorBetween(it, stop) }
            val below = stops.getOrNull(i + 1)?.let { colorBetween(stop, it) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .drawBehind {
                        val x = (labelWidth + MARK_WIDTH / 2).toPx()
                        val width = 3.dp.toPx()
                        if (above != null) drawLine(above, Offset(x, 0f), Offset(x, center.y), width)
                        if (below != null) drawLine(below, Offset(x, center.y), Offset(x, size.height), width)
                    }
                    // What can be tapped inside is still read on its own.
                    .semantics(mergeDescendants = stop.time != StopTime.NOW) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val color = if (stop.time == StopTime.NOW) ahead else MaterialTheme.colorScheme.onSurfaceVariant
                Text(
                    stop.label,
                    Modifier.width(labelWidth),
                    color = color,
                    maxLines = 1,
                    style = Type.small.copy(fontWeight = FontWeight.Bold),
                )
                Box(Modifier.width(MARK_WIDTH), contentAlignment = Alignment.Center) {
                    when {
                        stop.mark != null -> stop.mark()
                        stop.time == StopTime.NOW -> Butler()
                        else -> Dot(stop.time == StopTime.OVER)
                    }
                }
                Box(Modifier.weight(1f).padding(start = 8.dp, top = 6.dp, bottom = 6.dp)) { stop.content() }
            }
        }
    }

private val MARK_WIDTH = 44.dp

@Composable
private fun Dot(over: Boolean) {
    val color = if (over) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary
    val inside = if (over) color else MaterialTheme.colorScheme.background
    Box(Modifier.size(14.dp).background(inside, CircleShape).border(3.dp, color, CircleShape))
}

@Composable
private fun Butler() =
    Image(
        painterResource(R.drawable.logo),
        contentDescription = null,
        Modifier
            .size(MARK_WIDTH)
            .clip(CircleShape)
            .background(Brand)
            .padding(3.dp),
    )
