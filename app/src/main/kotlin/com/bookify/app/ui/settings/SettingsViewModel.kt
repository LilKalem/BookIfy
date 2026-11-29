package com.bookify.app.ui.settings

import androidx.lifecycle.ViewModel
import com.bookify.app.data.settings.AppSettings
import com.bookify.app.data.settings.AppThemeMode
import com.bookify.app.data.settings.PageLayoutPreference
import com.bookify.app.data.settings.PaperFilterMode
import com.bookify.app.data.settings.SettingsRepository
import com.bookify.app.domain.reader.PaperTextureStyle
import kotlinx.coroutines.flow.StateFlow

class SettingsViewModel(
  private val settingsRepository: SettingsRepository,
) : ViewModel() {
  val settings: StateFlow<AppSettings> = settingsRepository.settings

  fun onThemeModeSelected(mode: AppThemeMode) {
    settingsRepository.setThemeMode(mode)
  }

  fun onDefaultPaperFilterSelected(filter: PaperFilterMode) {
    settingsRepository.setDefaultPaperFilter(filter)
  }

  fun onDefaultPageLayoutSelected(layout: PageLayoutPreference) {
    settingsRepository.setDefaultPageLayout(layout)
  }

  fun onFlipSoundToggled(enabled: Boolean) {
    settingsRepository.setFlipSoundEnabled(enabled)
  }

  fun onPaperTextureSelected(texture: PaperTextureStyle) {
    settingsRepository.setPaperTexture(texture)
  }
}
