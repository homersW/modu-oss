package com.iread.app.import

import android.net.Uri
import com.iread.core.data.policy.ShelfPolicy
import com.iread.core.data.usecase.ImportBookUseCase
import com.iread.core.data.usecase.ImportOutcome
import com.iread.core.data.usecase.ImportPreparation
import com.iread.core.data.usecase.ImportProgress
import com.iread.core.storage.UriPermissionStore

interface ImportPort {

    suspend fun prepareBook(
        uri: String,

        force: Boolean = false,
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportPreparation

    suspend fun settleBook(
        preparation: ImportPreparation,
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportOutcome
}

/** 书籍导入入口：解析、判重并写入书库。 */
class BookImporter(
    private val useCase: ImportBookUseCase,
    private val permissions: UriPermissionStore,
) : ImportPort {

    suspend fun importBook(
        uri: String,
        categoryId: String = ShelfPolicy.DEFAULT_CATEGORY_ID,
        force: Boolean = false,
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportOutcome {
        takePermission(uri)
        return useCase.import(uri = uri, categoryId = categoryId, force = force, onProgress = onProgress)
    }

    override suspend fun prepareBook(
        uri: String,
        force: Boolean,
        onProgress: (ImportProgress) -> Unit,
    ): ImportPreparation {

        takePermission(uri)
        return useCase.prepare(uri = uri, force = force, onProgress = onProgress)
    }

    override suspend fun settleBook(
        preparation: ImportPreparation,
        onProgress: (ImportProgress) -> Unit,
    ): ImportOutcome = useCase.settle(preparation, onProgress)

    fun takePermission(uri: String) {
        permissions.takePersistableRead(Uri.parse(uri))
    }
}
