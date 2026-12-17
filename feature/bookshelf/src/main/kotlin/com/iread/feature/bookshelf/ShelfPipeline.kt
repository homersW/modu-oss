package com.iread.feature.bookshelf

import com.iread.core.model.Book
import com.iread.core.model.Group
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

internal object ShelfPipeline {

    data class Data(
        val groups: List<Group> = emptyList(),
        val books: List<Book> = emptyList(),
    )

    data class Inputs(
        val data: Data,
        val groupFilter: String?,
        val sort: ShelfSort,
        val query: String,
    )

    data class View(
        val groups: List<Group>,
        val content: ShelfContent,
        val applyingQuery: String,
    )

    fun inputs(
        groupId: Flow<String?>,
        sort: Flow<ShelfSort>,
        query: Flow<String>,
        data: Flow<Data>,
    ): Flow<Inputs> = combine(
        groupId.distinctUntilChanged(),
        sort.distinctUntilChanged(),
        query,
        data,
    ) { group, sortOrder, keyword, current ->
        Inputs(data = current, groupFilter = group, sort = sortOrder, query = keyword)
    }.distinctUntilChanged()

    fun view(inputs: Inputs): View = View(
        groups = inputs.data.groups,
        content = ShelfComposer.compose(
            groups = inputs.data.groups,
            books = inputs.data.books,
            query = inputs.query,
            groupFilter = inputs.groupFilter,
            sort = inputs.sort,
        ),
        applyingQuery = inputs.query,
    )
}
