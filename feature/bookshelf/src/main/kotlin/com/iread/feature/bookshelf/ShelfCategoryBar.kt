package com.iread.feature.bookshelf

import androidx.compose.foundation.combinedClickable
import com.iread.core.designsystem.component.GlyphAdd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.token.IReadIconSize

@Composable
internal fun CategoryChips(
    state: ShelfUiState,
    onSelect: (String) -> Unit,
    onCreate: () -> Unit,
    onEdit: (String) -> Unit,
    onEnterSelection: () -> Unit,
) {

    val editing = state.selectionMode
    val listState = rememberLazyListState()

    val selectedIndex = state.categories.indexOfFirst { it.id == state.selectedCategoryId }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0) listState.animateScrollToItem(selectedIndex)
    }

    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = IReadSpacing.sm, bottom = IReadSpacing.xs),
        contentPadding = PaddingValues(horizontal = IReadSpacing.screenHorizontal),
        horizontalArrangement = Arrangement.spacedBy(ChipGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(state.categories, key = { it.id }) { category ->
            val selected = category.id == state.selectedCategoryId
            val editable = editing && !category.isDefault
            CategoryPill(
                label = category.name,
                selected = selected,
                editable = editable,
                onClick = { if (editable) onEdit(category.id) else onSelect(category.id) },

                onLongClick = onEnterSelection,
            )
        }

        item {
            AddCategoryButton(onClick = onCreate)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun CategoryPill(
    label: String,
    selected: Boolean,

    editable: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val shape = RoundedCornerShape(percent = 50)

    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(ChipHeight)
                .widthIn(min = ChipMinWidth)

                .clip(shape)
                .background(if (selected) IReadColor.SegmentedSurface else IReadColor.PillSurface)
                .border(
                    width = 1.dp,
                    color = when {
                        selected -> IReadColor.SegmentedBorder
                        editable -> IReadColor.Brand.copy(alpha = 0.45f)
                        else -> IReadColor.Divider
                    },
                    shape = shape,
                )
                .padding(horizontal = IReadSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(

                text = label,
                style = IReadType.Caption.copy(
                    fontSize = 14.sp,

                    fontWeight = FontWeight.Medium,

                    letterSpacing = CategoryLabelSpacing,
                ),
                color = if (selected) IReadColor.SegmentedContent else IReadColor.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun AddCategoryButton(onClick: () -> Unit) {
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f) }

    val strokeColor = IReadColor.Divider

    Box(
        modifier = Modifier
            .size(IReadSize.minTouchTarget)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(ChipHeight)
                .drawBehind {
                    drawCircle(
                        color = strokeColor,
                        radius = size.minDimension / 2f - 0.5f,
                        style = Stroke(width = 1.dp.toPx(), pathEffect = dash),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            GlyphAdd(
                contentDescription = "新建分类",
                tint = IReadColor.TextSecondary,
                modifier = Modifier.size(IReadIconSize.sm),
            )
        }
    }
}
