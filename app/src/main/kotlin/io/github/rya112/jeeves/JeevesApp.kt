package io.github.rya112.jeeves

import android.app.Application

class JeevesApp : Application() {
    val model by lazy { AppModel(this, Store(noBackupFilesDir), GoogleClient(this)) }

    override fun onCreate() {
        super.onCreate()
        deleteWebData(this)
    }
}
