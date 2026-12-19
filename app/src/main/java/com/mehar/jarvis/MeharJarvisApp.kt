package com.mehar.jarvis

import android.app.Application
import com.mehar.jarvis.core.database.SqlCipherSupport

class MeharJarvisApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        // Fail closed later if the library is missing; loading early enables SQLCipher Room.
        SqlCipherSupport.ensureNativeLoaded()
    }

    companion object {
        lateinit var instance: MeharJarvisApp
            private set
    }
}
