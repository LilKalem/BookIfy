package com.bookify.app.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.bookify.app.domain.reader.PageDimensions
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface PdfPageSession : AutoCloseable {
  val pageCount: Int

  suspend fun loadPageDimensions(): List<PageDimensions>

  suspend fun renderPage(pageIndex: Int, targetWidthPx: Int, scaleBucket: Int): Bitmap

  suspend fun renderThumbnail(pageIndex: Int): Bitmap
}

sealed interface PdfSessionOpenResult {
  data class Success(val session: PdfPageSession) : PdfSessionOpenResult

  data class Failure(val error: PdfOpenError) : PdfSessionOpenResult
}

interface PdfPageEngine {
  suspend fun openSession(uriString: String): PdfSessionOpenResult
}

class AndroidPdfPageEngine(
  private val context: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PdfPageEngine {
  override suspend fun openSession(uriString: String): PdfSessionOpenResult =
    withContext(ioDispatcher) {
      try {
        val uri = Uri.parse(uriString)
        val pfd =
          context.contentResolver.openFileDescriptor(uri, "r")
            ?: return@withContext PdfSessionOpenResult.Failure(PdfOpenError.FileNotFound)

        try {
          val renderer = PdfRenderer(pfd)
          if (renderer.pageCount <= 0) {
            renderer.close()
            pfd.close()
            return@withContext PdfSessionOpenResult.Failure(PdfOpenError.EmptyDocument)
          }
          PdfSessionOpenResult.Success(
            AndroidPdfPageSession(
              descriptor = pfd,
              renderer = renderer,
              ioDispatcher = ioDispatcher,
            ),
          )
        } catch (e: CancellationException) {
          pfd.close()
          throw e
        } catch (_: SecurityException) {
          pfd.close()
          PdfSessionOpenResult.Failure(PdfOpenError.PasswordProtected)
        } catch (e: IOException) {
          pfd.close()
          PdfSessionOpenResult.Failure(PdfOpenError.IoFailure(e.message))
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: SecurityException) {
        PdfSessionOpenResult.Failure(PdfOpenError.PermissionRevoked)
      } catch (_: FileNotFoundException) {
        PdfSessionOpenResult.Failure(PdfOpenError.FileNotFound)
      } catch (e: IOException) {
        PdfSessionOpenResult.Failure(PdfOpenError.IoFailure(e.message))
      } catch (e: IllegalArgumentException) {
        PdfSessionOpenResult.Failure(PdfOpenError.InvalidFormat)
      }
    }
}

private data class PageCacheKey(
  val pageIndex: Int,
  val targetWidthPx: Int,
  val scaleBucket: Int,
)

private class AndroidPdfPageSession(
  private val descriptor: ParcelFileDescriptor,
  private val renderer: PdfRenderer,
  private val ioDispatcher: CoroutineDispatcher,
) : PdfPageSession {

  override val pageCount: Int = renderer.pageCount

  private val mutex = Mutex()
  private val nativeLock = Any()
  @Volatile private var closed = false
  private var cachedDimensions: List<PageDimensions>? = null

  private val bitmapCache: LruCache<PageCacheKey, Bitmap> =
    object : LruCache<PageCacheKey, Bitmap>(calculateCacheSizeKb()) {
      override fun sizeOf(key: PageCacheKey, value: Bitmap): Int =
        (value.byteCount / 1024).coerceAtLeast(1)
    }

  override suspend fun loadPageDimensions(): List<PageDimensions> =
    withContext(ioDispatcher) {
      cachedDimensions?.let { return@withContext it }
      mutex.withLock {
        check(!closed) { "PdfPageSession is closed" }
        cachedDimensions?.let { return@withLock it }
        val result =
          synchronized(nativeLock) {
            check(!closed) { "PdfPageSession is closed" }
            (0 until pageCount).map { idx ->
              renderer.openPage(idx).use { page ->
                PageDimensions(pageIndex = idx, width = page.width, height = page.height)
              }
            }
          }
        cachedDimensions = result
        result
      }
    }

  override suspend fun renderPage(
    pageIndex: Int,
    targetWidthPx: Int,
    scaleBucket: Int,
  ): Bitmap =
    withContext(ioDispatcher) {
      val bucket = scaleBucket.coerceIn(1, 3)
      val normalizedWidth = ((targetWidthPx.coerceIn(240, 1440) + 63) / 64) * 64
      val key = PageCacheKey(pageIndex, normalizedWidth, bucket)
      bitmapCache.get(key)?.let { cached ->
        if (!cached.isRecycled) return@withContext cached
      }

      mutex.withLock {
        check(!closed) { "PdfPageSession is closed" }
        bitmapCache.get(key)?.let { cached ->
          if (!cached.isRecycled) return@withLock cached
        }
        val bitmap = renderInternal(pageIndex, normalizedWidth * bucket)
        bitmapCache.put(key, bitmap)
        bitmap
      }
    }

  override suspend fun renderThumbnail(pageIndex: Int): Bitmap =
    withContext(ioDispatcher) {
      val key = PageCacheKey(pageIndex, 160, 1)
      bitmapCache.get(key)?.let { cached ->
        if (!cached.isRecycled) return@withContext cached
      }

      mutex.withLock {
        check(!closed) { "PdfPageSession is closed" }
        bitmapCache.get(key)?.let { cached ->
          if (!cached.isRecycled) return@withLock cached
        }
        val bitmap = renderInternal(pageIndex, 160)
        bitmapCache.put(key, bitmap)
        bitmap
      }
    }

  private fun renderInternal(pageIndex: Int, desiredWidthPx: Int): Bitmap {
    require(pageIndex in 0 until pageCount) { "Invalid page index $pageIndex of $pageCount" }
    return synchronized(nativeLock) {
      check(!closed) { "PdfPageSession is closed" }
      renderer.openPage(pageIndex).use { page ->
        val safeW = page.width.coerceAtLeast(1)
        val safeH = page.height.coerceAtLeast(1)
        val ratio = safeH.toFloat() / safeW.toFloat()

        var outW = desiredWidthPx.coerceIn(80, MAX_BITMAP_EDGE_PX)
        var outH = (outW * ratio).roundToInt().coerceAtLeast(80)
        if (outH > MAX_BITMAP_EDGE_PX) {
          outH = MAX_BITMAP_EDGE_PX
          outW = (outH / ratio).roundToInt().coerceAtLeast(80)
        }

        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
      }
    }
  }

  override fun close() {
    synchronized(nativeLock) {
      if (!closed) {
        closed = true
        bitmapCache.evictAll()
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
      }
    }
  }

  companion object {
    private const val MAX_BITMAP_EDGE_PX = 2200

    private fun calculateCacheSizeKb(): Int {
      val maxMemKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
      return minOf(maxMemKb / 8, 48 * 1024).coerceAtLeast(8 * 1024)
    }
  }
}
