package com.example

import android.app.Application
import com.example.data.engine.SeismicNotificationHelper
import com.example.data.worker.SeismicPollingWorker

class QuakeAlertApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Note: Firebase App Check is intentionally NOT initialized here;
        // it runs in MainActivity.onCreate() with launch intent extras.
        SeismicNotificationHelper.ensureChannels(this)
        SeismicPollingWorker.schedulePeriodicPolling(this)
    }
}
