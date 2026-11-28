package com.bookify.app.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

interface SettingsRepository {
  val settings: StateFlow<AppSettings>

  fun setThemeMode(mode: AppThemeMode)

  fun setDefaultPaperFilter(filter: PaperFilterMode)

  fun setDefaultPageLayout(layout: PageLayoutPreference)

  fun setFlipSoundEnabled(enabled: Boolean)
}

class SharedPreferencesSettingsRepository(context: Context) : SettingsRepository {
  private val prefs: SharedPreferences =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _settings = MutableStateFlow(readSnapshot())
  override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  override fun setThemeMode(mode: AppThemeMode) {
    prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    _settings.update { it.copy(themeMode = mode) }
  }

  override fun setDefaultPaperFilter(filter: PaperFilterMode) {
    prefs.edit().putString(KEY_PAPER_FILTER, filter.name).apply()
    _settings.update { it.copy(defaultPaperFilter = filter) }
  }

  override fun setDefaultPageLayout(layout: PageLayoutPreference) {
    prefs.edit().putString(KEY_PAGE_LAYOUT, layout.name).apply()
    _settings.update { it.copy(defaultPageLayout = layout) }
  }

  override fun setFlipSoundEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_FLIP_SOUND, enabled).apply()
    _settings.update { it.copy(flipSoundEnabled = enabled) }
  }

  private fun readSnapshot(): AppSettings {
    val theme = parseEnum(prefs.getString(KEY_THEME_MODE, null), AppThemeMode.DARK)
    val filter = parseEnum(prefs.getString(KEY_PAPER_FILTER, null), PaperFilterMode.WARM_PARCHMENT)
    val layout = parseEnum(prefs.getString(KEY_PAGE_LAYOUT, null), PageLayoutPreference.AUTO)
    val flipSound = prefs.getBoolean(KEY_FLIP_SOUND, true)
    return AppSettings(
      themeMode = theme,
      defaultPaperFilter = filter,
      defaultPageLayout = layout,
      flipSoundEnabled = flipSound,
    )
  }

  private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
    if (raw == null) return fallback
    return enumValues<T>().firstOrNull { it.name == raw } ?: fallback
  }

  companion object {
    private const val PREFS_NAME = "bookify_settings"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_PAPER_FILTER = "paper_filter"
    private const val KEY_PAGE_LAYOUT = "page_layout"
    private const val KEY_FLIP_SOUND = "flip_sound_enabled"
  }
}
