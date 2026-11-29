package com.bookify.app.ui.settings

import com.bookify.app.data.settings.AppSettings
import com.bookify.app.data.settings.AppThemeMode
import com.bookify.app.data.settings.PageLayoutPreference
import com.bookify.app.data.settings.PaperFilterMode
import com.bookify.app.data.settings.SettingsRepository
import com.bookify.app.domain.reader.PaperTextureStyle
import com.bookify.app.domain.reader.ReaderDisplayMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsViewModelTest {
  @Test
  fun initialDefaults_matchWarmParchmentSpecification() {
    val vm = SettingsViewModel(FakeSettingsRepository())
    val initial = vm.settings.value

    assertEquals(AppThemeMode.DARK, initial.themeMode)
    assertEquals(PaperFilterMode.WARM_PARCHMENT, initial.defaultPaperFilter)
    assertEquals(PageLayoutPreference.AUTO, initial.defaultPageLayout)
    assertEquals(true, initial.flipSoundEnabled)
    assertEquals(null, initial.readerBrightness)
    assertEquals(0f, initial.readerWarmth, 0.001f)
    assertEquals(PaperTextureStyle.FINE_GRAIN, initial.paperTexture)
    assertEquals(ReaderDisplayMath.DEFAULT_TEXTURE_INTENSITY, initial.paperTextureIntensity, 0.001f)
  }

  @Test
  fun selectingOptions_updatesStateFlowCleanly() {
    val vm = SettingsViewModel(FakeSettingsRepository())

    vm.onThemeModeSelected(AppThemeMode.LIGHT)
    vm.onDefaultPaperFilterSelected(PaperFilterMode.NIGHT)
    vm.onDefaultPageLayoutSelected(PageLayoutPreference.DOUBLE)
    vm.onFlipSoundToggled(false)
    vm.onPaperTextureSelected(PaperTextureStyle.COTTON_LAID)

    val updated = vm.settings.value
    assertEquals(AppThemeMode.LIGHT, updated.themeMode)
    assertEquals(PaperFilterMode.NIGHT, updated.defaultPaperFilter)
    assertEquals(PageLayoutPreference.DOUBLE, updated.defaultPageLayout)
    assertEquals(false, updated.flipSoundEnabled)
    assertEquals(PaperTextureStyle.COTTON_LAID, updated.paperTexture)
  }
}

private class FakeSettingsRepository : SettingsRepository {
  private val state = MutableStateFlow(AppSettings())
  override val settings: StateFlow<AppSettings> = state.asStateFlow()

  override fun setThemeMode(mode: AppThemeMode) {
    state.update { it.copy(themeMode = mode) }
  }

  override fun setDefaultPaperFilter(filter: PaperFilterMode) {
    state.update { it.copy(defaultPaperFilter = filter) }
  }

  override fun setDefaultPageLayout(layout: PageLayoutPreference) {
    state.update { it.copy(defaultPageLayout = layout) }
  }

  override fun setFlipSoundEnabled(enabled: Boolean) {
    state.update { it.copy(flipSoundEnabled = enabled) }
  }

  override fun setReaderBrightness(brightness: Float?) {
    state.update { it.copy(readerBrightness = brightness) }
  }

  override fun setReaderWarmth(warmth: Float) {
    state.update { it.copy(readerWarmth = warmth) }
  }

  override fun setPaperTexture(texture: PaperTextureStyle) {
    state.update { it.copy(paperTexture = texture) }
  }

  override fun setPaperTextureIntensity(intensity: Float) {
    state.update { it.copy(paperTextureIntensity = intensity) }
  }
}
