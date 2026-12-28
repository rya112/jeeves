package io.github.rya112.jeeves

import android.util.AtomicFile
import io.github.rya112.jeeves.core.FinanceStore
import io.github.rya112.jeeves.core.Settings
import io.github.rya112.jeeves.core.StoredGoogle
import java.io.File
import java.io.IOException

/**
 * What stays on the device, in the app's private area and outside any backup: the settings, the
 * last read of Google and the money records. Android keeps these files encrypted until the phone is unlocked.
 */
class Store(
    folder: File,
) {
    private val settingsFile = AtomicFile(File(folder, "settings.json"))
    private val googleFile = AtomicFile(File(folder, "google.json"))

    /** Apart from the others: it cannot be rebuilt, so its failures are never ignored. */
    val finances = FinanceStore(File(folder, "finances.json"))

    fun settings(): Settings = read(settingsFile)?.let(Settings::fromJson) ?: Settings()

    fun save(settings: Settings) = write(settingsFile, settings.toJson())

    /** `null` if Google is not linked. */
    fun google(): StoredGoogle? = read(googleFile)?.let(StoredGoogle::fromJson)

    fun save(google: StoredGoogle) = write(googleFile, google.toJson())

    fun deleteGoogle() = googleFile.delete()

    private fun read(file: AtomicFile): String? =
        try {
            file.readFully().decodeToString()
        } catch (_: IOException) {
            null
        }

    /** The previous content stays if the writing fails halfway. */
    private fun write(
        file: AtomicFile,
        text: String,
    ) {
        val stream = file.startWrite()
        try {
            stream.write(text.encodeToByteArray())
            file.finishWrite(stream)
        } catch (e: IOException) {
            file.failWrite(stream)
            throw e
        }
    }
}
