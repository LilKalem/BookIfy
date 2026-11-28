package com.bookify.app.ui.reader.annotation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bookify.app.R
import com.bookify.app.domain.annotation.StickyNoteAnnotation
import com.bookify.app.domain.annotation.StickyNoteColor
import com.bookify.app.domain.annotation.StickyNoteSize

sealed interface StickyNoteEditorTarget {
  data class Create(
    val pageIndex: Int,
    val normX: Float,
    val normY: Float,
    val defaultColor: StickyNoteColor,
    val defaultSize: StickyNoteSize,
  ) : StickyNoteEditorTarget

  data class Edit(val note: StickyNoteAnnotation) : StickyNoteEditorTarget
}

/**
 * In-window bottom sheet hosted directly inside the main Activity window (instead of Material3's
 * separate Dialog-backed ModalBottomSheet). This avoids Dialog-window `ADJUST_RESIZE` snaps and
 * AnchoredDraggable re-anchoring jitter so the sheet glides in 60/120Hz lockstep with Android's
 * native IME animation.
 */
@Composable
fun StickyNoteDialogSheet(
  target: StickyNoteEditorTarget?,
  onDismiss: () -> Unit,
  onSaveNew: (pageIndex: Int, title: String, body: String, normX: Float, normY: Float, color: StickyNoteColor, size: StickyNoteSize) -> Unit,
  onSaveEdit: (note: StickyNoteAnnotation, title: String, body: String, color: StickyNoteColor, size: StickyNoteSize) -> Unit,
  onDelete: (Long) -> Unit,
) {
  var retainedTarget by remember { mutableStateOf<StickyNoteEditorTarget?>(null) }
  if (target != null) {
    retainedTarget = target
  }
  val activeTarget = target ?: retainedTarget
  val isVisible = target != null

  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

  fun dismissCleanly() {
    focusManager.clearFocus(force = true)
    keyboardController?.hide()
    onDismiss()
  }

  BackHandler(enabled = isVisible) {
    dismissCleanly()
  }

  Box(modifier = Modifier.fillMaxSize()) {
    AnimatedVisibility(
      visible = isVisible,
      enter = fadeIn(animationSpec = tween(durationMillis = 180)),
      exit = fadeOut(animationSpec = tween(durationMillis = 150)),
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = ::dismissCleanly,
            ),
      )
    }

    AnimatedVisibility(
      visible = isVisible,
      enter =
        slideInVertically(
          animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
          initialOffsetY = { it },
        ),
      exit =
        slideOutVertically(
          animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
          targetOffsetY = { it },
        ),
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      if (activeTarget != null) {
        StickyNoteEditorCard(
          target = activeTarget,
          onDismiss = ::dismissCleanly,
          onSaveNew = { pageIndex, title, body, normX, normY, color, size ->
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            onSaveNew(pageIndex, title, body, normX, normY, color, size)
            onDismiss()
          },
          onSaveEdit = { note, title, body, color, size ->
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            onSaveEdit(note, title, body, color, size)
            onDismiss()
          },
          onDelete = { noteId ->
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            onDelete(noteId)
            onDismiss()
          },
        )
      }
    }
  }
}

