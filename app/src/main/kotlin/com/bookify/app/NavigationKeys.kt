package com.bookify.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object BookshelfKey : NavKey

@Serializable
data object SettingsKey : NavKey

@Serializable
data class ReaderKey(val bookId: Long) : NavKey
