package com.loggym

import android.app.Application
import com.loggym.data.rest.AppForegroundTracker
import com.loggym.data.rest.RestTimerNotifications
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class LogGymApplication : Application() {

    @Inject lateinit var foregroundTracker: AppForegroundTracker

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(foregroundTracker)
        RestTimerNotifications.ensureChannels(this)
    }
}