@Composable
private fun StickyNoteEditorCard(
  target: StickyNoteEditorTarget,
  onDismiss: () -> Unit,
  onSaveNew: (pageIndex: Int, title: String, body: String, normX: Float, normY: Float, color: StickyNoteColor, size: StickyNoteSize) -> Unit,
  onSaveEdit: (note: StickyNoteAnnotation, title: String, body: String, color: StickyNoteColor, size: StickyNoteSize) -> Unit,
  onDelete: (Long) -> Unit,
) {
  val initialTitle = (target as? StickyNoteEditorTarget.Edit)?.note?.title.orEmpty()
  val initialBody = (target as? StickyNoteEditorTarget.Edit)?.note?.body.orEmpty()
  val initialColor =
    when (target) {
      is StickyNoteEditorTarget.Create -> target.defaultColor
      is StickyNoteEditorTarget.Edit -> target.note.color
    }
  val initialSize =
    when (target) {
      is StickyNoteEditorTarget.Create -> target.defaultSize
      is StickyNoteEditorTarget.Edit -> target.note.size
    }

  var title by remember(target) { mutableStateOf(initialTitle) }
  var body by remember(target) { mutableStateOf(initialBody) }
  var selectedColor by remember(target) { mutableStateOf(initialColor) }
  var selectedSize by remember(target) { mutableStateOf(initialSize) }
  var showTitleError by remember(target) { mutableStateOf(false) }

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .statusBarsPadding()
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {},
        ),
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    tonalElevation = 3.dp,
    shadowElevation = 12.dp,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
          .padding(horizontal = 18.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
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

      Text(
        text =
          if (target is StickyNoteEditorTarget.Create) {
            stringResource(R.string.reader_sticky_new_title)
          } else {
            stringResource(R.string.reader_sticky_edit_title)
          },
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )

      OutlinedTextField(
        value = title,
        onValueChange = {
          title = it
          if (it.isNotBlank()) showTitleError = false
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        isError = showTitleError,
        label = {
          Text(
            text = stringResource(R.string.reader_sticky_field_title),
            style = MaterialTheme.typography.labelMedium,
          )
        },
        supportingText =
          if (showTitleError) {
            { Text(text = stringResource(R.string.reader_sticky_title_error)) }
          } else {
            null
          },
      )

      OutlinedTextField(
        value = body,
        onValueChange = { body = it },
        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
        minLines = 3,
        maxLines = 5,
        shape = MaterialTheme.shapes.medium,
        textStyle = MaterialTheme.typography.bodyMedium,
        label = {
          Text(
            text = stringResource(R.string.reader_sticky_field_body),
            style = MaterialTheme.typography.labelMedium,
          )
        },
      )

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = stringResource(R.string.reader_sticky_color_label),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          val activeRingColor = MaterialTheme.colorScheme.onSurface
          StickyNoteColor.entries.forEach { colorOption ->
            val isSelected = colorOption == selectedColor
            Box(
              modifier =
                Modifier.size(width = 50.dp, height = 34.dp)
                  .clip(MaterialTheme.shapes.small)
                  .clickable { selectedColor = colorOption }
                  .padding(3.dp),
            ) {
              Box(
                modifier =
                  Modifier.fillMaxSize().drawWithCache {
                    val tipW = size.height * 0.45f
                    val path = Path().apply {
                      moveTo(0f, 0f)
                      lineTo(size.width - tipW, 0f)
                      lineTo(size.width, size.height * 0.5f)
                      lineTo(size.width - tipW, size.height)
                      lineTo(0f, size.height)
                      close()
                    }
                    val fillColor = Color(colorOption.surfaceArgb)
                    val strokeColor = if (isSelected) activeRingColor else Color(colorOption.headerArgb)
                    val strokeWidth = if (isSelected) 2.5.dp.toPx() else 1.dp.toPx()
                    onDrawBehind {
                      drawPath(path = path, color = fillColor)
                      drawPath(
                        path = path,
                        color = strokeColor,
                        style = Stroke(width = strokeWidth),
                      )
                    }
                  },
              )
            }
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = stringResource(R.string.reader_sticky_size_label),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          StickyNoteSize.entries.forEach { sizeOption ->
            val label =
              when (sizeOption) {
                StickyNoteSize.COMPACT -> stringResource(R.string.reader_sticky_size_compact)
                StickyNoteSize.MEDIUM -> stringResource(R.string.reader_sticky_size_medium)
              }
            val selected = sizeOption == selectedSize
            FilterChip(
              selected = selected,
              onClick = { selectedSize = sizeOption },
              modifier = Modifier.heightIn(min = 38.dp),
              shape = MaterialTheme.shapes.small,
              label = { Text(label, style = MaterialTheme.typography.labelMedium) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (target is StickyNoteEditorTarget.Edit) {
          TextButton(onClick = { onDelete(target.note.id) }) {
            Text(
              text = stringResource(R.string.action_delete),
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.labelLarge,
            )
          }
        } else {
          Spacer(modifier = Modifier.size(1.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onDismiss,
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          ) {
            Text(stringResource(R.string.action_cancel), style = MaterialTheme.typography.labelLarge)
          }
          Button(
            onClick = {
              if (title.isBlank()) {
                showTitleError = true
                return@Button
              }
              when (target) {
                is StickyNoteEditorTarget.Create ->
                  onSaveNew(
                    target.pageIndex,
                    title,
                    body,
                    target.normX,
                    target.normY,
                    selectedColor,
                    selectedSize,
                  )
                is StickyNoteEditorTarget.Edit ->
                  onSaveEdit(target.note, title, body, selectedColor, selectedSize)
              }
            },
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              ),
          ) {
            Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }
  }
}
