package io.github.rya112.jeeves.core

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.Instant
import java.time.LocalDateTime

// What the app stores on the device, as JSON, besides the money records. Everything here can be rebuilt: the real data
// lives in Google. When reading, whatever makes no sense is left out.

/** The last read; its existence means Google is linked. */
data class StoredGoogle(
    val data: GoogleData = GoogleData(),
    /** When a read last succeeded, or `null` if there was none yet. */
    val readAt: Instant? = null,
    /** Google asked for the account to be linked again. */
    val needsReconnect: Boolean = false,
) {
    fun toJson(): String =
        buildJsonObject {
            put("readAt", readAt?.toEpochMilli())
            put("needsReconnect", needsReconnect)
            put("eventsUntil", data.eventsUntil?.toString())
            putJsonArray("tasks") {
                for (t in data.tasks) {
                    addJsonObject {
                        put("id", t.id)
                        put("title", t.title)
                        put("due", t.due?.toString())
                    }
                }
            }
            putJsonArray("calendars") {
                for (c in data.calendars) {
                    addJsonObject {
                        put("id", c.id)
                        put("name", c.name)
                        put("color", c.color)
                        put("selected", c.selected)
                    }
                }
            }
            putJsonArray("events") {
                for (e in data.events) {
                    addJsonObject {
                        put("id", e.id)
                        put("title", e.title)
                        put("start", e.start.toEpochMilli())
                        put("end", e.end.toEpochMilli())
                        put("allDay", e.allDay)
                        put("calendarId", e.calendarId)
                    }
                }
            }
        }.toString()

    companion object {
        /** `null` if there is nothing usable: the same as not linked. */
        fun fromJson(text: String): StoredGoogle? {
            val stored = parseStoredObject(text) ?: return null
            return StoredGoogle(
                data =
                    GoogleData(
                        tasks = stored.objects("tasks").mapNotNull(::parseStoredTask),
                        calendars = stored.objects("calendars").mapNotNull(::parseStoredCalendar),
                        events = stored.objects("events").mapNotNull(::parseStoredEvent),
                        eventsUntil = stored.date("eventsUntil"),
                    ),
                readAt = stored.number("readAt")?.let(Instant::ofEpochMilli),
                needsReconnect = stored.isTrue("needsReconnect"),
            )
        }
    }
}

/** How the Finances tab shows. */
data class FinanceSettings(
    /** Asks to confirm who it is, and keeps the tab out of screenshots. */
    val protect: Boolean = true,
    val hideAmounts: Boolean = false,
)

/** The app's settings, when the last backup was, and the next reminder. */
data class Settings(
    val reminders: ReminderSettings = ReminderSettings(),
    val calendars: CalendarChoices = emptyMap(),
    val finances: FinanceSettings = FinanceSettings(),
    val backup: BackupRecord = BackupRecord(),
    /** The reminder the alarm is set for, until it goes off. */
    val scheduled: LocalDateTime? = null,
) {
    fun toJson(): String =
        buildJsonObject {
            putJsonObject("reminders") {
                put("enabled", reminders.enabled)
                putOrNull("morning", reminders.morning)
                putOrNull("evening", reminders.evening)
                reminders.vacation?.let {
                    putJsonObject("vacation") {
                        put("from", it.from.toString())
                        put("to", it.to.toString())
                    }
                }
            }
            putJsonObject("calendars") {
                for ((id, visible) in calendars) put(id, visible)
            }
            putJsonObject("finances") {
                put("protect", finances.protect)
                put("hideAmounts", finances.hideAmounts)
            }
            putJsonObject("backup") {
                putOrNull("last", backup.last)
                putOrNull("changedSince", backup.changedSince)
            }
            putOrNull("scheduled", scheduled)
        }.toString()

    companion object {
        fun fromJson(text: String): Settings {
            val stored = parseStoredObject(text) ?: return Settings()
            val choices = stored["calendars"].asObject()
            return Settings(
                reminders = parseReminderSettings(stored["reminders"].asObject()),
                calendars = choices.keys.mapNotNull { id -> choices.flag(id)?.let { id to it } }.toMap(),
                // Protected unless the file clearly says otherwise.
                finances = stored["finances"].asObject().let { FinanceSettings(it.flag("protect") ?: true, it.isTrue("hideAmounts")) },
                backup = stored["backup"].asObject().let { BackupRecord(it.date("last"), it.date("changedSince")) },
                scheduled = parseOrNull(stored.text("scheduled"), LocalDateTime::parse),
            )
        }
    }
}

private fun JsonObjectBuilder.putOrNull(
    key: String,
    value: Any?,
) {
    put(key, if (value == null) JsonNull else JsonPrimitive(value.toString()))
}
