package com.example

import android.app.Application
import androidx.core.os.UserManagerCompat
import com.example.alarm.AlarmScheduler
import com.example.alarm.SmartwatchBridge
import com.example.alarm.SystemVolumeController
import com.example.data.AlarmRepository
import com.example.data.AppDatabase
import com.example.data.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    private val database = AppDatabase.getInstance(application)
    val alarmScheduler = AlarmScheduler(application)
    val systemVolumeController = SystemVolumeController(application)
    val smartwatchBridge = SmartwatchBridge(application)
    val preferencesRepository = PreferencesRepository(application)
    val alarmRepository = AlarmRepository(database.alarmDao(), alarmScheduler)
}

class AlvoradaApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        if (UserManagerCompat.isUserUnlocked(this)) {
            appScope.launch {
                runCatching {
                    val prefs = container.preferencesRepository.preferences.first()
                    if (!prefs.seededInitialAlarms) {
                        container.alarmRepository.seedInitialAlarmIfEmpty()
                        container.preferencesRepository.markInitialAlarmsSeeded()
                    } else {
                        container.alarmRepository.rescheduleAllEnabled()
                    }
                }
            }
        }
    }
}
