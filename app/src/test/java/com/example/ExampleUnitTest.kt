package com.example

import com.example.alarm.PairedWatchDevice
import com.example.alarm.ProgressiveVolumeCurve
import com.example.alarm.SmartwatchBridge
import com.example.alarm.SmartwatchStatus
import com.example.alarm.SystemReliabilityStatus
import com.example.alarm.WakePhase
import com.example.alarm.WatchAvailability
import com.example.data.AlarmEntity
import com.example.data.DayMask
import com.example.sleep.SleepSoundAnalyzer
import com.example.sleep.SleepSoundCategory
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `progressive volume curve ramps smoothly from soft floor to max`() {
        val vStart = ProgressiveVolumeCurve.computeVolumeFraction(0f, 100)
        val vMid = ProgressiveVolumeCurve.computeVolumeFraction(0.5f, 100)
        val vEnd = ProgressiveVolumeCurve.computeVolumeFraction(1f, 100)

        assertTrue("Start volume should be whisper-soft", vStart in 0.03f..0.06f)
        assertTrue("Mid volume should rise gradually", vMid in 0.25f..0.45f)
        assertEquals(1.0f, vEnd, 0.001f)

        assertEquals(WakePhase.GENTLE_START, ProgressiveVolumeCurve.computePhase(0.1f))
        assertEquals(WakePhase.DAWN_TRANSITION, ProgressiveVolumeCurve.computePhase(0.5f))
        assertEquals(WakePhase.FULL_AWAKENING, ProgressiveVolumeCurve.computePhase(0.85f))
    }

    @Test
    fun `30-minute window starts 30 minutes before target time`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 10, 5, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val alarm = AlarmEntity(
            targetHour = 7,
            targetMinute = 0,
            label = "Teste",
            repeatDaysBitmask = DayMask.EVERY_DAY,
            windowMinutes = 30
        )

        val trigger = ProgressiveVolumeCurve.computeNextTrigger(alarm, now)
        val expectedStart = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 10, 6, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertEquals(expectedStart, trigger.triggerAtMillis)
        assertEquals(0L, trigger.initialElapsedMillis)
    }

    @Test
    fun `sleep sound analyzer detects ronco tosse fala adverso discards silence and trims clips`() {
        assertEquals(
            SleepSoundCategory.RONCO,
            SleepSoundAnalyzer.classifyAcousticFeatures(
                peakDb = 62f,
                lowBandRatio = 0.72f,
                midBandRatio = 0.20f,
                zcr = 0.08f,
                crestFactor = 2.1f,
                durationMillis = 900L
            )
        )
        assertEquals(
            SleepSoundCategory.TOSSE,
            SleepSoundAnalyzer.classifyAcousticFeatures(
                peakDb = 68f,
                lowBandRatio = 0.26f,
                midBandRatio = 0.50f,
                zcr = 0.16f,
                crestFactor = 3.6f,
                durationMillis = 480L
            )
        )
        assertEquals(
            SleepSoundCategory.FALA,
            SleepSoundAnalyzer.classifyAcousticFeatures(
                peakDb = 61f,
                lowBandRatio = 0.36f,
                midBandRatio = 0.42f,
                zcr = 0.13f,
                crestFactor = 2.3f,
                durationMillis = 1200L
            )
        )
        assertEquals(
            SleepSoundCategory.ADVERSO,
            SleepSoundAnalyzer.classifyAcousticFeatures(
                peakDb = 78f,
                lowBandRatio = 0.15f,
                midBandRatio = 0.25f,
                zcr = 0.32f,
                crestFactor = 5.2f,
                durationMillis = 320L
            )
        )

        assertEquals(SleepSoundCategory.ADVERSO, SleepSoundCategory.fromStoredName("MOVIMENTO"))
        assertEquals(SleepSoundCategory.ADVERSO, SleepSoundCategory.fromStoredName("RUIDO_AMBIENTE"))

        // Feed quiet background & faint unimportant noise (~40 dB) -> must discard completely
        val analyzer = SleepSoundAnalyzer(sampleRate = 16000)
        val quietFrame = ShortArray(2048) { 10 }
        val faintHumFrame = ShortArray(2048) { i ->
            (sin(2.0 * PI * 180.0 * i / 16000.0) * 140.0).toInt().toShort()
        }
        analyzer.analyzeFrame(quietFrame, quietFrame.size, 500L)
        val (humAnalysis, humEvent) = analyzer.analyzeFrame(faintHumFrame, faintHumFrame.size, 700L)
        assertTrue("Unimportant faint noise should be treated as quiet", humAnalysis.isQuiet)
        assertEquals(null, humEvent)

        // Feed real synthetic 180 Hz PCM burst (simulating snore) followed by silence
        val snoreFrame = ShortArray(2048) { i ->
            (sin(2.0 * PI * 180.0 * i / 16000.0) * 6000.0).toInt().toShort()
        }

        analyzer.analyzeFrame(quietFrame, quietFrame.size, 1000L)
        analyzer.analyzeFrame(snoreFrame, snoreFrame.size, 1200L)
        analyzer.analyzeFrame(snoreFrame, snoreFrame.size, 1400L)
        val (_, detected) = analyzer.analyzeFrame(quietFrame, quietFrame.size, 3000L)

        assertNotNull("Analyzer should emit event after significant snore burst ends", detected)
        assertEquals(SleepSoundCategory.RONCO, detected?.category)

        val trimmedPcm = analyzer.consumeLastTrimmedPcm()
        assertNotNull("Trimmed noise-only PCM should be captured for the detected burst", trimmedPcm)
        assertTrue("Trimmed PCM should stay compact (burst + tiny padding only)", trimmedPcm!!.size in 4096..14000)

        val tempWav = java.io.File.createTempFile("alvorada_test_clip", ".wav")
        try {
            assertTrue(com.example.sleep.SleepClipStorage.writeWavMono16Bit(tempWav, trimmedPcm, 16000))
            assertEquals(44L + trimmedPcm.size * 2L, tempWav.length())
        } finally {
            tempWav.delete()
        }

        val goodEval = SleepSoundAnalyzer.evaluateSleepQuality(
            durationSeconds = 7 * 3600L,
            quietRatio = 0.96f,
            snoreCount = 2
        )
        val poorEval = SleepSoundAnalyzer.evaluateSleepQuality(
            durationSeconds = 5 * 3600L,
            quietRatio = 0.48f,
            snoreCount = 20,
            coughCount = 15,
            speechCount = 10,
            adverseCount = 20
        )
        assertTrue("Good sleep should score >= 85", goodEval.score >= 85)
        assertTrue("Poor sleep should score lower than good sleep", poorEval.score < goodEval.score)
    }

    @Test
    fun `smartwatch bridge recognizes watches and gates vibration when unavailable`() {
        assertTrue(SmartwatchBridge.looksLikeSmartwatchName("Galaxy Watch6"))
        assertTrue(SmartwatchBridge.looksLikeSmartwatchName("Garmin Forerunner 265"))
        assertTrue(SmartwatchBridge.looksLikeSmartwatchName("Amazfit GTR 4"))
        assertTrue(SmartwatchBridge.looksLikeSmartwatchName("Mi Smart Band 8"))
        assertTrue(SmartwatchBridge.looksLikeSmartwatchName("Pixel Watch 2"))
        assertTrue(SmartwatchBridge.looksLikeSmartwatchName("Fitbit Versa 4"))
        assertTrue(SmartwatchBridge.looksLikeSmartwatchName("Haylou Solar Plus"))
        assertFalse(SmartwatchBridge.looksLikeSmartwatchName("JBL Flip 6"))
        assertFalse(SmartwatchBridge.looksLikeSmartwatchName("Som do Carro"))

        val ready = SmartwatchStatus(
            availability = WatchAvailability.READY,
            activeWatch = PairedWatchDevice("Galaxy Watch6", "AA:BB:CC:DD:EE:FF", isConnected = true, isWearableClass = true),
            hasNotificationPermission = true
        )
        val btOffNoNotif = SmartwatchStatus(
            availability = WatchAvailability.BLUETOOTH_OFF,
            activeWatch = PairedWatchDevice("Galaxy Watch6", "AA:BB:CC:DD:EE:FF", isConnected = false, isWearableClass = true),
            hasNotificationPermission = false
        )
        val noWatchNoNotif = SmartwatchStatus(
            availability = WatchAvailability.NO_WATCH_PAIRED,
            activeWatch = null,
            hasNotificationPermission = false
        )
        val noWatchWithNotifBridge = SmartwatchStatus(
            availability = WatchAvailability.NO_WATCH_PAIRED,
            activeWatch = null,
            hasNotificationPermission = true
        )

        assertTrue(ready.canSendVibration)
        assertFalse(btOffNoNotif.canSendVibration)
        assertFalse(noWatchNoNotif.canSendVibration)
        assertTrue(noWatchWithNotifBridge.canSendVibration)

        val result = com.example.alarm.WatchVibrationResult(
            watchName = "Galaxy Watch6",
            bleGattSent = false,
            notificationSent = true,
            bleAlertSupported = false,
            notificationsEnabled = true
        )
        assertTrue(result.anySent)
    }

    @Test
    fun `system reliability status requires notifications, exact alarms, battery exemption, and full-screen intent`() {
        val allOk = SystemReliabilityStatus(
            notificationsGranted = true,
            exactAlarmsGranted = true,
            batteryOptimizationIgnored = true,
            fullScreenIntentGranted = true
        )
        assertTrue(allOk.allCriticalAlarmChecksOk)

        val missingFullScreen = allOk.copy(fullScreenIntentGranted = false)
        assertFalse(missingFullScreen.allCriticalAlarmChecksOk)

        val missingExact = allOk.copy(exactAlarmsGranted = false)
        assertFalse(missingExact.allCriticalAlarmChecksOk)
    }

    @Test
    fun `dismissing repeating alarm inside 30-min window schedules next day instead of re-triggering`() {
        val nowInsideWindow = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 10, 6, 40, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val todayTargetMillis = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 10, 7, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val tomorrowWindowStartMillis = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 11, 6, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val alarm = AlarmEntity(
            id = 1L,
            targetHour = 7,
            targetMinute = 0,
            label = "Trabalho",
            repeatDaysBitmask = DayMask.EVERY_DAY,
            windowMinutes = 30,
            skipUntilMillis = todayTargetMillis + 60_000L
        )

        val nextTrigger = ProgressiveVolumeCurve.computeNextTrigger(alarm, nowInsideWindow)
        assertEquals(tomorrowWindowStartMillis, nextTrigger.triggerAtMillis)
        assertEquals(0L, nextTrigger.initialElapsedMillis)
    }

    @Test
    fun `stepped wake rings 1 min at constant volume then pauses 3 to 6 min by window until 100 percent`() {
        assertEquals(3, ProgressiveVolumeCurve.autoPauseMinutesForWindow(15))
        assertEquals(4, ProgressiveVolumeCurve.autoPauseMinutesForWindow(20))
        assertEquals(5, ProgressiveVolumeCurve.autoPauseMinutesForWindow(30))
        assertEquals(6, ProgressiveVolumeCurve.autoPauseMinutesForWindow(45))

        // 30-min window -> 5-min pause -> 6-min stride -> 6 stages (0, 6, 12, 18, 24, 30 min)
        val startRing = ProgressiveVolumeCurve.computeSteppedState(0L, 30, 100)
        val endOfMin0Ring = ProgressiveVolumeCurve.computeSteppedState(59_000L, 30, 100)
        assertTrue(startRing.isRinging)
        assertTrue(endOfMin0Ring.isRinging)
        assertEquals(0, startRing.stageIndex)
        assertEquals(startRing.volumeFraction, endOfMin0Ring.volumeFraction, 0.0001f)

        // At 1:00..5:59 -> auto-pause (not ringing)
        val midPause = ProgressiveVolumeCurve.computeSteppedState(180_000L, 30, 100)
        assertFalse(midPause.isRinging)
        assertEquals(5, midPause.pauseMinutes)

        // At 6:00 -> Stage 2 starts ringing louder than Stage 1
        val stage2Start = ProgressiveVolumeCurve.computeSteppedState(360_000L, 30, 100)
        assertTrue(stage2Start.isRinging)
        assertEquals(1, stage2Start.stageIndex)
        assertTrue(stage2Start.volumeFraction > startRing.volumeFraction)

        // At 30:00 -> Target time reached: enters Phase 2 max-volume cycle at 100% for 1 min
        val finalStage = ProgressiveVolumeCurve.computeSteppedState(30 * 60_000L, 30, 100)
        assertTrue(finalStage.isRinging)
        assertTrue(finalStage.isPostWindowMaxPhase)
        assertEquals(1.0f, finalStage.volumeFraction, 0.0001f)
        assertEquals(3, finalStage.pauseMinutes)

        // At 31:00..33:59 -> 3-minute pause between max-volume bursts
        val phase2Pause = ProgressiveVolumeCurve.computeSteppedState(32 * 60_000L, 30, 100)
        assertFalse(phase2Pause.isRinging)
        assertTrue(phase2Pause.isPostWindowMaxPhase)
        assertEquals(3, phase2Pause.pauseMinutes)
        assertEquals(1.0f, phase2Pause.volumeFraction, 0.0001f)

        // At 34:00 -> second 1-minute ring at 100% max volume (1 + 3 min stride)
        val phase2Burst2 = ProgressiveVolumeCurve.computeSteppedState(34 * 60_000L, 30, 100)
        assertTrue(phase2Burst2.isRinging)
        assertTrue(phase2Burst2.isPostWindowMaxPhase)
        assertEquals(2, phase2Burst2.extraMaxCycle)
        assertEquals(1.0f, phase2Burst2.volumeFraction, 0.0001f)

        // Still active at 58:30 (inside final 1-min ring before 60-min 1h limit)
        val nearEnd = ProgressiveVolumeCurve.computeSteppedState(58 * 60_000L + 30_000L, 30, 100)
        assertTrue(nearEnd.isRinging)
        assertFalse(nearEnd.isExpired)
        assertEquals(1.0f, nearEnd.volumeFraction, 0.0001f)

        // At 60:00 (1 hour total for 30-min window) -> expires cleanly
        val expiredAt1h = ProgressiveVolumeCurve.computeSteppedState(60 * 60_000L, 30, 100)
        assertTrue(expiredAt1h.isExpired)
        assertFalse(expiredAt1h.isRinging)
    }

    @Test
    fun `wake sound profiles include traditional plus 3 scientific options and legacy fallback`() {
        val entries = com.example.data.SoundProfile.entries
        assertEquals(4, entries.size)
        assertEquals(com.example.data.SoundProfile.SOM_SISTEMA, entries[0])
        assertEquals(
            com.example.data.SoundProfile.MELODIA_ANTI_INERCIA,
            com.example.data.SoundProfile.fromStoredName("AMANHECER_HARMONICO")
        )
        assertEquals(
            com.example.data.SoundProfile.PULSO_CIENTIFICO_520HZ,
            com.example.data.SoundProfile.fromStoredName("CHUVA_TORRENCIAL")
        )
        assertEquals(
            com.example.data.SoundProfile.CORO_DESPERTAR_CIRCADIANO,
            com.example.data.SoundProfile.fromStoredName("CORO_PASSAROS")
        )
    }

    @Test
    fun `sleep inductor exposes 4 scientific sounds with 1-hour default duration`() {
        val sounds = com.example.sleep.SleepInductorSound.entries
        assertEquals(4, sounds.size)
        assertTrue(sounds.contains(com.example.sleep.SleepInductorSound.RUIDO_BRANCO))
        assertTrue(sounds.contains(com.example.sleep.SleepInductorSound.CHUVA_FORTE))
        assertTrue(sounds.contains(com.example.sleep.SleepInductorSound.ONDAS_MAR))
        assertTrue(sounds.contains(com.example.sleep.SleepInductorSound.FREQUENCIA_SONO))

        val initial = com.example.sleep.SleepInductorState()
        assertEquals(3600L, initial.durationSeconds)
        assertEquals(3600L, initial.remainingSeconds)
    }
}
