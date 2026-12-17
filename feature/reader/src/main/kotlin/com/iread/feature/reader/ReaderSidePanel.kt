package com.iread.feature.reader

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import com.iread.core.designsystem.component.GlyphClose
import com.iread.core.designsystem.component.GlyphSort
import com.iread.core.designsystem.component.GlyphTarget
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.token.ReaderPalette
import com.iread.core.designsystem.token.IReadIconSize
import com.iread.core.model.Bookmark
import com.iread.core.model.Note
import com.iread.core.model.LocateState
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.flow.first

enum class SidePanelPage(val label: String) {
    TOC("目录"),
    BOOKMARK("书签"),
    NOTE("笔记"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSidePanel(
    initialPage: SidePanelPage,
    toc: List<TocEntry>,

    currentCharOffset: Int,
    bookmarks: List<Bookmark>,
    notes: List<Note>,
    palette: ReaderPalette,
    onOpenToc: (TocEntry) -> Unit,
    onOpenBookmark: (Bookmark) -> Unit,
    onRelocateBookmark: (Bookmark) -> Unit,
    onEditNote: (Note) -> Unit,
    onOpenNote: (Note) -> Unit,
    onRelocateNote: (Note) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    onDeleteNote: (Note) -> Unit,

    undoLabel: String? = null,
    onUndo: (() -> Unit)? = null,
    onPageChanged: (SidePanelPage) -> Unit,
    onDismiss: () -> Unit,

    tocReversed: Boolean = false,
    onToggleTocOrder: () -> Unit = {},

    canEditChapters: Boolean = false,

    rebuilding: Boolean = false,

    currentEncodingLabel: String? = null,
    onRenameChapter: (TocEntry) -> Unit = {},
    onRecognizeChapters: () -> Unit = {},
    onPickEncoding: () -> Unit = {},
) {
    val pages = SidePanelPage.entries
    val pagerState = rememberPagerState(initialPage = pages.indexOf(initialPage).coerceAtLeast(0)) {
        pages.size
    }
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        onPageChanged(pages[pagerState.currentPage])
    }

    ReaderOverlayPanel(onDismiss = onDismiss, panelColor = palette.chrome) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(IReadSize.readerPanelHeightRatio),
        ) {

            TabRow(
                selectedTabIndex = pagerState.currentPage,
                containerColor = palette.chrome,
                contentColor = IReadColor.Brand,
            ) {
                pages.forEachIndexed { index, page ->
                    val selected = pagerState.currentPage == index
                    Tab(
                        selected = selected,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        text = {
                            Text(
                                text = page.label,
                                style = IReadType.Body,
                                color = if (selected) IReadColor.Brand else palette.subtle,
                            )
                        },
                    )
                }
            }

            if (undoLabel != null && onUndo != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = IReadSpacing.lg, end = IReadSpacing.lg, top = IReadSpacing.xs)
                        .clip(RoundedCornerShape(8.dp))
                        .background(IReadColor.Brand.copy(alpha = 0.10f))
                        .padding(start = IReadSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = undoLabel,
                        style = IReadType.Caption,
                        color = palette.chromeContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onUndo) {
                        Text("撤销", style = IReadType.Caption, color = IReadColor.Brand)
                    }
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().weight(1f),

                userScrollEnabled = true,
            ) { index ->
                when (pages[index]) {
                    SidePanelPage.TOC -> Column(Modifier.fillMaxSize()) {

                        val tocState = rememberLazyListState()
                        val tocScope = rememberCoroutineScope()

                        val volumes = remember(toc) {
                            volumeRowIndexes(toc).map { i -> i to toc[i].title }
                        }
                        val orderedToc = remember(toc, tocReversed) {
                            if (tocReversed) toc.asReversed() else toc
                        }
                        TocOrderRow(
                            chapterCount = toc.size,
                            reversed = tocReversed,
                            palette = palette,
                            onToggleOrder = onToggleTocOrder,
                            volumes = volumes,
                            selectedVolume = null,

                            onSelectVolume = { index ->
                                if (index != null && index in toc.indices) {
                                    val target = orderedIndexOf(index, orderedToc.size, tocReversed)
                                    tocScope.launch {
                                        tocState.animateScrollToItem(
                                            target,
                                            scrollOffset = centerOffset(tocState),
                                        )
                                    }
                                }
                            },
                        )
                        if (canEditChapters) {
                            ChapterToolRow(
                                rebuilding = rebuilding,
                                currentEncodingLabel = currentEncodingLabel,
                                palette = palette,
                                onRecognize = onRecognizeChapters,
                                onPickEncoding = onPickEncoding,
                            )
                        }
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            TocList(
                                toc = orderedToc,
                                reversed = tocReversed,
                                currentCharOffset = currentCharOffset,
                                palette = palette,
                                listState = tocState,
                                onSelect = onOpenToc,
                                onLongPress = if (canEditChapters) onRenameChapter else null,
                            )
                            PanelFastScroll(
                                itemCount = orderedToc.size,
                                listState = tocState,
                                palette = palette,
                                label = { orderedToc.getOrNull(it)?.title },
                            )

                            if (orderedToc.isNotEmpty()) {
                                val here = remember(orderedToc, currentCharOffset, tocReversed) {
                                    tocCurrentIndex(orderedToc, currentCharOffset, tocReversed)
                                }

                                val away by remember(here) {
                                    derivedStateOf {
                                        val visible = tocState.firstVisibleItemIndex
                                        kotlin.math.abs(visible - here) > 2
                                    }
                                }
                                if (away) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            tocScope.launch { tocState.animateScrollToItem(here, scrollOffset = centerOffset(tocState)) }
                                        },
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)

                                            .padding(
                                                end = IReadSpacing.xl + IReadSpacing.md,
                                                bottom = IReadSpacing.xl + IReadSpacing.md,
                                            ),
                                    ) {
                                        GlyphTarget(contentDescription = "回到当前章节", tint = IReadColor.Brand)
                                    }
                                }
                            }
                        }
                    }

                    SidePanelPage.BOOKMARK -> {
                        val bookmarkState = rememberLazyListState()
                        Box(Modifier.fillMaxSize()) {
                            BookmarkList(
                                bookmarks = bookmarks,
                                palette = palette,
                                listState = bookmarkState,
                                onOpen = onOpenBookmark,
                                onRelocate = onRelocateBookmark,
                                onDelete = onDeleteBookmark,
                            )
                            PanelFastScroll(
                                itemCount = bookmarks.size,
                                listState = bookmarkState,
                                palette = palette,
                                label = { bookmarks.getOrNull(it)?.chapterTitle },
                            )
                        }
                    }

                    SidePanelPage.NOTE -> {
                        val noteState = rememberLazyListState()
                        Box(Modifier.fillMaxSize()) {
                            NoteList(
                                notes = notes,
                                palette = palette,
                                listState = noteState,
                                onOpen = onOpenNote,
                                onEdit = onEditNote,
                                onRelocate = onRelocateNote,
                                onDelete = onDeleteNote,
                            )
                            PanelFastScroll(
                                itemCount = notes.size,
                                listState = noteState,
                                palette = palette,
                                label = { notes.getOrNull(it)?.quote },
                            )
                        }
                    }
                }
            }
            }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TocList(

    toc: List<TocEntry>,
    reversed: Boolean,
    currentCharOffset: Int,
    palette: ReaderPalette,
    listState: LazyListState,
    onSelect: (TocEntry) -> Unit,

    onLongPress: ((TocEntry) -> Unit)? = null,
) {
    val currentIndex = remember(toc, currentCharOffset, reversed) {
        tocCurrentIndex(toc, currentCharOffset, reversed)
    }

    val collapsed = remember(toc) { mutableStateMapOf<Int, Boolean>() }

    val hasVolumeRows = !reversed && toc.indices.any { index ->
        toc.getOrNull(index + 1)?.let { it.level > toc[index].level } == true
    }
    val visibleToc: List<Pair<Int, TocEntry>> = if (reversed) {
        toc.mapIndexed { index, entry -> index to entry }
    } else {
        buildList {

            var hiddenBelow = Int.MAX_VALUE
            toc.forEachIndexed { index, entry ->
                if (entry.level > hiddenBelow) return@forEachIndexed
                hiddenBelow = if (collapsed[index] == true) entry.level else Int.MAX_VALUE
                add(index to entry)
            }
        }
    }

    LaunchedEffect(toc.size, reversed) {
        if (currentIndex < 0) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
        val target = visibleToc.indexOfFirst { it.first == currentIndex }.takeIf { it >= 0 } ?: 0
        listState.scrollToItem(target, scrollOffset = centerOffset(listState))
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth(),

        contentPadding = PaddingValues(bottom = IReadSpacing.xxl),
    ) {

        itemsIndexed(
            items = visibleToc,
            key = { _, pair -> pair.first },
            contentType = { _, pair ->
                if (!reversed && toc.getOrNull(pair.first + 1)?.let { it.level > pair.second.level } == true) {
                    "volume"
                } else {
                    "chapter"
                }
            },
        ) { _, pair ->
            val index = pair.first
            val entry = pair.second
            val current = index == currentIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = IReadSize.minTouchTarget)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (current) IReadColor.Brand.copy(alpha = 0.12f) else Color.Transparent)

                    .clickable(onClick = { onSelect(entry) }, role = Role.Button)

                    .padding(
                        start = IReadSpacing.xl + (TOC_INDENT_STEP_DP * entry.level.coerceIn(0, TOC_MAX_LEVEL)).dp,
                        end = IReadSpacing.xl,
                        top = IReadSpacing.md,
                        bottom = IReadSpacing.md,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {

                val hasChildren = !reversed && toc.getOrNull(index + 1)?.let { it.level > entry.level } == true
                if (hasChildren) {

                    val expanded by remember(index) {
                        derivedStateOf { collapsed[index] != true }
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clickable(
                                onClickLabel = if (expanded) "收起这一卷" else "展开这一卷",
                                role = Role.Button,
                            ) {
                                collapsed[index] = expanded
                            }
                            .semantics {
                                contentDescription = if (expanded) "收起这一卷" else "展开这一卷"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (expanded) "▾" else "▸",
                            style = IReadType.Body,
                            color = palette.subtle,
                        )
                    }
                } else if (hasVolumeRows) {

                    Spacer(Modifier.width(IReadSpacing.xl))
                }
                Text(
                    text = entry.title,
                    style = IReadType.Body,
                    color = if (current) IReadColor.Brand else palette.chromeContent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (onLongPress != null) {

                        Modifier.combinedClickable(
                            onClick = { onSelect(entry) },
                            onLongClick = { onLongPress(entry) },
                            onLongClickLabel = "长按修改章节标题",
                        )
                    } else {
                        Modifier
                    },
                )
            }
        }
    }
}

