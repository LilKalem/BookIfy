package com.bookify.app.data.settings

import com.bookify.app.domain.reader.PaperTextureStyle
import com.bookify.app.domain.reader.ReaderDisplayMath

enum class AppThemeMode {
  DARK,
  LIGHT,
  SYSTEM,
}

enum class PaperFilterMode {
  WARM_PARCHMENT,
  NIGHT,
  ORIGINAL,
}

enum class PageLayoutPreference {
  AUTO,
  SINGLE,
  DOUBLE,
}

data class AppSettings(
  val themeMode: AppThemeMode = AppThemeMode.DARK,
  val defaultPaperFilter: PaperFilterMode = PaperFilterMode.WARM_PARCHMENT,
  val defaultPageLayout: PageLayoutPreference = PageLayoutPreference.AUTO,
  val flipSoundEnabled: Boolean = true,
  val readerBrightness: Float? = null,
  val readerWarmth: Float = 0f,
  val paperTexture: PaperTextureStyle = PaperTextureStyle.FINE_GRAIN,
  val paperTextureIntensity: Float = ReaderDisplayMath.DEFAULT_TEXTURE_INTENSITY,
)
