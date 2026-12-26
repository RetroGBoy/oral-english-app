package com.oralenglish.app

import android.app.Application
import com.oralenglish.app.data.LocalDb
import com.oralenglish.app.data.SyncWhitelist

class OralEnglishApp : Application() {
    lateinit var localDb: LocalDb
        private set
    lateinit var syncWhitelist: SyncWhitelist
        private set

    override fun onCreate() {
        super.onCreate()
        localDb = LocalDb(this)
        syncWhitelist = SyncWhitelist(this)
    }
}