internal fun tocCurrentIndex(toc: List<TocEntry>, currentCharOffset: Int, reversed: Boolean): Int {
    if (toc.isEmpty()) return -1
    return if (reversed) {
        toc.indexOfFirst { it.charOffset <= currentCharOffset }.coerceAtLeast(0)
    } else {
        toc.indexOfLast { it.charOffset <= currentCharOffset }.coerceAtLeast(0)
    }
}

@Composable
private fun TocOrderRow(
    chapterCount: Int,
    reversed: Boolean,
    palette: ReaderPalette,
    onToggleOrder: () -> Unit,

    volumes: List<Pair<Int, String>> = emptyList(),
    selectedVolume: Int? = null,
    onSelectVolume: (Int?) -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = IReadSpacing.xl, end = IReadSpacing.md, top = IReadSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (chapterCount == 0) "没有目录" else "共 $chapterCount 章",
            style = IReadType.Caption,
            color = palette.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (volumes.size >= 2) {
            val open = remember { mutableStateOf(false) }
            Box {
                TextButton(onClick = { open.value = true }) {
                    Text(
                        text = volumes.firstOrNull { it.first == selectedVolume }?.second ?: "全部卷",
                        style = IReadType.Caption,
                        color = IReadColor.Brand,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(text = "▾", style = IReadType.Caption, color = IReadColor.Brand)
                }
                DropdownMenu(expanded = open.value, onDismissRequest = { open.value = false }) {
                    DropdownMenuItem(
                        text = { Text("全部卷") },
                        onClick = { open.value = false; onSelectVolume(null) },
                    )
                    volumes.forEach { (index, title) ->
                        DropdownMenuItem(
                            text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            onClick = { open.value = false; onSelectVolume(index) },
                        )
                    }
                }
            }
        }
        TextButton(onClick = onToggleOrder) {

            GlyphSort(
                ascending = !reversed,
                tint = IReadColor.Brand,
                modifier = Modifier.size(IReadIconSize.sm),
            )
            Text(
                text = if (reversed) "倒序" else "正序",
                style = IReadType.Caption,
                color = IReadColor.Brand,
                modifier = Modifier.padding(start = 2.dp),
            )
        }
    }
}

