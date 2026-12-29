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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.rya112.jeeves.core.SentencePart
import io.github.rya112.jeeves.core.centsWithKey
import kotlinx.coroutines.launch

/** Below this height there is no room for the keypad and the rest at once: everything scrolls. */
private val ROOM_FOR_KEYPAD = 480.dp

private val KEYS = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", ERASE))
private const val ERASE = "⌫"

/**
 * A form that takes the place of the tabs. It scrolls by itself, so that the controls, with the button to
 * save, stay in sight.
 */
@Composable
fun PinnedForm(
    title: String,
    close: () -> Unit,
    controls: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bottom: @Composable () -> Unit = {
        Column(
            Modifier.widthIn(max = 640.dp).padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = controls,
        )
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
                    content()
                }
                if (!pinned) bottom()
            }
            if (pinned) bottom()
        }
    }
}

/** A sentence that is filled in, with the amount typed on the app's own keypad. */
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
    PinnedForm(
        title,
        close,
        controls = {
            if (problem != null) Problem(problem)
            if (!typing) Keypad(cents, changeCents)
            PrimaryButton(saveLabel, enabled = canSave, onClick = save)
        },
    ) {
        Sentence(sentence)
        content()
    }
}

/** What there is to choose or type for one field, over the form. `content` gets how to close it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldSheet(
    title: String,
    close: () -> Unit,
    content: @Composable ColumnScope.(hide: () -> Unit) -> Unit,
) {
    val state = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = state,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionTitle(title)
            content { scope.launch { state.hide() }.invokeOnCompletion { if (!state.isVisible) close() } }
        }
    }
}

/** One field of a form: what it is, what it has now, and one tap to change it. */
@Composable
fun FieldRow(
    label: String,
    /** `null` while it is missing. */
    value: String?,
    change: () -> Unit,
) = ListRow(Modifier.clickable(onClickLabel = "Mudar", role = Role.Button, onClick = change)) {
    Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
    val color = if (value == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground
    Text(value ?: "Preencher", Modifier.weight(1f), color = color, textAlign = TextAlign.End, style = Type.strong)
    Icon(Icons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
fun Keypad(
    cents: Long,
    change: (Long) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    for (keys in KEYS) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (key in keys) {
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable(role = Role.Button) { change(if (key == ERASE) cents / 10 else centsWithKey(cents, key)) },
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
