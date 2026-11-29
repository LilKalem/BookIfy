package com.bookify.app.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bookify.app.R
import com.bookify.app.data.settings.PaperFilterMode
import com.bookify.app.domain.reader.PaperTextureStyle
import com.bookify.app.domain.reader.ReaderDisplayMath
import kotlin.math.roundToInt

/**
 * In-window reader display sheet controlling paper filter, hybrid brightness/extra-dim, sepia
 * warmth, and procedural paper texture + intensity with live preview over the book canvas.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderDisplaySheet(
  visible: Boolean,
  paperFilter: PaperFilterMode,
  readerBrightness: Float?,
  readerWarmth: Float,
  paperTexture: PaperTextureStyle,
  paperTextureIntensity: Float,
  onSelectPaperFilter: (PaperFilterMode) -> Unit,
  onBrightnessChange: (Float?) -> Unit,
  onWarmthChange: (Float) -> Unit,
  onSelectPaperTexture: (PaperTextureStyle) -> Unit,
  onTextureIntensityChange: (Float) -> Unit,
  onReset: () -> Unit,
  onDismiss: () -> Unit,
) {
  BackHandler(enabled = visible) {
    onDismiss()
  }

  Box(modifier = Modifier.fillMaxSize()) {
    AnimatedVisibility(
      visible = visible,
      enter = fadeIn(tween(160)),
      exit = fadeOut(tween(140)),
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            // Light scrim keeps the PDF page clearly visible while tweaking sliders live
            .background(Color.Black.copy(alpha = 0.22f))
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = onDismiss,
            ),
      )
    }

    AnimatedVisibility(
      visible = visible,
      enter =
        slideInVertically(
          animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
          initialOffsetY = { it },
        ),
      exit =
        slideOutVertically(
          animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
          targetOffsetY = { it },
        ),
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      Surface(
        modifier =
          Modifier.fillMaxWidth()
            .statusBarsPadding()
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = {},
            ),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
        shadowElevation = 12.dp,
      ) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .navigationBarsPadding()
              .padding(horizontal = 18.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier.width(36.dp)
                  .height(4.dp)
                  .clip(RoundedCornerShape(2.dp))
                  .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.reader_display_title),
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onReset) {
              Text(
                text = stringResource(R.string.reader_display_reset),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
              Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.action_close),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
            }
          }

          // 1. Paper Filter
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = stringResource(R.string.settings_paper_label),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf(
                PaperFilterMode.WARM_PARCHMENT to stringResource(R.string.settings_paper_warm),
                PaperFilterMode.NIGHT to stringResource(R.string.settings_paper_night),
                PaperFilterMode.ORIGINAL to stringResource(R.string.settings_paper_original),
              ).forEach { (mode, label) ->
                DisplayOptionChip(
                  label = label,
                  selected = paperFilter == mode,
                  onClick = { onSelectPaperFilter(mode) },
                )
              }
            }
          }

          // 2. Hybrid Brightness (Window + Extra Dim below 20%)
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val isSystem = readerBrightness == null
            val pct = ((readerBrightness ?: 0.5f) * 100f).roundToInt()
            val statusLabel =
              when {
                isSystem -> stringResource(R.string.reader_display_brightness_auto)
                readerBrightness < ReaderDisplayMath.EXTRA_DIM_THRESHOLD ->
                  stringResource(R.string.reader_display_brightness_extra_dim, pct)
                else -> "$pct%"
              }
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column {
                Text(
                  text = stringResource(R.string.reader_display_brightness),
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = statusLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              DisplayOptionChip(
                label = stringResource(R.string.reader_display_brightness_system),
                selected = isSystem,
                onClick = {
                  if (isSystem) {
                    onBrightnessChange(0.55f)
                  } else {
                    onBrightnessChange(null)
                  }
                },
              )
            }
            Slider(
              value = readerBrightness ?: 0.55f,
              onValueChange = { onBrightnessChange(it) },
              valueRange = 0f..1f,
              colors =
                SliderDefaults.colors(
                  thumbColor = MaterialTheme.colorScheme.primary,
                  activeTrackColor = MaterialTheme.colorScheme.primary,
                  inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
            )
          }

          // 3. Sepia / Warmth Slider
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(R.string.reader_display_warmth),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "${(readerWarmth.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Slider(
              value = readerWarmth.coerceIn(0f, 1f),
              onValueChange = onWarmthChange,
              valueRange = 0f..1f,
              colors =
                SliderDefaults.colors(
                  thumbColor = MaterialTheme.colorScheme.primary,
                  activeTrackColor = MaterialTheme.colorScheme.primary,
                  inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
            )
          }

          // 4. Customizable Paper Texture + Intensity
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = stringResource(R.string.reader_display_texture),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf(
                PaperTextureStyle.NONE to stringResource(R.string.paper_texture_none),
                PaperTextureStyle.FINE_GRAIN to stringResource(R.string.paper_texture_fine_grain),
                PaperTextureStyle.COTTON_LAID to stringResource(R.string.paper_texture_cotton_laid),
                PaperTextureStyle.VINTAGE_LINEN to stringResource(R.string.paper_texture_vintage_linen),
              ).forEach { (style, label) ->
                DisplayOptionChip(
                  label = label,
                  selected = paperTexture == style,
                  onClick = { onSelectPaperTexture(style) },
                )
              }
            }

            if (paperTexture != PaperTextureStyle.NONE) {
              Spacer(modifier = Modifier.height(2.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = stringResource(R.string.reader_display_texture_intensity),
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = "${(paperTextureIntensity.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Slider(
                value = paperTextureIntensity.coerceIn(0f, 1f),
                onValueChange = onTextureIntensityChange,
                valueRange = 0.05f..1f,
                colors =
                  SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                  ),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DisplayOptionChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    modifier = Modifier.heightIn(min = 38.dp),
    shape = MaterialTheme.shapes.small,
    label = {
      Text(
        text = label,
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
        selected = selected,
        borderColor = MaterialTheme.colorScheme.outlineVariant,
        selectedBorderColor = MaterialTheme.colorScheme.primary,
      ),
  )
}
