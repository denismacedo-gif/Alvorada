package com.example.data

import com.example.R

enum class SoundProfile(
    val titleRes: Int,
    val descRes: Int
) {
    AMANHECER_HARMONICO(R.string.sound_amanhecer, R.string.sound_amanhecer_desc),
    CHUVA_TORRENCIAL(R.string.sound_chuva, R.string.sound_chuva_desc),
    CORO_PASSAROS(R.string.sound_passaros, R.string.sound_passaros_desc),
    SOM_SISTEMA(R.string.sound_sistema, R.string.sound_sistema_desc)
}

enum class WakeChallengeType(
    val titleRes: Int,
    val descRes: Int
) {
    DESLIZAR(R.string.challenge_slide, R.string.challenge_slide_desc),
    MATEMATICA(R.string.challenge_math, R.string.challenge_math_desc),
    MOVIMENTO(R.string.challenge_motion, R.string.challenge_motion_desc)
}

enum class WakeEnergyLevel(
    val labelRes: Int,
    val score: Int
) {
    ENERGIZED(R.string.wake_energy_energized, 3),
    GOOD(R.string.wake_energy_good, 2),
    TIRED(R.string.wake_energy_tired, 1)
}

object DayMask {
    const val MON = 1 shl 0
    const val TUE = 1 shl 1
    const val WED = 1 shl 2
    const val THU = 1 shl 3
    const val FRI = 1 shl 4
    const val SAT = 1 shl 5
    const val SUN = 1 shl 6

    const val WEEKDAYS = MON or TUE or WED or THU or FRI
    const val WEEKENDS = SAT or SUN
    const val EVERY_DAY = WEEKDAYS or WEEKENDS

    val orderedDays = listOf(
        MON to "S",
        TUE to "T",
        WED to "Q",
        THU to "Q",
        FRI to "S",
        SAT to "S",
        SUN to "D"
    )

    val fullDayNames = listOf(
        MON to "Seg",
        TUE to "Ter",
        WED to "Qua",
        THU to "Qui",
        FRI to "Sex",
        SAT to "Sáb",
        SUN to "Dom"
    )

    fun formatDays(bitmask: Int): String {
        if (bitmask == 0) return "Apenas uma vez"
        if (bitmask == EVERY_DAY) return "Todos os dias"
        if (bitmask == WEEKDAYS) return "Dias úteis"
        if (bitmask == WEEKENDS) return "Fins de semana"
        return fullDayNames.filter { (bit, _) -> (bitmask and bit) != 0 }
            .joinToString(", ") { it.second }
    }
}