@Composable
private fun ChapterToolRow(
    rebuilding: Boolean,
    currentEncodingLabel: String?,
    palette: ReaderPalette,
    onRecognize: () -> Unit,
    onPickEncoding: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = IReadSpacing.xl, end = IReadSpacing.md, top = IReadSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (rebuilding) "正在重新识别…" else "长按章节标题可改",
            style = IReadType.Caption,
            color = palette.subtle,
            modifier = Modifier.weight(1f),
        )

        TextButton(onClick = onPickEncoding, enabled = !rebuilding) {
            Text(
                text = currentEncodingLabel ?: "编码：自动",
                style = IReadType.Caption,
                color = if (rebuilding) palette.subtle else IReadColor.Brand,
            )
        }
        TextButton(onClick = onRecognize, enabled = !rebuilding) {
            Text(
                text = "重新识别",
                style = IReadType.Caption,
                color = if (rebuilding) palette.subtle else IReadColor.Brand,
            )
        }
    }
}

private fun centerOffset(state: LazyListState): Int =
    -(state.layoutInfo.viewportSize.height / 3)

private const val TOC_INDENT_STEP_DP = 14

private const val TOC_MAX_LEVEL = 3

@Composable
private fun BookmarkList(
    bookmarks: List<Bookmark>,
    palette: ReaderPalette,

    listState: LazyListState,
    onOpen: (Bookmark) -> Unit,
    onRelocate: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
) {
    if (bookmarks.isEmpty()) {
        EmptyHint("还没有书签。读到想记住的地方，点顶栏的书签图标。", palette)
        return
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = IReadSpacing.xl),
    ) {
        items(bookmarks, key = { it.id }) { mark ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = IReadSize.minTouchTarget)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onOpen(mark) }
                    .padding(start = IReadSpacing.xl, end = IReadSpacing.sm, top = IReadSpacing.sm, bottom = IReadSpacing.sm),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = mark.chapterTitle,
                        style = IReadType.Body,
                        color = palette.chromeContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onDelete(mark) }, modifier = Modifier.size(IReadSize.minTouchTarget)) {
                        GlyphClose(contentDescription = "删除书签", tint = palette.subtle)
                    }
                }
                Text(text = formatTime(mark.createdAt), style = IReadType.Caption, color = palette.subtle)

                if (mark.locateState == LocateState.UNRESOLVED) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "正文已变化，这个书签可能跳不到原来的位置",
                        style = IReadType.Caption,
                        color = palette.subtle,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.subtle.copy(alpha = 0.12f))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = { onRelocate(mark) },
                            contentPadding = PaddingValues(horizontal = IReadSpacing.sm, vertical = 0.dp),
                        ) {
                            Text("校正到当前页", style = IReadType.Caption, color = IReadColor.Brand)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteList(
    notes: List<Note>,
    palette: ReaderPalette,

    listState: LazyListState,
    onOpen: (Note) -> Unit,
    onEdit: (Note) -> Unit,
    onRelocate: (Note) -> Unit,
    onDelete: (Note) -> Unit,
) {
    if (notes.isEmpty()) {
        EmptyHint("还没有笔记。长按正文选中一句，再点浮栏的「笔记」。", palette)
        return
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = IReadSpacing.xl),
    ) {
        items(notes, key = { it.id }) { note ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = IReadSize.minTouchTarget)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onOpen(note) }
                    .padding(horizontal = IReadSpacing.xl, vertical = IReadSpacing.md),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = note.quote,
                        style = IReadType.Caption,
                        color = IReadColor.Brand,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onEdit(note) }) {
                        Text("编辑", style = IReadType.Caption, color = palette.subtle)
                    }
                    IconButton(onClick = { onDelete(note) }, modifier = Modifier.size(IReadSize.minTouchTarget)) {
                        GlyphClose(contentDescription = "删除笔记", tint = palette.subtle)
                    }
                }
                Text(
                    text = note.content,
                    style = IReadType.Body,
                    color = palette.chromeContent,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )

                if (note.locateState == LocateState.UNRESOLVED) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "正文已变化，这条笔记在正文里暂时找不到",
                        style = IReadType.Caption,
                        color = palette.subtle,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.subtle.copy(alpha = 0.12f))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatTime(note.createdAt),
                        style = IReadType.Caption,
                        color = palette.subtle,
                    )

                    if (note.locateState == LocateState.UNRESOLVED) {
                        TextButton(
                            onClick = { onRelocate(note) },
                            contentPadding = PaddingValues(horizontal = IReadSpacing.sm, vertical = 0.dp),
                        ) {
                            Text("重新定位", style = IReadType.Caption, color = IReadColor.Brand)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHint(text: String, palette: ReaderPalette) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(IReadSpacing.xl),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = text, style = IReadType.Body, color = palette.subtle)
    }
}

private fun formatTime(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(millis))

internal fun volumeRowIndexes(toc: List<TocEntry>): List<Int> = toc.indices.filter { i ->
    toc[i].level == 0 && toc.getOrNull(i + 1)?.let { it.level > 0 } == true
}

internal fun orderedIndexOf(index: Int, size: Int, reversed: Boolean): Int {
    if (size <= 0) return 0
    val clamped = index.coerceIn(0, size - 1)
    return if (reversed) size - 1 - clamped else clamped
}
