package com.iread.app.import

import android.net.Uri
import com.iread.core.data.usecase.RelinkBookUseCase
import com.iread.core.data.usecase.RelinkOutcome
import com.iread.core.storage.UriPermissionStore
import com.iread.feature.bookshelf.ShelfRelinkPort

class RelinkBookAction(
    private val useCase: RelinkBookUseCase,
    private val permissions: UriPermissionStore,
) : ShelfRelinkPort {

    override suspend fun relink(bookId: String, uri: String): RelinkOutcome {
        permissions.takePersistableRead(Uri.parse(uri))
        return useCase.relink(bookId = bookId, newUri = uri)
    }
}
