package io.github.javadjam01.youthclock

import android.content.Context
import java.time.LocalDate

object Prefs {
    private const val FILE_NAME = "youth_clock_prefs"
    private const val KEY_BIRTH_EPOCH_DAY = "birth_epoch_day"
    private const val KEY_START_AGE = "start_age"
    private const val KEY_END_AGE = "end_age"
    private const val KEY_USE_TOTAL_WEEKS = "use_total_weeks"

    fun load(context: Context): YouthConfig? {
        val sp = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
        if (!sp.contains(KEY_BIRTH_EPOCH_DAY)) return null
        return runCatching {
            val birthDate = LocalDate.ofEpochDay(sp.getLong(KEY_BIRTH_EPOCH_DAY, 0L))
            val startAge = sp.getInt(KEY_START_AGE, YouthConfig.DEFAULT_START_AGE)
            val endAge = sp.getInt(KEY_END_AGE, YouthConfig.DEFAULT_END_AGE)
            YouthConfig(birthDate, startAge, endAge)
        }.getOrNull()
    }

    fun save(context: Context, config: YouthConfig) {
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_BIRTH_EPOCH_DAY, config.birthDate.toEpochDay())
            .putInt(KEY_START_AGE, config.startAge)
            .putInt(KEY_END_AGE, config.endAge)
            .apply()
    }

    fun loadUseTotalWeeks(context: Context): Boolean =
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_USE_TOTAL_WEEKS, true)

    fun saveUseTotalWeeks(context: Context, useTotalWeeks: Boolean) {
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_USE_TOTAL_WEEKS, useTotalWeeks)
            .apply()
    }
}
