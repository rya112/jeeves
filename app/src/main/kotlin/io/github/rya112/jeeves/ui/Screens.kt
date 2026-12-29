package io.github.rya112.jeeves.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.core.EntryKind
import java.time.YearMonth
import java.util.UUID

enum class Screen {
    TODAY,
    FINANCES,
    ENTRY,
    RECURRING,
    RECURRING_ITEM,
    LIMIT,
    IMPORT,
    BACKUP,
    SETTINGS,
    GOOGLE,
    REMINDERS,
}

private enum class Tab(
    val screen: Screen,
    val label: String,
    val icon: ImageVector,
) {
    TODAY(Screen.TODAY, "Dia", Icons.Today),
    FINANCES(Screen.FINANCES, "Finanças", Icons.Finances),
    SETTINGS(Screen.SETTINGS, "Ajustes", Icons.Settings),
}

/** The tab each screen belongs to. */
private fun tabOf(screen: Screen): Tab =
    when (screen) {
        Screen.TODAY -> Tab.TODAY
        Screen.FINANCES, Screen.ENTRY, Screen.RECURRING, Screen.RECURRING_ITEM, Screen.LIMIT, Screen.IMPORT, Screen.BACKUP -> Tab.FINANCES
        Screen.SETTINGS, Screen.GOOGLE, Screen.REMINDERS -> Tab.SETTINGS
    }

@Composable
fun JeevesScreens(
    model: AppModel,
    link: () -> Unit,
) = JeevesTheme {
    var screen by rememberSaveable { mutableStateOf(Screen.TODAY) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(model.now)) }
    // The entry, the bill or income, or the category of the limit, being added or changed.
    var openId by rememberSaveable { mutableStateOf("") }
    var newKind by rememberSaveable { mutableStateOf(EntryKind.EXPENSE) }
    var planTab by rememberSaveable { mutableStateOf(PlanTab.BILLS) }
    // What was typed survives the lock: leaving to look something up must not lose it.
    val drafts = rememberSaveableStateHolder()
    val go = { to: Screen ->
        if (to != Screen.ENTRY && to != Screen.RECURRING_ITEM && to != Screen.LIMIT) drafts.removeState(openId)
        screen = to
    }
    val open = { to: Screen, id: String ->
        openId = id
        go(to)
    }
    val confirm =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            model.lock.answer(it.resultCode == Activity.RESULT_OK)
        }
    // Runs the action after Android confirms who it is, or right away if there is nothing to confirm.
    val ask = { action: () -> Unit ->
        val request = model.lock.request(action)
        if (request == null) action() else confirm.launch(request)
    }
    val chooseBackup = rememberBackupPickers(model)
    val chooseStatement = rememberStatementPicker(model)
    val finances = tabOf(screen) == Tab.FINANCES
    val locked = finances && model.lock.closed
    HideFromCaptures(finances && model.settings.finances.protect)
    BackHandler(enabled = screen != Screen.TODAY) {
        val parent = if (screen == Screen.RECURRING_ITEM || screen == Screen.LIMIT) Screen.RECURRING else tabOf(screen).screen
        go(if (screen == parent) Screen.TODAY else parent)
    }
    // Whoever only uses the bills also has a day to see.
    val welcome = screen == Screen.TODAY && model.google == null && model.finances.recurring.none { it.kind == EntryKind.EXPENSE }
    StatusBarOver(dark = welcome)

    // They have their own scroll and, in the place of the tabs, the keypad.
    val entering = (screen == Screen.ENTRY || screen == Screen.RECURRING_ITEM || screen == Screen.LIMIT) && !locked
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        // Behind the clock and the battery, so that what scrolls does not mix with them.
        Spacer(
            Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(if (welcome) Brand else MaterialTheme.colorScheme.background),
        )
        // Each screen has its own scroll position.
        key(screen, welcome, locked) {
            Column(
                Modifier.weight(1f).fillMaxWidth().then(if (entering) Modifier else Modifier.verticalScroll(rememberScrollState())),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (locked) {
                    Page { LockScreen { ask {} } }
                    return@Column
                }
                when (screen) {
                    Screen.TODAY -> {
                        if (welcome) {
                            WelcomeScreen(model, link)
                        } else {
                            Page {
                                TodayScreen(model, link, go) { since ->
                                    month = since
                                    go(Screen.FINANCES)
                                }
                            }
                        }
                    }

                    Screen.FINANCES -> {
                        Page {
                            FinancesScreen(
                                model,
                                month,
                                showMonth = { month = it },
                                edit = { open(Screen.ENTRY, it.id) },
                                openRecurring = { go(Screen.RECURRING) },
                                openImport = { go(Screen.IMPORT) },
                                openBackup = { go(Screen.BACKUP) },
                            )
                        }
                    }

                    Screen.ENTRY -> {
                        drafts.SaveableStateProvider(openId) {
                            EntryScreen(model, openId) { day ->
                                if (day != null) month = YearMonth.from(day)
                                go(Screen.FINANCES)
                            }
                        }
                    }

                    Screen.RECURRING -> {
                        Page {
                            RecurringScreen(
                                model,
                                planTab,
                                showTab = { planTab = it },
                                add = { kind ->
                                    newKind = kind
                                    open(Screen.RECURRING_ITEM, UUID.randomUUID().toString())
                                },
                                edit = { open(Screen.RECURRING_ITEM, it.id) },
                                editLimit = { open(Screen.LIMIT, it.id) },
                                close = { go(Screen.FINANCES) },
                            )
                        }
                    }

                    Screen.RECURRING_ITEM -> {
                        drafts.SaveableStateProvider(openId) {
                            RecurringItemScreen(model, openId, newKind, close = { go(Screen.RECURRING) })
                        }
                    }

                    Screen.LIMIT -> {
                        drafts.SaveableStateProvider(openId) {
                            LimitScreen(model, openId, close = { go(Screen.RECURRING) })
                        }
                    }

                    Screen.IMPORT -> {
                        Page { ImportScreen(model, chooseStatement, close = { go(Screen.FINANCES) }) }
                    }

                    Screen.BACKUP -> {
                        Page { BackupScreen(model, ask, chooseBackup, close = { go(Screen.FINANCES) }) }
                    }

                    Screen.SETTINGS -> {
                        Page { SettingsScreen(model, ask, go) }
                    }

                    Screen.GOOGLE -> {
                        Page { GoogleScreen(model, link, go) }
                    }

                    Screen.REMINDERS -> {
                        Page { RemindersScreen(model, go) }
                    }
                }
            }
        }
        // The keyboard needs the room.
        if (!typing && !entering) {
            // Damaged data is solved in Finances first: from the other screens, the button leads there.
            val addEnabled = screen != Screen.ENTRY && !(finances && model.financesRefused)
            TabBar(tabOf(screen), go, addEnabled) {
                if (model.financesRefused) go(Screen.FINANCES) else open(Screen.ENTRY, UUID.randomUUID().toString())
            }
        }
    }
}

