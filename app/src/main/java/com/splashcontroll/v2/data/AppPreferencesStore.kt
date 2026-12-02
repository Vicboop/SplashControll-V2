package com.splashcontroll.v2.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(val labelPt: String, val subtitlePt: String) {
    LIGHT("Claro", "Superfícies claras e nítidas para uso diário"),
    DARK("Escuro", "Fundo escuro confortável à noite e em piscina interior"),
    POOLSIDE("Piscina (Alto Contraste)", "Contraste máximo para sol direto à beira da piscina")
}

data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val defaultPoolMeters: Int = 25,
    val hapticsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val tapCardForLap: Boolean = true,
    val keepScreenOnTimer: Boolean = true,
    val timerTwoColumnGrid: Boolean = false
)

object AppPreferencesStore {
    private const val PREFS_NAME = "splash_v2_prefs"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_POOL = "default_pool_meters"
    private const val KEY_HAPTICS = "haptics_enabled"
    private const val KEY_SOUND = "sound_enabled"
    private const val KEY_TAP_LAP = "tap_card_for_lap"
    private const val KEY_KEEP_SCREEN = "keep_screen_on_timer"
    private const val KEY_TWO_COL = "timer_two_column_grid"

    private val _prefs = MutableStateFlow(UserPreferences())
    val prefs: StateFlow<UserPreferences> = _prefs.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val theme = runCatching {
            AppThemeMode.valueOf(sp.getString(KEY_THEME, AppThemeMode.LIGHT.name) ?: AppThemeMode.LIGHT.name)
        }.getOrDefault(AppThemeMode.LIGHT)
        _prefs.value = UserPreferences(
            themeMode = theme,
            defaultPoolMeters = sp.getInt(KEY_POOL, 25).let { if (it == 50) 50 else 25 },
            hapticsEnabled = sp.getBoolean(KEY_HAPTICS, true),
            soundEnabled = sp.getBoolean(KEY_SOUND, true),
            tapCardForLap = sp.getBoolean(KEY_TAP_LAP, true),
            keepScreenOnTimer = sp.getBoolean(KEY_KEEP_SCREEN, true),
            timerTwoColumnGrid = sp.getBoolean(KEY_TWO_COL, false)
        )
    }

    fun update(transform: (UserPreferences) -> UserPreferences) {
        val next = transform(_prefs.value)
        _prefs.value = next
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.apply {
            putString(KEY_THEME, next.themeMode.name)
            putInt(KEY_POOL, next.defaultPoolMeters)
            putBoolean(KEY_HAPTICS, next.hapticsEnabled)
            putBoolean(KEY_SOUND, next.soundEnabled)
            putBoolean(KEY_TAP_LAP, next.tapCardForLap)
            putBoolean(KEY_KEEP_SCREEN, next.keepScreenOnTimer)
            putBoolean(KEY_TWO_COL, next.timerTwoColumnGrid)
            apply()
        }
    }
}
