package io.github.rya112.jeeves.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Line icons on a 24 by 24 grid; the colour comes from where they are used. */
object Icons {
    val Today =
        icon("M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6 7 7M17 17l1.4 1.4M5.6 18.4 7 17M17 7l1.4-1.4")
    val Close = icon("M6 6l12 12M18 6L6 18")
    val Erase = icon("M9 6h11v12H9l-6-6zM12.5 9.5l5 5M17.5 9.5l-5 5")
    val Add = icon("M12 5v14M5 12h14")
    val Finances = icon("M4 7h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h11M16 13h.01")
    val Lock = icon("M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3")
    val Shown = icon("M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6-10-6-10-6M12 9.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5")
    val Hidden = icon("M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6-10-6-10-6M4 4l16 16")
    val Settings = icon("M4 7h9M17 7h3M4 17h3M11 17h9M15 5a2 2 0 1 0 0 4 2 2 0 0 0 0-4M9 15a2 2 0 1 0 0 4 2 2 0 0 0 0-4")
    val Account = icon("M12 4a4 4 0 1 0 0 8 4 4 0 0 0 0-8M4 20c.5-3.5 4-5 8-5s7.5 1.5 8 5")
    val Next = icon("M9 6l6 6-6 6")
    val Previous = icon("M15 6l-6 6 6 6")
    val Refresh = icon("M20 11a8 8 0 1 0-2 6M20 5v6h-6")
    val Calendar = icon("M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2M4 10h16M8 3v4M16 3v4")
    val Bell = icon("M6 16v-5a6 6 0 0 1 12 0v5l2 2H4zM10 21h4")

    private fun icon(path: String): ImageVector =
        ImageVector
            .Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()
}
