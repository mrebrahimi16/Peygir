package com.mrebrahimi.peygir

import android.app.Application
import com.mrebrahimi.peygir.data.PeygirDatabase
import com.mrebrahimi.peygir.reminder.AlarmScheduler
import com.mrebrahimi.peygir.reminder.NotificationHelper
import com.mrebrahimi.peygir.reminder.WatchdogWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PeygirApp : Application() {
    val database: PeygirDatabase
        get() = PeygirDatabase.getInstance(this)

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannel(this)
        WatchdogWorker.enqueueDaily(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            AlarmScheduler.rescheduleAll(this@PeygirApp)
        }
    }
}