package com.bookify.app.data.settings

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
)
