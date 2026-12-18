package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.AlvoradaApplication
import com.example.alarm.ActiveWakeState
import com.example.alarm.AlarmStateBus
import com.example.alarm.AlarmVolumeInfo
import com.example.alarm.ProgressiveAlarmService
import com.example.alarm.ProgressiveTonePlayer
import com.example.alarm.ProgressiveVolumeCurve
import com.example.alarm.SmartwatchStatus
import com.example.alarm.SystemHealthChecker
import com.example.alarm.SystemReliabilityStatus
import com.example.alarm.WatchVibrationResult
import com.example.data.AlarmEntity
import com.example.data.SleepSessionEntity
import com.example.data.SleepSoundEventEntity
import com.example.data.SoundProfile
import com.example.data.UserPreferences
import com.example.data.WakeEnergyLevel
import com.example.data.WakeSessionEntity
import com.example.sleep.ActiveSleepAuditState
import com.example.sleep.SleepAudioMonitorService
import com.example.sleep.SleepAuditStateBus
import com.example.sleep.SleepClipPlayer
import com.example.sleep.SleepClipStorage
import com.example.sleep.SleepInductorService
import com.example.sleep.SleepInductorSound
import com.example.sleep.SleepInductorState
import com.example.sleep.SleepInductorStateBus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AlarmsUiState(
    val alarms: List<AlarmEntity> = emptyList(),
    val nextEnabledAlarm: AlarmEntity? = null,
    val nextTriggerMillis: Long? = null,
    val nextTargetMillis: Long? = null,
    val sessions: List<WakeSessionEntity> = emptyList(),
    val sleepSessions: List<SleepSessionEntity> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val canScheduleExactAlarms: Boolean = true,
    val alarmVolumeInfo: AlarmVolumeInfo = AlarmVolumeInfo(0, 15, 0, false),
    val reliabilityStatus: SystemReliabilityStatus = SystemReliabilityStatus(),
    val smartwatchStatus: SmartwatchStatus = SmartwatchStatus()
)

class AlvoradaViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val container = (application as AlvoradaApplication).container
    private val repository = container.alarmRepository
    private val preferencesRepo = container.preferencesRepository
    private val scheduler = container.alarmScheduler
    private val volumeController = container.systemVolumeController
    private val smartwatchBridge = container.smartwatchBridge

    private val previewPlayer = ProgressiveTonePlayer(appContext)
    private val _previewingSound = MutableStateFlow<SoundProfile?>(null)
    val previewingSound: StateFlow<SoundProfile?> = _previewingSound.asStateFlow()

    private val clipPlayer = SleepClipPlayer()
    val playingClipPath: StateFlow<String?> = clipPlayer.playingClipPath

    private val _alarmVolumeInfo = MutableStateFlow(volumeController.getAlarmVolumeInfo())
    private val _reliabilityStatus = MutableStateFlow(
        SystemHealthChecker.inspect(appContext, scheduler)
    )
    private val _watchRefreshTick = MutableStateFlow(0)

    val activeWakeState: StateFlow<ActiveWakeState?> = AlarmStateBus.activeWakeState
    val activeSleepAudit: StateFlow<ActiveSleepAuditState?> = SleepAuditStateBus.state
    val sleepInductorState: StateFlow<SleepInductorState> = SleepInductorStateBus.state

    private val baseDataFlow = combine(
        repository.alarms,
        repository.recentSessions,
        repository.sleepSessions,
        preferencesRepo.preferences
    ) { alarms, wakeSessions, sleepSessions, prefs ->
        BaseDataTuple(alarms, wakeSessions, sleepSessions, prefs)
    }

    val uiState: StateFlow<AlarmsUiState> = combine(
        baseDataFlow,
        _alarmVolumeInfo,
        _reliabilityStatus,
        _watchRefreshTick
    ) { base, volInfo, health, _ ->
        val now = System.currentTimeMillis()
        val nextPair = base.alarms
            .filter { it.isEnabled }
            .map { alarm -> alarm to ProgressiveVolumeCurve.computeNextTrigger(alarm, now) }
            .minByOrNull { it.second.triggerAtMillis }

        val watchStatus = smartwatchBridge.inspectStatus(base.prefs.preferredWatchAddress)

        AlarmsUiState(
            alarms = base.alarms,
            nextEnabledAlarm = nextPair?.first,
            nextTriggerMillis = nextPair?.second?.triggerAtMillis,
            nextTargetMillis = nextPair?.second?.targetAtMillis,
            sessions = base.wakeSessions,
            sleepSessions = base.sleepSessions,
            preferences = base.prefs,
            canScheduleExactAlarms = health.exactAlarmsGranted,
            alarmVolumeInfo = volInfo,
            reliabilityStatus = health,
            smartwatchStatus = watchStatus
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AlarmsUiState()
    )

    private data class BaseDataTuple(
        val alarms: List<AlarmEntity>,
        val wakeSessions: List<WakeSessionEntity>,
        val sleepSessions: List<SleepSessionEntity>,
        val prefs: UserPreferences
    )

    fun refreshSystemPermissionsAndVolume() {
        _alarmVolumeInfo.value = volumeController.getAlarmVolumeInfo()
        _reliabilityStatus.value = SystemHealthChecker.inspect(appContext, scheduler)
        _watchRefreshTick.value += 1
    }

    fun setSystemAlarmVolumeStep(step: Int) {
        volumeController.setSystemAlarmVolumeStep(step)
        _alarmVolumeInfo.value = volumeController.getAlarmVolumeInfo()
    }

    fun setOverrideSystemAlarmVolume(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepo.setOverrideSystemAlarmVolume(enabled)
        }
    }

    fun setRestoreSystemVolumeAfterWake(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepo.setRestoreSystemVolumeAfterWake(enabled)
        }
    }

    fun setSmartwatchSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepo.setSmartwatchSyncEnabled(enabled)
            _watchRefreshTick.value += 1
        }
    }

    fun selectPreferredWatch(address: String, name: String) {
        viewModelScope.launch {
            preferencesRepo.setPreferredWatch(address, name)
            _watchRefreshTick.value += 1
        }
    }

    fun testSmartwatchVibration(onResult: (WatchVibrationResult?) -> Unit) {
        viewModelScope.launch {
            val prefs = preferencesRepo.preferences.first()
            val result = smartwatchBridge.testWatchVibration(prefs.preferredWatchAddress)
            _watchRefreshTick.value += 1
            onResult(result)
        }
    }

    fun testSmartwatchVibrationDelayed(
        delaySeconds: Int = 5,
        onTick: (Int) -> Unit = {},
        onResult: (WatchVibrationResult?) -> Unit
    ) {
        viewModelScope.launch {
            for (sec in delaySeconds downTo 1) {
                onTick(sec)
                delay(1000L)
            }
            onTick(0)
            val prefs = preferencesRepo.preferences.first()
            val result = smartwatchBridge.testWatchVibration(prefs.preferredWatchAddress)
            _watchRefreshTick.value += 1
            onResult(result)
        }
    }

    suspend fun getAlarm(id: Long): AlarmEntity? = repository.getAlarmById(id)

    fun observeSleepEvents(sessionId: Long): Flow<List<SleepSoundEventEntity>> =
        repository.observeSleepEvents(sessionId)

    fun saveAlarm(alarm: AlarmEntity, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            repository.saveAlarm(alarm)
            onSaved()
        }
    }

    fun toggleAlarm(alarm: AlarmEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleAlarm(alarm, enabled)
        }
    }

    fun deleteAlarm(alarm: AlarmEntity, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteAlarm(alarm)
            onDeleted()
        }
    }

    fun startSimulation(context: Context, alarm: AlarmEntity) {
        stopSoundPreview()
        ProgressiveAlarmService.startPreview(context, alarm)
    }

    fun completeWakeAndRecord(
        context: Context,
        state: ActiveWakeState,
        energyLevel: WakeEnergyLevel
    ) {
        viewModelScope.launch {
            repository.recordWakeSession(
                WakeSessionEntity(
                    alarmLabel = state.label,
                    targetHour = state.targetHour,
                    targetMinute = state.targetMinute,
                    windowMinutes = state.windowMinutes,
                    wokenAtElapsedMinutes = state.simulatedElapsedMinutes,
                    finalVolumePercent = state.currentVolumePercent,
                    energyLevelName = energyLevel.name
                )
            )
            ProgressiveAlarmService.stopWake(context, state.alarmId, state.isPreview)
            refreshSystemPermissionsAndVolume()
        }
    }

    fun gentleSnooze(context: Context, state: ActiveWakeState) {
        ProgressiveAlarmService.gentleSnooze(context, state.alarmId, state.isPreview)
        refreshSystemPermissionsAndVolume()
    }

    fun startSleepAudit(context: Context) {
        SleepAudioMonitorService.start(context)
    }

    fun stopSleepAudit(context: Context) {
        SleepAudioMonitorService.stop(context)
    }

    fun startSleepInductor(context: Context, sound: SleepInductorSound, volumeFraction: Float) {
        stopSoundPreview()
        SleepInductorService.start(context, sound, volumeFraction)
    }

    fun updateSleepInductorVolume(context: Context, volumeFraction: Float) {
        val current = SleepInductorStateBus.state.value
        val clamped = volumeFraction.coerceIn(0.10f, 1.0f)
        SleepInductorStateBus.update(current.copy(volumeFraction = clamped))
        if (current.isPlaying) {
            SleepInductorService.updateVolume(context, clamped)
        }
    }

    fun stopSleepInductor(context: Context) {
        SleepInductorService.stop(context)
    }

    fun clearSleepAuditHistory() {
        clipPlayer.stop()
        SleepClipStorage.deleteAllClips(appContext)
        viewModelScope.launch {
            repository.clearSleepAuditHistory()
        }
    }

    fun toggleSleepClip(clipPath: String) {
        stopSoundPreview()
        clipPlayer.togglePlay(clipPath)
    }

    fun stopSleepClip() {
        clipPlayer.stop()
    }

    fun toggleSoundPreview(profile: SoundProfile) {
        if (_previewingSound.value == profile) {
            stopSoundPreview()
        } else {
            previewPlayer.start(profile, initialVolume = 0.50f, enableAlarmBooster = false)
            previewPlayer.updateProgress(0.50f, 0.70f)
            _previewingSound.value = profile
        }
    }

    fun stopSoundPreview() {
        previewPlayer.stop()
        _previewingSound.value = null
    }

    fun setDefaultWindowMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepo.setDefaultWindowMinutes(minutes)
        }
    }

    fun setGentleSnoozeMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepo.setGentleSnoozeMinutes(minutes)
        }
    }

    fun clearWakeHistory() {
        viewModelScope.launch {
            repository.clearWakeHistory()
        }
    }

    override fun onCleared() {
        previewPlayer.stop()
        clipPlayer.stop()
        smartwatchBridge.release()
        super.onCleared()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                AlvoradaViewModel(app)
            }
        }
    }
}