/** The clock and the battery are drawn over the app: light over the welcome banner. */
@Composable
private fun StatusBarOver(dark: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val lightTheme = !isSystemInDarkTheme()
    LaunchedEffect(dark, lightTheme) {
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !dark && lightTheme
    }
}

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) =
    Column(
        Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        content = content,
    )

@Composable
fun BackToSettings(go: (Screen) -> Unit) = LinkText("← Ajustes", color = MaterialTheme.colorScheme.onSurfaceVariant) { go(Screen.SETTINGS) }

/** The tabs and, beside them, the entry to add from any screen. */
@Composable
private fun TabBar(
    current: Tab,
    go: (Screen) -> Unit,
    addEnabled: Boolean,
    add: () -> Unit,
) = Row(
    Modifier
        .windowInsetsPadding(
            WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
        ).fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
) {
    Row(
        Modifier
            .weight(1f, fill = false)
            .widthIn(max = 480.dp)
            .background(MaterialTheme.colorScheme.inverseSurface, CircleShape)
            .padding(4.dp)
            .selectableGroup(),
    ) {
        for (tab in Tab.entries) TabItem(tab, tab == current, Modifier.weight(1f)) { go(tab.screen) }
    }
    FilledIconButton(add, Modifier.size(64.dp), enabled = addEnabled) {
        Icon(Icons.Add, "Novo lançamento", Modifier.size(28.dp))
    }
}

@Composable
private fun TabItem(
    tab: Tab,
    selected: Boolean,
    modifier: Modifier,
    open: () -> Unit,
) {
    val color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = if (selected) 1f else 0.75f)
    Column(
        modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = if (selected) 0.16f else 0f))
            .selectable(selected, role = Role.Tab, onClick = open)
            .heightIn(min = 56.dp)
            .padding(horizontal = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(tab.icon, contentDescription = null, tint = color)
        Text(
            tab.label,
            color = color,
            // With large text, smaller rather than cut.
            autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = Type.label.fontSize, stepSize = 0.5.sp),
            maxLines = 1,
            style = Type.label.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
        )
    }
}
