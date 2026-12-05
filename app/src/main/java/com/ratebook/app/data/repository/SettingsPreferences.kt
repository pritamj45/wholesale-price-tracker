package com.ratebook.app.data.repository

import android.content.Context
import com.ratebook.app.ui.theme.RateBookThemeStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("ratebook_prefs", Context.MODE_PRIVATE)

    private val _lastBackupMillis = MutableStateFlow(prefs.getLong(KEY_LAST_BACKUP_MILLIS, 0L))
    val lastBackupMillis: StateFlow<Long> = _lastBackupMillis.asStateFlow()

    private val _appLockEnabled = MutableStateFlow(prefs.getBoolean(KEY_APP_LOCK_ENABLED, false))
    val appLockEnabled: StateFlow<Boolean> = _appLockEnabled.asStateFlow()

    private val _themeStyle = MutableStateFlow(
        RateBookThemeStyle.fromName(prefs.getString(KEY_THEME_STYLE, RateBookThemeStyle.EMERALD.name))
    )
    val themeStyle: StateFlow<RateBookThemeStyle> = _themeStyle.asStateFlow()

    fun recordBackupNow() {
        val now = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST_BACKUP_MILLIS, now).apply()
        _lastBackupMillis.value = now
    }

    fun setAppLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK_ENABLED, enabled).apply()
        _appLockEnabled.value = enabled
    }

    fun setThemeStyle(style: RateBookThemeStyle) {
        prefs.edit().putString(KEY_THEME_STYLE, style.name).apply()
        _themeStyle.value = style
    }

    companion object {
        private const val KEY_LAST_BACKUP_MILLIS = "last_backup_millis"
        private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
        private const val KEY_THEME_STYLE = "theme_style"
    }
}
