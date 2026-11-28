package com.bookify.app.data.pdf

import android.content.Context
import android.net.Uri
import com.bookify.app.domain.annotation.NormalizedRect
import com.bookify.app.domain.annotation.NormalizedWordBox
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.util.Collections
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface PageTextResult {
  data class Extracted(val words: List<NormalizedWordBox>) : PageTextResult

  data object ScannedOrEmpty : PageTextResult

  data class Failure(val reason: String) : PageTextResult
}

interface PdfTextExtractor {
  suspend fun extractWords(uriString: String, pageIndex: Int): PageTextResult
}

class PdfBoxTextExtractor(
  private val context: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PdfTextExtractor {

  private val cache =
    Collections.synchronizedMap(
      object : LinkedHashMap<Pair<String, Int>, PageTextResult>(32, 0.75f, true) {
        override fun removeEldestEntry(
          eldest: MutableMap.MutableEntry<Pair<String, Int>, PageTextResult>?,
        ): Boolean = size > 24
      },
    )

  override suspend fun extractWords(uriString: String, pageIndex: Int): PageTextResult =
    withContext(ioDispatcher) {
      val key = uriString to pageIndex
      cache[key]?.let { return@withContext it }

      val result =
        try {
          val uri = Uri.parse(uriString)
          context.contentResolver.openInputStream(uri)?.use { stream ->
            PDDocument.load(stream).use { doc ->
              if (pageIndex !in 0 until doc.numberOfPages) {
                return@use PageTextResult.Failure("Halaman $pageIndex di luar batas")
              }
              val pdPage = doc.getPage(pageIndex)
              val box = pdPage.cropBox ?: pdPage.mediaBox
              val rotation = ((pdPage.rotation % 360) + 360) % 360
              val pageWidth =
                if (rotation == 90 || rotation == 270) box.height else box.width
              val pageHeight =
                if (rotation == 90 || rotation == 270) box.width else box.height

              val positions = mutableListOf<TextPosition>()
              val stripper =
                object : PDFTextStripper() {
                  override fun writeString(
                    text: String?,
                    textPositions: MutableList<TextPosition>?,
                  ) {
                    if (textPositions != null) {
                      positions.addAll(textPositions)
                    }
                  }
                }.apply {
                  sortByPosition = true
                  startPage = pageIndex + 1
                  endPage = pageIndex + 1
                }
              stripper.getText(doc)

              val words = groupIntoNormalizedWords(positions, pageWidth, pageHeight)
              if (words.isEmpty()) {
                PageTextResult.ScannedOrEmpty
              } else {
                PageTextResult.Extracted(words)
              }
            }
          } ?: PageTextResult.Failure("File PDF tidak dapat dibuka")
        } catch (e: CancellationException) {
          throw e
        } catch (_: InvalidPasswordException) {
          PageTextResult.Failure("PDF terkunci password")
        } catch (e: Exception) {
          PageTextResult.Failure(e.message ?: "Gagal membaca teks halaman")
        }

      if (result !is PageTextResult.Failure) {
        cache[key] = result
      }
      result
    }

  private fun groupIntoNormalizedWords(
    positions: List<TextPosition>,
    pageWidth: Float,
    pageHeight: Float,
  ): List<NormalizedWordBox> {
    if (positions.isEmpty() || pageWidth <= 0f || pageHeight <= 0f) return emptyList()

    val words = mutableListOf<NormalizedWordBox>()
    val currentText = StringBuilder()
    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxX = 0f
    var maxY = 0f
    var prevEndX = 0f
    var prevBaseY = 0f
    var avgCharWidth = 4f

    fun flushWord() {
      val token = currentText.toString().trim()
      if (token.isNotEmpty() && maxX > minX && maxY > minY) {
        val rect =
          NormalizedRect(
            left = minX / pageWidth,
            top = minY / pageHeight,
            right = maxX / pageWidth,
            bottom = maxY / pageHeight,
          ).clamped()
        if (rect.right > rect.left && rect.bottom > rect.top) {
          words.add(NormalizedWordBox(text = token, rect = rect))
        }
      }
      currentText.clear()
      minX = Float.MAX_VALUE
      minY = Float.MAX_VALUE
      maxX = 0f
      maxY = 0f
    }

    for (pos in positions) {
      val ch = pos.unicode ?: continue
      if (ch.isBlank()) {
        flushWord()
        continue
      }

      val x = pos.xDirAdj
      val w = max(pos.widthDirAdj, 0.5f)
      val h = max(pos.heightDir, 1f)
      val top = pos.yDirAdj - h
      val bottom = pos.yDirAdj + h * 0.22f

      if (currentText.isNotEmpty()) {
        val sameLine = abs(pos.yDirAdj - prevBaseY) <= h * 0.65f
        val gap = x - prevEndX
        val wordBreak = !sameLine || gap > avgCharWidth * 0.45f || gap < -avgCharWidth
        if (wordBreak) {
          flushWord()
        }
      }

      currentText.append(ch)
      minX = min(minX, x)
      minY = min(minY, top)
      maxX = max(maxX, x + w)
      maxY = max(maxY, bottom)
      prevEndX = x + w
      prevBaseY = pos.yDirAdj
      avgCharWidth = (avgCharWidth + w) * 0.5f
    }
    flushWord()

    return words.toList()
  }
}
