package com.bookify.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.bookify.app.R
import com.bookify.app.data.pdf.PdfOpenError

@Composable
fun PdfOpenError.toUserMessage(): String =
  when (this) {
    PdfOpenError.InvalidFormat -> stringResource(R.string.error_pdf_invalid)
    PdfOpenError.PasswordProtected -> stringResource(R.string.error_pdf_password)
    PdfOpenError.EmptyDocument -> stringResource(R.string.error_pdf_empty)
    PdfOpenError.PermissionRevoked -> stringResource(R.string.error_pdf_permission)
    PdfOpenError.FileNotFound -> stringResource(R.string.error_pdf_not_found)
    is PdfOpenError.IoFailure ->
      stringResource(R.string.error_pdf_io, detail ?: "I/O error")
  }
