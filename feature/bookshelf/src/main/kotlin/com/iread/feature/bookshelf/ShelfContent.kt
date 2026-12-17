package com.iread.feature.bookshelf

import com.iread.core.data.policy.ShelfPolicy
import com.iread.core.model.Book
import com.iread.core.model.Group

enum class ShelfViewMode {
    GRID,
    LIST,
    ;

    companion object {
        fun fromPref(value: String?): ShelfViewMode = entries.firstOrNull { it.name == value } ?: GRID
    }
}

sealed interface ShelfItem {

    data class GroupCard(val group: Group, val covers: List<Book>) : ShelfItem

    data class BookCard(val book: Book) : ShelfItem
}

internal fun scrollTargetIndex(items: List<ShelfItem>, bookId: String): Int =
    items.indexOfFirst { it is ShelfItem.BookCard && it.book.id == bookId }

data class ShelfContent(
    val items: List<ShelfItem> = emptyList(),

    val matchCount: Int = 0,
    val groupCount: Int = 0,

    val isEmpty: Boolean = true,

    val hasNoMatch: Boolean = false,
) {
    companion object {
        val Empty = ShelfContent()
    }
}

object ShelfComposer {

    const val MAX_GROUP_COVERS = 4

    internal fun bookOrder(sort: ShelfSort): Comparator<Book> = compareByDescending<Book> { it.pinned }
        .then(
            when (sort) {

                ShelfSort.ADDED_TIME -> compareByDescending { it.createdAt }

                ShelfSort.LAST_READ -> compareByDescending { it.updatedAt }
                ShelfSort.TITLE -> compareBy { it.title }
            },
        )
        .thenBy { it.title }

    private fun mixedItems(
        groupCards: List<ShelfItem.GroupCard>,
        looseBooks: List<Book>,
        byGroup: Map<String?, List<Book>>,
        sort: ShelfSort,
    ): List<ShelfItem> {

        data class Entry(val pinned: Boolean, val timeKey: Long, val textKey: String, val item: ShelfItem)

        fun groupEntry(card: ShelfItem.GroupCard): Entry {
            val members = byGroup[card.group.id].orEmpty()
            val timeKey = when (sort) {

                ShelfSort.ADDED_TIME -> members.maxOfOrNull { it.createdAt } ?: 0L

                ShelfSort.LAST_READ -> members.maxOfOrNull { it.updatedAt } ?: Long.MIN_VALUE
                ShelfSort.TITLE -> 0L
            }
            return Entry(pinned = false, timeKey = timeKey, textKey = card.group.name, item = card)
        }

        fun bookEntry(book: Book): Entry {
            val timeKey = when (sort) {
                ShelfSort.ADDED_TIME -> book.createdAt
                ShelfSort.LAST_READ -> book.updatedAt
                ShelfSort.TITLE -> 0L
            }
            return Entry(book.pinned, timeKey, book.title, ShelfItem.BookCard(book))
        }

        val entries = groupCards.map(::groupEntry) + looseBooks.map(::bookEntry)
        val comparator = when (sort) {

            ShelfSort.TITLE -> compareByDescending<Entry> { it.pinned }.thenBy { it.textKey }
            else -> compareByDescending<Entry> { it.pinned }
                .thenByDescending { it.timeKey }
                .thenBy { it.textKey }
        }
        return entries.sortedWith(comparator).map { it.item }
    }

    fun compose(
        groups: List<Group> = emptyList(),
        books: List<Book> = emptyList(),
        query: String = "",

        groupFilter: String? = null,

        sort: ShelfSort = ShelfSort.DEFAULT,
    ): ShelfContent {
        val order = bookOrder(sort)
        val keyword = query.trim()
        val searching = keyword.isNotEmpty()
        val matched = if (searching) books.filter { matches(it, keyword) } else books

        if (groupFilter != null) {
            val sorted = matched.filter { it.groupId == groupFilter }.sortedWith(order)
            return ShelfContent(
                items = sorted.map { ShelfItem.BookCard(it) },
                matchCount = sorted.size,
                groupCount = 0,
                isEmpty = false,
                hasNoMatch = searching && sorted.isEmpty(),
            )
        }

        if (searching) {

            val sorted = matched.sortedWith(order)
            return ShelfContent(
                items = sorted.map { ShelfItem.BookCard(it) },
                matchCount = sorted.size,
                groupCount = 0,
                isEmpty = false,
                hasNoMatch = sorted.isEmpty(),
            )
        }

        val byGroup = books.groupBy { it.groupId }

        val groupCards = groups.map { group ->
            ShelfItem.GroupCard(
                group = group,
                covers = byGroup[group.id].orEmpty()
                    .sortedWith(order)
                    .take(MAX_GROUP_COVERS),
            )
        }

        val groupById = groups.associateBy { it.id }
        val looseBooks = books
            .filter { book ->

                book.groupId == null ||
                    ShelfPolicy.isGroupRelationStale(
                        bookCategoryId = book.categoryId,
                        bookGroupId = book.groupId,
                        group = groupById[book.groupId],
                    )
            }
            .sortedWith(order)

        val items = mixedItems(groupCards, looseBooks, byGroup, sort)
        return ShelfContent(
            items = items,
            matchCount = books.size,
            groupCount = groupCards.size,
            isEmpty = items.isEmpty(),
            hasNoMatch = false,
        )
    }

    private fun matches(book: Book, keyword: String): Boolean =
        book.title.contains(keyword, ignoreCase = true) ||
            book.author.contains(keyword, ignoreCase = true)
}

internal enum class ShelfPhase { LOADING, NO_MATCH, EMPTY, CONTENT }

internal fun shelfPhaseOf(
    content: ShelfContent,
    searchVisible: Boolean,
    booksLoaded: Boolean,
): ShelfPhase = when {
    content.hasNoMatch -> ShelfPhase.NO_MATCH
    content.isEmpty && !searchVisible && !booksLoaded -> ShelfPhase.LOADING
    content.isEmpty && !searchVisible -> ShelfPhase.EMPTY
    else -> ShelfPhase.CONTENT
}
