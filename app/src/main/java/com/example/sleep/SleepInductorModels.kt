package com.example.sleep

import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SleepInductorSound(
    val titleRes: Int,
    val descRes: Int,
    val scienceBadge: String
) {
    RUIDO_BRANCO(
        titleRes = R.string.inductor_white_noise,
        descRes = R.string.inductor_white_noise_desc,
        scienceBadge = "Mascaramento contínuo"
    ),
    CHUVA_FORTE(
        titleRes = R.string.inductor_heavy_rain,
        descRes = R.string.inductor_heavy_rain_desc,
        scienceBadge = "Espectro rosa 1/f"
    ),
    ONDAS_MAR(
        titleRes = R.string.inductor_ocean_waves,
        descRes = R.string.inductor_ocean_waves_desc,
        scienceBadge = "Ritmo 0,1 Hz (6/min)"
    ),
    FREQUENCIA_SONO(
        titleRes = R.string.inductor_sleep_freq,
        descRes = R.string.inductor_sleep_freq_desc,
        scienceBadge = "Ondas Delta 2 Hz"
    );

    companion object {
        fun fromName(name: String?): SleepInductorSound =
            entries.firstOrNull { it.name == name } ?: CHUVA_FORTE
    }
}

data class SleepInductorState(
    val isPlaying: Boolean = false,
    val sound: SleepInductorSound = SleepInductorSound.CHUVA_FORTE,
    val elapsedSeconds: Long = 0L,
    val durationSeconds: Long = DEFAULT_DURATION_SECONDS,
    val remainingSeconds: Long = DEFAULT_DURATION_SECONDS,
    val volumeFraction: Float = 0.80f
) {
    companion object {
        const val DEFAULT_DURATION_SECONDS = 3600L // 1 hour loop
    }
}

object SleepInductorStateBus {
    private val _state = MutableStateFlow(SleepInductorState())
    val state: StateFlow<SleepInductorState> = _state.asStateFlow()

    fun update(newState: SleepInductorState) {
        _state.value = newState
    }
}
