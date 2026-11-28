package com.bookify.app.data.pdf

sealed interface PdfOpenError {
  data object InvalidFormat : PdfOpenError

  data object PasswordProtected : PdfOpenError

  data object EmptyDocument : PdfOpenError

  data object PermissionRevoked : PdfOpenError

  data object FileNotFound : PdfOpenError

  data class IoFailure(val detail: String?) : PdfOpenError
}

data class InspectedPdf(
  val uriString: String,
  val title: String,
  val pageCount: Int,
  val fileSizeBytes: Long,
  val coverPath: String?,
)

sealed interface PdfInspectResult {
  data class Success(val pdf: InspectedPdf) : PdfInspectResult

  data class Failure(val error: PdfOpenError) : PdfInspectResult
}
