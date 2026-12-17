package com.iread.app.navigation

import androidx.navigation.NavGraphBuilder
import com.iread.app.IReadApplication
import com.iread.core.storage.DirEntry

internal fun fileManagerTabItem(): TabItem? = null

@Suppress("UNUSED_PARAMETER")
internal fun NavGraphBuilder.fileManagerDestination(
    app: IReadApplication,
    onOpenBook: (String) -> Unit,
    onImportFile: (DirEntry) -> Unit,
    onImportFiles: (List<DirEntry>) -> Unit,
    onOpenExternally: (DirEntry) -> Unit,
    onShare: (List<DirEntry>) -> Unit,
) = Unit
