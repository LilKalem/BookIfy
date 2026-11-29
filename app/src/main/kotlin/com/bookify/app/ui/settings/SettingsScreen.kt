package com.bookify.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bookify.app.R
import com.bookify.app.data.settings.AppSettings
import com.bookify.app.data.settings.AppThemeMode
import com.bookify.app.data.settings.PageLayoutPreference
import com.bookify.app.data.settings.PaperFilterMode
import com.bookify.app.domain.reader.PaperTextureStyle
import com.bookify.app.ui.reader.PageFlipSoundPlayer
import com.bookify.app.ui.theme.BookIfyTheme

@Composable
fun SettingsScreen(
  settings: AppSettings,
  onThemeSelected: (AppThemeMode) -> Unit,
  onPaperFilterSelected: (PaperFilterMode) -> Unit,
  onPageLayoutSelected: (PageLayoutPreference) -> Unit,
  modifier: Modifier = Modifier,
  onFlipSoundToggled: (Boolean) -> Unit = {},
  onPaperTextureSelected: (PaperTextureStyle) -> Unit = {},
) {
  val context = LocalContext.current
  val previewSoundPlayer = remember(context) { PageFlipSoundPlayer(context) }
  DisposableEffect(previewSoundPlayer) {
    onDispose { previewSoundPlayer.release() }
  }

  LazyColumn(
    modifier = modifier.fillMaxSize().statusBarsPadding(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Text(
        text = stringResource(R.string.settings_title),
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }

    item {
      SettingsSectionCard(
        title = stringResource(R.string.settings_section_appearance),
      ) {
        OptionChipGroup(
          label = stringResource(R.string.settings_theme_label),
          options =
            listOf(
              AppThemeMode.DARK to stringResource(R.string.settings_theme_dark),
              AppThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
              AppThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
            ),
          selected = settings.themeMode,
          onSelect = onThemeSelected,
        )
      }
    }

    item {
      SettingsSectionCard(
        title = stringResource(R.string.settings_section_reader),
      ) {
        OptionChipGroup(
          label = stringResource(R.string.settings_paper_label),
          options =
            listOf(
              PaperFilterMode.WARM_PARCHMENT to stringResource(R.string.settings_paper_warm),
              PaperFilterMode.NIGHT to stringResource(R.string.settings_paper_night),
              PaperFilterMode.ORIGINAL to stringResource(R.string.settings_paper_original),
            ),
          selected = settings.defaultPaperFilter,
          onSelect = onPaperFilterSelected,
        )

        Spacer(modifier = Modifier.height(16.dp))

        OptionChipGroup(
          label = stringResource(R.string.settings_layout_label),
          options =
            listOf(
              PageLayoutPreference.AUTO to stringResource(R.string.settings_layout_auto),
              PageLayoutPreference.SINGLE to stringResource(R.string.settings_layout_single),
              PageLayoutPreference.DOUBLE to stringResource(R.string.settings_layout_double),
            ),
          selected = settings.defaultPageLayout,
          onSelect = onPageLayoutSelected,
        )

        Spacer(modifier = Modifier.height(16.dp))

        OptionChipGroup(
          label = stringResource(R.string.settings_texture_label),
          options =
            listOf(
              PaperTextureStyle.NONE to stringResource(R.string.paper_texture_none),
              PaperTextureStyle.FINE_GRAIN to stringResource(R.string.paper_texture_fine_grain),
              PaperTextureStyle.COTTON_LAID to stringResource(R.string.paper_texture_cotton_laid),
              PaperTextureStyle.VINTAGE_LINEN to stringResource(R.string.paper_texture_vintage_linen),
            ),
          selected = settings.paperTexture,
          onSelect = onPaperTextureSelected,
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = stringResource(R.string.settings_flip_sound_label),
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = stringResource(R.string.settings_flip_sound_desc),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = settings.flipSoundEnabled,
            onCheckedChange = { enabled ->
              onFlipSoundToggled(enabled)
              if (enabled) {
                previewSoundPlayer.playFlipSound(enabled = true)
              }
            },
          )
        }
      }
    }

    item {
      SettingsSectionCard(
        title = stringResource(R.string.settings_section_about),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.tertiaryContainer,
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_book_open),
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(10.dp).size(22.dp),
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(R.string.app_name),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = stringResource(R.string.settings_version_label),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = stringResource(R.string.settings_privacy_note),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    item { Spacer(modifier = Modifier.height(72.dp)) }
  }
}

@Composable
private fun SettingsSectionCard(
  title: String,
  content: @Composable () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(10.dp))
      content()
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> OptionChipGroup(
  label: String,
  options: List<Pair<T, String>>,
  selected: T,
  onSelect: (T) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      options.forEach { (value, text) ->
        val isSelected = value == selected
        FilterChip(
          selected = isSelected,
          onClick = { onSelect(value) },
          modifier = Modifier.heightIn(min = 38.dp),
          shape = MaterialTheme.shapes.small,
          label = {
            Text(
              text = text,
              style = MaterialTheme.typography.labelMedium,
            )
          },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
              containerColor = MaterialTheme.colorScheme.surfaceContainer,
              labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
          border =
            FilterChipDefaults.filterChipBorder(
              enabled = true,
              selected = isSelected,
              borderColor = MaterialTheme.colorScheme.outlineVariant,
              selectedBorderColor = MaterialTheme.colorScheme.primary,
            ),
        )
      }
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenDarkPreview() {
  BookIfyTheme(themeMode = AppThemeMode.DARK) {
    Surface(color = MaterialTheme.colorScheme.background) {
      SettingsScreen(
        settings = AppSettings(),
        onThemeSelected = {},
        onPaperFilterSelected = {},
        onPageLayoutSelected = {},
      )
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenLightPreview() {
  BookIfyTheme(themeMode = AppThemeMode.LIGHT) {
    Surface(color = MaterialTheme.colorScheme.background) {
      SettingsScreen(
        settings = AppSettings(themeMode = AppThemeMode.LIGHT),
        onThemeSelected = {},
        onPaperFilterSelected = {},
        onPageLayoutSelected = {},
      )
    }
  }
}
