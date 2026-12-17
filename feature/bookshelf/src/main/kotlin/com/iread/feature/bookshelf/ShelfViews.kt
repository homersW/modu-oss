package com.iread.feature.bookshelf

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.model.Book

@Composable
internal fun ShelfGrid(
    items: List<ShelfItem>,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    onOpenBook: (Book) -> Unit,
    onOpenGroup: (String) -> Unit,
    onLongPressBook: (Book) -> Unit,
    onLongPressGroup: (String) -> Unit,

    state: LazyGridState,
) {

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = com.iread.core.model.AdaptiveLayout.shelfColumns(maxWidth.value)
        val maxContentWidth = com.iread.core.model.AdaptiveLayout.shelfContentMaxWidthDp(maxWidth.value)
        val contentModifier = if (maxContentWidth <= 0f) {
            Modifier.fillMaxSize()
        } else {

            Modifier.fillMaxHeight().widthIn(max = maxContentWidth.dp).align(Alignment.TopCenter)
        }
        LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = contentModifier,
        state = state,
        contentPadding = PaddingValues(
            start = IReadSpacing.screenHorizontal,
            end = IReadSpacing.screenHorizontal,
            top = IReadSpacing.sm,
            bottom = IReadSpacing.xxl,
        ),

        horizontalArrangement = Arrangement.spacedBy(IReadSpacing.md),
        verticalArrangement = Arrangement.spacedBy(IReadSpacing.md),
    ) {

        items(
            items = items,
            key = { keyOf(it) },
            contentType = { if (it is ShelfItem.GroupCard) "group" else "book" },
        ) { item ->

            ShelfFrameProbe.noteItemComposition()
            when (item) {
                is ShelfItem.GroupCard -> GroupGridCard(
                    group = item.group,
                    covers = item.covers,
                    onClick = { onOpenGroup(item.group.id) },
                    onLongClick = { onLongPressGroup(item.group.id) },
                )
                is ShelfItem.BookCard -> BookGridCard(
                    book = item.book,
                    selected = item.book.id in selectedIds,
                    selectionMode = selectionMode,
                    onClick = { onOpenBook(item.book) },
                    onLongClick = { onLongPressBook(item.book) },
                )
            }
        }
    }
    }
}

@Composable
internal fun ShelfList(
    items: List<ShelfItem>,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    onOpenBook: (Book) -> Unit,
    onOpenGroup: (String) -> Unit,
    onLongPressBook: (Book) -> Unit,
    onLongPressGroup: (String) -> Unit,

    state: LazyListState,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(bottom = IReadSpacing.xxl),
    ) {
        itemsIndexed(items, key = { _, item -> keyOf(item) }) { index, item ->

            ShelfFrameProbe.noteItemComposition()
            when (item) {
                is ShelfItem.GroupCard -> GroupListRow(
                    group = item.group,
                    covers = item.covers,
                    onClick = { onOpenGroup(item.group.id) },
                    onLongClick = { onLongPressGroup(item.group.id) },
                )
                is ShelfItem.BookCard -> BookListRow(
                    book = item.book,
                    selected = item.book.id in selectedIds,
                    selectionMode = selectionMode,
                    onClick = { onOpenBook(item.book) },
                    onLongClick = { onLongPressBook(item.book) },
                )
            }
            if (index < items.lastIndex) ShelfDivider()
        }
    }
}

internal fun keyOf(item: ShelfItem): String = when (item) {
    is ShelfItem.GroupCard -> "group:${item.group.id}"
    is ShelfItem.BookCard -> "book:${item.book.id}"
}

@Composable
internal fun ShelfLoading() {
    Box(
        modifier = Modifier.fillMaxSize().padding(IReadSpacing.xxl),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = IReadColor.Brand,
            )
            Spacer(Modifier.height(IReadSpacing.md))
            Text(
                text = "正在加载书架…",
                style = IReadType.Caption,
                color = IReadColor.TextSecondary,
            )
        }
    }
}

@Composable
internal fun EmptyShelf(categoryName: String?, onOpenImport: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(IReadSpacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {

        Text(
            text = "书架空空",
            style = MaterialTheme.typography.titleSmall,
            color = IReadColor.TextPrimary,
        )
        Text(
            text = "你的第一本书在哪？",
            style = MaterialTheme.typography.bodySmall,
            color = IReadColor.TextSecondary,
            modifier = Modifier.padding(top = IReadSpacing.sm),
        )
        TextButton(onClick = onOpenImport, modifier = Modifier.padding(top = IReadSpacing.md)) {
            Text("导入书籍")
        }
    }
}

@Composable
internal fun NoMatchHint(query: String, onClear: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(IReadSpacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(

            text = if (query.isBlank()) "没有找到匹配的书" else "没有找到「$query」",
            style = MaterialTheme.typography.titleSmall,
            color = IReadColor.TextPrimary,
        )
        Text(
            text = "试试书名或作者的其他关键词",
            style = MaterialTheme.typography.bodySmall,
            color = IReadColor.TextSecondary,
            modifier = Modifier.padding(top = IReadSpacing.sm),
        )
        TextButton(onClick = onClear, modifier = Modifier.padding(top = IReadSpacing.md)) { Text("清除搜索") }
    }
}
