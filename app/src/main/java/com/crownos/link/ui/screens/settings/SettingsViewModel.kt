package com.crownos.link.ui.screens.settings

import androidx.lifecycle.ViewModel
import com.crownos.link.runtime.LltsRuntime
import com.crownos.link.settings.AppPreferences
import com.crownos.link.ui.theme.CrownAccent
import com.crownos.link.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferences: AppPreferences,
    private val runtime: LltsRuntime,
) : ViewModel() {
    val deviceName = preferences.deviceName
    val themeMode = preferences.themeMode
    val accent = preferences.accent
    val status = runtime.status

    fun rename(name: String) {
        if (name.trim() == deviceName.value) return
        preferences.setDeviceName(name)
        runtime.restart()
    }

    fun setThemeMode(mode: ThemeMode) = preferences.setThemeMode(mode)

    fun setAccent(accent: CrownAccent) = preferences.setAccent(accent)
}
