package io.github.rya112.jeeves.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.rya112.jeeves.core.SentencePart
import io.github.rya112.jeeves.core.centsWithKey
import io.github.rya112.jeeves.core.type

/** Below this height there is no room for the keypad and the rest at once: everything scrolls. */
private val ROOM_FOR_KEYPAD = 480.dp

private val KEYS = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", ERASE))
private const val ERASE = "⌫"

/**
 * A sentence that is filled in, with the amount typed on the app's own keypad. It scrolls by itself, so
 * that the keypad and the button to save stay in sight, and takes the place of the tabs.
 */
@Composable
fun KeypadForm(
    title: String,
    close: () -> Unit,
    sentence: List<SentencePart>,
    cents: Long,
    changeCents: (Long) -> Unit,
    problem: String?,
    /** Says what is missing while it cannot be saved. */
    saveLabel: String,
    canSave: Boolean,
    save: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    // The phone's keyboard, for texts, takes the place of the keypad.
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val controls: @Composable () -> Unit = {
        Column(
            Modifier.widthIn(max = 640.dp).padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (problem != null) Problem(problem)
            if (!typing) Keypad { key -> changeCents(if (key == ERASE) cents / 10 else centsWithKey(cents, key)) }
            PrimaryButton(saveLabel, enabled = canSave, onClick = save)
        }
    }
    // Clear of Android's own buttons, as there are no tabs below.
    val bars = WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(bars)) {
        val pinned = maxHeight >= ROOM_FOR_KEYPAD
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { SectionTitle(title) }
                        IconButton(onClick = close) { Icon(Icons.Close, "Fechar") }
                    }
                    Sentence(sentence)
                    content()
                }
                if (!pinned) controls()
            }
            if (pinned) controls()
        }
    }
}

/** What is being stored, in words; read aloud again as it changes. */
@Composable
private fun Sentence(parts: List<SentencePart>) {
    val color = MaterialTheme.colorScheme.primary
    Text(
        buildAnnotatedString {
            for (part in parts) if (part.chosen) withStyle(SpanStyle(color)) { append(part.text) } else append(part.text)
        },
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = Type.title.copy(fontSize = 30.sp, lineHeight = 1.25.em),
    )
}

/** Fills from the cents, so there is no comma to type. */
@Composable
private fun Keypad(press: (String) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (keys in KEYS) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (key in keys) {
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable(role = Role.Button) { press(key) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (key == ERASE) Icon(Icons.Erase, "Apagar o último número") else Text(key, style = Type.focus)
                    }
                }
            }
        }
    }

/** One option out of a few, all in sight. */
@Composable
fun <T> Choices(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) = FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    for (option in options) {
        FilterChip(
            selected = option == selected,
            onClick = { onSelect(option) },
            label = { Text(label(option), style = Type.hint) },
            shape = CircleShape,
            modifier = Modifier.semantics { role = Role.RadioButton },
        )
    }
}

@Composable
fun DeleteButton(
    question: String,
    consequence: String,
    action: String,
    label: String = "Apagar",
    wide: Boolean = true,
    delete: () -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    SecondaryButton(label, if (wide) Modifier.fillMaxWidth() else Modifier) { asking = true }
    if (asking) Confirm(question, consequence, action, { asking = false }, delete)
}
