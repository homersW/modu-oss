package com.iread.feature.bookshelf

import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.component.IReadSearchField
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing

@Composable
internal fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
    onSearch: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = IReadSpacing.screenHorizontal, vertical = IReadSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {

        IReadSearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = "搜索书名或作者",
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
            onSearch = onSearch,
            clearDescription = "清空搜索",
        )

        TextButton(
            onClick = {
                onSearch()
                keyboard?.hide()
                onClose()
            },
            contentPadding = PaddingValues(start = IReadSpacing.sm, end = IReadSpacing.xs),
            modifier = Modifier
                .padding(start = IReadSpacing.xs)
                .defaultMinSize(minWidth = 0.dp, minHeight = IReadSize.minTouchTarget),
        ) { Text("取消") }
    }
}

@Composable
internal fun SearchResultHint(matchCount: Int, keyword: String) {
    Text(
        text = "匹配 $matchCount 本 · 关键词「$keyword」",
        style = MaterialTheme.typography.bodySmall,
        color = IReadColor.TextSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = IReadSpacing.screenHorizontal,
                end = IReadSpacing.screenHorizontal,
                top = IReadSpacing.xs,
            ),
    )
}
