package com.tarek.blocknumber

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class HushApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val prefs = Prefs(this)
        applyTheme(prefs.themeMode)
        CallerInfoNotifier.ensureChannels(this)
        if (prefs.autoUpdateDb) {
            SpamDbSyncWorker.schedule(this)
        } else {
            SpamDbSyncWorker.cancel(this)
        }
    }

    companion object {
        fun applyTheme(mode: ThemeMode) {
            val nightMode = when (mode) {
                ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
                ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
            AppCompatDelegate.setDefaultNightMode(nightMode)
        }
    }
}
