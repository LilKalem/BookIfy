package com.bookify.app.ui.reader

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bookify.app.R
import com.bookify.app.domain.reader.PageDimensions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageThumbnailSheet(
  pageDimensions: List<PageDimensions>,
  currentPageIndex: Int,
  thumbnailBitmaps: Map<Int, Bitmap>,
  onRequestThumbnail: (Int) -> Unit,
  onSelectPage: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().navigationBarsPadding().heightIn(max = 520.dp),
    ) {
      Text(
        text = stringResource(R.string.reader_thumbnails_title),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
      )

      LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 96.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(items = pageDimensions, key = { it.pageIndex }) { dim ->
          val isActive = dim.pageIndex == currentPageIndex
          val thumb = thumbnailBitmaps[dim.pageIndex]

          LaunchedEffect(dim.pageIndex) {
            if (thumb == null) {
              onRequestThumbnail(dim.pageIndex)
            }
          }

          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .aspectRatio(dim.aspectRatio.coerceIn(0.55f, 1.4f))
                .clickable {
                  onSelectPage(dim.pageIndex)
                  onDismiss()
                },
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border =
              if (isActive) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
              } else {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
              },
          ) {
            Box(modifier = Modifier.fillMaxSize()) {
              if (thumb != null && !thumb.isRecycled) {
                Image(
                  bitmap = thumb.asImageBitmap(),
                  contentDescription = stringResource(R.string.reader_page_indicator, dim.pageIndex + 1, pageDimensions.size),
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize(),
                )
              } else {
                Box(
                  modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer),
                )
              }

              Surface(
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                shape = RoundedCornerShape(4.dp),
                color =
                  if (isActive) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    Color.Black.copy(alpha = 0.68f)
                  },
              ) {
                Text(
                  text = "${dim.pageIndex + 1}",
                  style = MaterialTheme.typography.labelSmall,
                  color =
                    if (isActive) {
                      MaterialTheme.colorScheme.onPrimary
                    } else {
                      Color.White
                    },
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
