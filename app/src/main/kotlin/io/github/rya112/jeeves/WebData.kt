package io.github.rya112.jeeves

import android.content.Context
import java.io.File

/**
 * The app used to be a web page inside Android: its last read of the calendar and the tasks and
 * the texts of the scheduled reminders are still on phones that had it. Deletes them for good.
 */
fun deleteWebData(context: Context) {
    val webView = File(context.dataDir, "app_webview")
    if (!webView.exists()) return
    File(context.dataDir, "shared_prefs").deleteRecursively()
    context.cacheDir.deleteRecursively()
    // Last: while it exists, an interrupted cleanup starts over the next time.
    webView.deleteRecursively()
}
