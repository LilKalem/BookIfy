package com.bookify.app.data.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface PdfDocumentInspector {
  suspend fun inspectAndCacheCover(uriString: String): PdfInspectResult

  suspend fun isUriAccessible(uriString: String): Boolean
}

class AndroidPdfDocumentInspector(
  private val context: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PdfDocumentInspector {

  override suspend fun inspectAndCacheCover(uriString: String): PdfInspectResult =
    withContext(ioDispatcher) {
      val uri =
        try {
          Uri.parse(uriString)
        } catch (e: Exception) {
          if (e is CancellationException) throw e
          return@withContext PdfInspectResult.Failure(PdfOpenError.InvalidFormat)
        }

      tryPersistReadPermission(uri)

      if (!hasPdfMagicHeader(uri)) {
        return@withContext PdfInspectResult.Failure(PdfOpenError.InvalidFormat)
      }

      val (displayName, sizeBytes) = queryMetadata(uri)
      val cleanTitle =
        (displayName ?: "Dokumen PDF")
          .removeSuffix(".pdf")
          .removeSuffix(".PDF")
          .ifBlank { "Dokumen PDF" }

      try {
        val descriptor =
          context.contentResolver.openFileDescriptor(uri, "r")
            ?: return@withContext PdfInspectResult.Failure(PdfOpenError.FileNotFound)

        descriptor.use { pfd ->
          PdfRenderer(pfd).use { renderer ->
            val count = renderer.pageCount
            if (count <= 0) {
              return@withContext PdfInspectResult.Failure(PdfOpenError.EmptyDocument)
            }

            val coverPath = renderAndSaveCover(renderer, uriString)
            PdfInspectResult.Success(
              InspectedPdf(
                uriString = uriString,
                title = cleanTitle,
                pageCount = count,
                fileSizeBytes = sizeBytes,
                coverPath = coverPath,
              ),
            )
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: SecurityException) {
        PdfInspectResult.Failure(PdfOpenError.PasswordProtected)
      } catch (_: FileNotFoundException) {
        PdfInspectResult.Failure(PdfOpenError.FileNotFound)
      } catch (e: IOException) {
        PdfInspectResult.Failure(PdfOpenError.IoFailure(e.message))
      } catch (e: Exception) {
        PdfInspectResult.Failure(PdfOpenError.IoFailure(e.message))
      }
    }

  override suspend fun isUriAccessible(uriString: String): Boolean =
    withContext(ioDispatcher) {
      try {
        val uri = Uri.parse(uriString)
        context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
      } catch (e: CancellationException) {
        throw e
      } catch (_: SecurityException) {
        false
      } catch (_: FileNotFoundException) {
        false
      } catch (_: IOException) {
        false
      } catch (_: IllegalArgumentException) {
        false
      }
    }

  private fun tryPersistReadPermission(uri: Uri) {
    try {
      context.contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    } catch (_: SecurityException) {
      // Some document providers do not grant persistable permissions; immediate read may still work.
    } catch (_: UnsupportedOperationException) {
      // Provider does not support persistable permissions.
    }
  }

  private fun hasPdfMagicHeader(uri: Uri): Boolean =
    try {
      context.contentResolver.openInputStream(uri)?.use { input ->
        val header = ByteArray(16)
        val read = input.read(header)
        if (read < 5) return false
        val text = String(header, 0, read, Charsets.US_ASCII)
        text.trimStart().startsWith("%PDF-")
      } ?: false
    } catch (_: SecurityException) {
      false
    } catch (_: FileNotFoundException) {
      false
    } catch (_: IOException) {
      false
    }

  private fun queryMetadata(uri: Uri): Pair<String?, Long> {
    var name: String? = null
    var size = 0L
    try {
      context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        null,
        null,
        null,
      )?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (nameIdx >= 0) name = cursor.getString(nameIdx)
          if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
        }
      }
    } catch (_: Exception) {
      // Metadata query is best-effort.
    }
    return name to size
  }

  private fun renderAndSaveCover(renderer: PdfRenderer, uriString: String): String? {
    return try {
      val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
      val file = File(coversDir, "cover_${System.currentTimeMillis()}_${uriString.hashCode()}.jpg")
      renderer.openPage(0).use { page ->
        val ratio =
          if (page.width > 0 && page.height > 0) {
            page.height.toFloat() / page.width.toFloat()
          } else {
            1.414f
          }
        val targetWidth = 360
        val targetHeight = (targetWidth * ratio).roundToInt().coerceIn(120, 720)
        val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        FileOutputStream(file).use { out ->
          bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        }
        bitmap.recycle()
      }
      file.absolutePath
    } catch (_: Exception) {
      null
    }
  }
}
