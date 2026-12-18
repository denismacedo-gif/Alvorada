package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.ProgressiveVolumeCurve
import com.example.alarm.SystemVolumeController
import com.example.alarm.WakePhase
import com.example.data.AlarmEntity
import com.example.data.DayMask
import com.example.sleep.SleepSoundAnalyzer
import com.example.sleep.SleepSoundCategory
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Alvorada", appName)
    }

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
    fun `system volume controller scales hardware steps monotonically`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = SystemVolumeController(context)
        controller.captureOriginalVolume()

        val startRes = controller.applyProgressiveVolume(0.05f, 100, allowSystemVolumeOverride = true)
        val endRes = controller.applyProgressiveVolume(1.0f, 100, allowSystemVolumeOverride = true)

        assertTrue(startRes.systemStep <= endRes.systemStep)
        assertTrue(endRes.systemStep >= 1)
        controller.restoreOriginalVolume()
    }

    @Test
    fun `sleep sound analyzer classifies acoustic events and scores sleep quality`() {
        assertEquals(
            SleepSoundCategory.RONCO,
            SleepSoundAnalyzer.classifyAcousticFeatures(peakDb = 62f, lowBandRatio = 0.72f, midBandRatio = 0.20f, zcr = 0.08f)
        )
        assertEquals(
            SleepSoundCategory.TOSSE,
            SleepSoundAnalyzer.classifyAcousticFeatures(peakDb = 68f, lowBandRatio = 0.26f, midBandRatio = 0.50f, zcr = 0.16f, crestFactor = 3.6f, durationMillis = 480L)
        )
        assertEquals(
            SleepSoundCategory.FALA,
            SleepSoundAnalyzer.classifyAcousticFeatures(peakDb = 61f, lowBandRatio = 0.36f, midBandRatio = 0.42f, zcr = 0.13f, crestFactor = 2.3f, durationMillis = 1200L)
        )
        assertEquals(
            SleepSoundCategory.ADVERSO,
            SleepSoundAnalyzer.classifyAcousticFeatures(peakDb = 78f, lowBandRatio = 0.15f, midBandRatio = 0.25f, zcr = 0.32f, crestFactor = 5.2f, durationMillis = 320L)
        )

        val goodEval = SleepSoundAnalyzer.evaluateSleepQuality(
            durationSeconds = 7 * 3600L,
            quietRatio = 0.96f,
            snoreCount = 2,
            movementCount = 4,
            noiseCount = 0
        )
        val poorEval = SleepSoundAnalyzer.evaluateSleepQuality(
            durationSeconds = 5 * 3600L,
            quietRatio = 0.48f,
            snoreCount = 40,
            movementCount = 30,
            noiseCount = 25
        )
        assertTrue("Good sleep should score >= 85", goodEval.score >= 85)
        assertTrue("Poor sleep should score lower than good sleep", poorEval.score < goodEval.score)
    }
}
