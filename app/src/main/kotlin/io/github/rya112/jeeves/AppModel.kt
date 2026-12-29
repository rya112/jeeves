package io.github.rya112.jeeves

import android.app.Activity
import android.content.Context
import android.content.IntentSender
import androidx.activity.result.ActivityResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.rya112.jeeves.core.Backup
import io.github.rya112.jeeves.core.BackupRecord
import io.github.rya112.jeeves.core.Entry
import io.github.rya112.jeeves.core.FailureReason
import io.github.rya112.jeeves.core.FinanceError
import io.github.rya112.jeeves.core.FinanceProblem
import io.github.rya112.jeeves.core.FinanceSettings
import io.github.rya112.jeeves.core.Finances
import io.github.rya112.jeeves.core.GoogleError
import io.github.rya112.jeeves.core.PreviewLine
import io.github.rya112.jeeves.core.Recurring
import io.github.rya112.jeeves.core.Reminder
import io.github.rya112.jeeves.core.ReminderKind
import io.github.rya112.jeeves.core.ReminderSettings
import io.github.rya112.jeeves.core.ReminderTime
import io.github.rya112.jeeves.core.Settings
import io.github.rya112.jeeves.core.StoredFinances
import io.github.rya112.jeeves.core.StoredGoogle
import io.github.rya112.jeeves.core.composeReminder
import io.github.rya112.jeeves.core.reminderTimes
import io.github.rya112.jeeves.core.reminderToSchedule
import io.github.rya112.jeeves.core.settle
import io.github.rya112.jeeves.core.withImport
import io.github.rya112.jeeves.core.withLimit
import io.github.rya112.jeeves.core.withoutLastImport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** What the screens show and what they can do. Lives as long as the app; used on the main thread. */
class AppModel(
    private val context: Context,
    private val store: Store,
    private val client: GoogleClient,
) {
    private val scope = MainScope()

    /** The last read; `null` if Google is not linked. */
    var google by mutableStateOf(store.google())
        private set
    var settings by mutableStateOf(store.settings())
        private set

    /** The device's clock, by the minute. */
    var now by mutableStateOf(currentMinute())
        private set

    /** Reading from Google. */
    var loading by mutableStateOf(false)
        private set

    /** Linking or unlinking. */
    var linking by mutableStateOf(false)
        private set

    /** Why the last read failed. */
    var readError by mutableStateOf<GoogleError?>(null)
        private set

    /** Why the last attempt to link failed. */
    var linkError by mutableStateOf<GoogleError?>(null)
        private set

    /** After unlinking: whether Google confirmed that the access was removed. */
    var accessRemoved by mutableStateOf<Boolean?>(null)
        private set

    /** The money records that are stored; one that could not be saved is not here. */
    var finances by mutableStateOf(Finances())
        private set

    /** Why the money records could not be read, or why the last change was not saved. */
    var financeProblem by mutableStateOf<FinanceProblem?>(null)
        private set

    /** The stored file must stay as it is: nothing can be added, only restored or deleted. */
    var financesRefused by mutableStateOf(false)
        private set

    val lock = FinanceLock(context) { settings.finances.protect }

    val imports = ImportModel(context.contentResolver, scope)

    val backups =
        BackupModel(context.contentResolver, scope) { created -> change(settings.copy(backup = BackupRecord(last = created))) }

    private var readAgain = false
    private var reading: Job? = null
    private var lastWentOff: LocalDateTime? = null
    private var googleScreen: CompletableDeferred<ActivityResult>? = null

    init {
        loadFinances()
    }

    fun loadFinances() {
        val stored = store.finances.load()
        finances = (stored as? StoredFinances.Loaded)?.finances ?: Finances()
        financeProblem = (stored as? StoredFinances.Refused)?.problem
        financesRefused = stored is StoredFinances.Refused
    }

    private fun currentMinute(): LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)

    /** "In 25 minutes" follows the clock; when the day turns, reads again. */
    fun tick() {
        val previous = now
        now = currentMinute()
        if (now.toLocalDate() != previous.toLocalDate()) refresh()
    }

    /** Shows what is stored and reads from Google. One read at a time; requests in between become one more. */
    fun refresh() {
        now = currentMinute()
        scheduleReminder()
        if (loading) {
            readAgain = true
            return
        }
        loading = true
        reading =
            scope.launch {
                try {
                    do {
                        readAgain = false
                        read()
                    } while (readAgain)
                } finally {
                    loading = false
                }
            }
    }

    /** On failure, the previous copy stays. */
    private suspend fun read() {
        if (google == null) return
        val day = LocalDateTime.now().toLocalDate()
        val choices = settings.calendars
        try {
            val data = onNetwork { client.read(day, choices) }
            // Unlinked while reading: does not bring the deleted copy back.
            if (google != null) keep(StoredGoogle(data, Instant.now()))
            readError = null
        } catch (e: GoogleError) {
            readError = e
            if (e.reason == FailureReason.RECONNECT) google?.let { keep(it.copy(needsReconnect = true)) }
        }
    }

    private suspend fun <T> onNetwork(action: () -> T): T = withContext(Dispatchers.IO) { action() }

    private fun keep(stored: StoredGoogle) {
        google = stored
        write { store.save(stored) }
        scheduleReminder()
    }

    /** With the phone's storage full, the app keeps working with what is in memory. */
    private fun write(action: () -> Unit) {
        try {
            action()
        } catch (_: IOException) {
            // The previous file stays; the next read tries again.
        }
    }

    /** Links the account; `open` shows Google's screen, which answers through [onGoogleScreenResult]. */
    fun link(
        activity: Activity,
        open: (IntentSender) -> Unit,
    ) {
        if (linking) return
        linking = true
        linkError = null
        accessRemoved = null
        scope.launch {
            try {
                onNetwork { client.connect(activity) }?.let { screen ->
                    val answer = CompletableDeferred<ActivityResult>().also { googleScreen = it }
                    open(screen)
                    val result = answer.await()
                    onNetwork { client.finishConnect(result) }
                }
                keep((google ?: StoredGoogle()).copy(needsReconnect = false))
                refresh()
            } catch (e: GoogleError) {
                linkError = e
            } finally {
                googleScreen = null
                linking = false
            }
        }
    }

    fun onGoogleScreenResult(result: ActivityResult) {
        // Android may have closed the app while Google's screen was open: the person taps again.
        googleScreen?.complete(result)
    }

    /** Deletes the copy on the phone, with the calendar choices, and removes the access from the account. */
    fun unlink() {
        google = null
        readError = null
        store.deleteGoogle()
        change(settings.copy(calendars = emptyMap()))
        linking = true
        scope.launch {
            accessRemoved = onNetwork { client.disconnect() }
            linking = false
        }
    }

    fun showCalendar(
        id: String,
        visible: Boolean,
    ) {
        change(settings.copy(calendars = settings.calendars + (id to visible)))
        // The events of a calendar that was off have not been read yet.
        refresh()
    }

    /** Adds or replaces; `false` if it was not saved, with the reason in [financeProblem]. */
    fun saveEntry(entry: Entry): Boolean = changeRecords { it.with(entry) }

    fun deleteEntry(id: String): Boolean = changeRecords { it.withoutEntry(id) }

    fun saveRecurring(item: Recurring): Boolean = changeRecords { it.with(item) }

    fun deleteRecurring(id: String): Boolean = changeRecords { it.withoutRecurring(id) }

    /** Makes entries of the chosen movements of a statement. */
    fun importLines(
        preview: List<PreviewLine>,
        chosen: Set<String>,
    ): Boolean = changeRecords { it.withImport(preview, chosen, LocalDate.now()) }

    fun undoImport(): Boolean = changeRecords { it.withoutLastImport() }

    /** From this month on; `null` removes it. */
    fun saveLimit(
        category: String,
        cents: Long?,
    ): Boolean = changeRecords { it.withLimit(category, cents, YearMonth.now()) }

    /** Marks a bill as paid, or income as received, in that month; or takes that back. */
    fun settle(
        item: Recurring,
        month: YearMonth,
        settled: Boolean,
    ): Boolean =
        changeRecords {
            if (settled) it.settle(item, month, LocalDate.now()) else it.withoutEntry(item.entryId(month))
        }

    private fun changeRecords(changeIn: (Finances) -> Finances): Boolean =
        changeFinances {
            finances = store.finances.update(changeIn)
            change(settings.copy(backup = settings.backup.changed(LocalDateTime.now().toLocalDate())))
        }

    /** Puts what is in the backup in the place of what is stored; `false` if it was not possible. */
    fun restore(backup: Backup): Boolean =
        changeFinances {
            store.finances.replace(backup.finances)
            finances = backup.finances
            change(settings.copy(backup = BackupRecord(last = backup.created)))
        }

    fun deleteFinances(): Boolean =
        changeFinances {
            store.finances.delete()
            finances = Finances()
            change(settings.copy(backup = BackupRecord()))
        }

    private fun changeFinances(action: () -> Unit): Boolean =
        try {
            action()
            financeProblem = null
            financesRefused = false
            true
        } catch (e: FinanceError) {
            financeProblem = e.problem
            if (e.problem == FinanceProblem.UNREADABLE || e.problem == FinanceProblem.NEWER_VERSION) financesRefused = true
            false
        }

    fun changeFinanceSettings(finances: FinanceSettings) = change(settings.copy(finances = finances))

    fun changeReminders(reminders: ReminderSettings) = change(settings.copy(reminders = reminders))

    private fun change(changed: Settings) {
        write { store.save(changed) }
        settings = changed
        scheduleReminder()
    }

    fun scheduleReminder() {
        val next =
            if (canNotify(context)) {
                reminderToSchedule(settings, google, finances, LocalDateTime.now(), ZoneId.systemDefault())
            } else {
                null
            }
        rememberScheduled(next?.at)
        setReminderAlarm(context, next)
    }

    private fun rememberScheduled(at: LocalDateTime?) {
        if (at == settings.scheduled) return
        settings = settings.copy(scheduled = at)
        write { store.save(settings) }
    }

    /**
     * The alarm of that time went off, so it is not late anymore. `false` if that reminder already went
     * out: setting a late alarm again can make it go off twice.
     */
    fun reminderWentOff(at: LocalDateTime): Boolean {
        val first = at != lastWentOff
        lastWentOff = at
        rememberScheduled(null)
        return first
    }

    /** `null` if there is none ahead. */
    fun nextReminder(): ReminderTime? = reminderTimesAfter(LocalDateTime.now()).firstOrNull()

    /** When the evening check-in may still go out today. */
    fun checkInToday(): LocalTime? =
        reminderTimesAfter(
            now,
        ).firstOrNull { it.kind == ReminderKind.EVENING && it.at.toLocalDate() == now.toLocalDate() }?.at?.toLocalTime()

    private fun reminderTimesAfter(time: LocalDateTime): List<ReminderTime> =
        reminderTimes(settings, google, finances, time, ZoneId.systemDefault())

    /**
     * Reads from Google for a reminder, with the app closed or open, and tells whether it worked in
     * time. A read that takes longer goes on, and is kept if Android lets it finish.
     */
    fun readWithin(
        limitMs: Long,
        done: (fresh: Boolean) -> Unit,
    ) {
        refresh()
        val current = reading
        scope.launch {
            val finished = withTimeoutOrNull(limitMs) { current?.join() } != null
            done(finished && readError == null)
        }
    }

    /** What to say at that time, with what is stored now: it may have changed while reading. */
    fun remindersAt(
        at: LocalDateTime,
        fresh: Boolean,
    ): List<Reminder> =
        reminderTimesAfter(at.minusNanos(1))
            .takeWhile { it.at == at }
            .mapNotNull { composeReminder(it, settings, google, finances, fresh, ZoneId.systemDefault()) }
}
