package io.github.rya112.jeeves.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.rya112.jeeves.R

/** The brand colour, the same in both themes. */
val Brand = Color(0xFF8E1F45)

private val Light =
    lightColorScheme(
        primary = Brand,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFF3D3DD),
        onPrimaryContainer = Color(0xFF1B1620),
        // The chosen option of a group.
        secondaryContainer = Color(0xFFF3D3DD),
        onSecondaryContainer = Color(0xFF1B1620),
        background = Color.White,
        onBackground = Color(0xFF1B1620),
        surface = Color.White,
        onSurface = Color(0xFF1B1620),
        onSurfaceVariant = Color(0xFF665D6B),
        surfaceContainer = Color(0xFFF5F2F5),
        // What there is to do now.
        tertiaryContainer = Color(0xFFFBEDF1),
        onTertiaryContainer = Color(0xFF1B1620),
        // The bar with the tabs.
        inverseSurface = Color(0xFF1B1620),
        inverseOnSurface = Color.White,
        outline = Color(0xFF665D6B),
        outlineVariant = Color(0xFFE4DEE5),
        error = Color(0xFFB3261E),
    )

private val Dark =
    darkColorScheme(
        primary = Color(0xFFF29AB5),
        onPrimary = Color(0xFF2B0A17),
        primaryContainer = Color(0xFF5D1A32),
        onPrimaryContainer = Color(0xFFF6F1F6),
        // The chosen option of a group.
        secondaryContainer = Color(0xFF5D1A32),
        onSecondaryContainer = Color(0xFFF6F1F6),
        background = Color(0xFF161218),
        onBackground = Color(0xFFF6F1F6),
        surface = Color(0xFF161218),
        onSurface = Color(0xFFF6F1F6),
        onSurfaceVariant = Color(0xFFB3A8B8),
        surfaceContainer = Color(0xFF241D28),
        tertiaryContainer = Color(0xFF2E1C25),
        onTertiaryContainer = Color(0xFFF6F1F6),
        inverseSurface = Color(0xFF2F2734),
        inverseOnSurface = Color(0xFFF6F1F6),
        outline = Color(0xFFB3A8B8),
        outlineVariant = Color(0xFF38303D),
        error = Color(0xFFFFB4AB),
    )

/** Inside the app: nothing is fetched. Licence in assets/licenses. */
@OptIn(ExperimentalTextApi::class)
private val Hanken =
    FontFamily(
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
            Font(R.font.hanken_grotesk, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
        },
    )

object Type {
    val body = TextStyle(fontFamily = Hanken, fontSize = 16.sp, lineHeight = 1.4.em)
    val lead = body.copy(fontSize = 17.sp)
    val hint = body.copy(fontSize = 15.sp)
    val small = body.copy(fontSize = 14.sp)
    val label = body.copy(fontSize = 13.sp)
    val strong = body.copy(fontWeight = FontWeight.SemiBold)
    val title = body.copy(fontSize = 34.sp, lineHeight = 1.1.em, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em)
    val amount = title.copy(fontSize = 44.sp, letterSpacing = (-0.03).em)
    val section = body.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold)
    val focus = body.copy(fontSize = 23.sp, lineHeight = 1.2.em, fontWeight = FontWeight.Bold)
}

val CardShape = RoundedCornerShape(20.dp)

@Composable
fun JeevesTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) Dark else Light
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(
            LocalTextStyle provides Type.body,
            LocalContentColor provides colors.onBackground,
            content = content,
        )
    }
}
