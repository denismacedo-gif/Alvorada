package com.example.wake

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.alarm.ProgressiveAlarmService
import com.example.ui.AlvoradaViewModel
import com.example.ui.theme.AlvoradaTheme

class WakeUpActivity : ComponentActivity() {
    private val viewModel: AlvoradaViewModel by viewModels { AlvoradaViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockscreenVisibility()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            AlvoradaTheme {
                val activeState by viewModel.activeWakeState.collectAsStateWithLifecycle()
                val keepOn = activeState?.isRinging == true
                androidx.compose.runtime.LaunchedEffect(keepOn) {
                    if (keepOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
                WakeUpScreen(
                    activeState = activeState,
                    onSilenceAlarmOnly = { state ->
                        ProgressiveAlarmService.stopWake(this, state.alarmId, state.isPreview)
                    },
                    onCompleteWithEnergy = { state, energy ->
                        viewModel.completeWakeAndRecord(this, state, energy)
                    },
                    onSnooze = { state ->
                        viewModel.gentleSnooze(this, state)
                        finish()
                    },
                    onCloseScreen = { finish() }
                )
            }
        }
    }

    private fun configureLockscreenVisibility() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            runCatching { km?.requestDismissKeyguard(this, null) }
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
    }
}
