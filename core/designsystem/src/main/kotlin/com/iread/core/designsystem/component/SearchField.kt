package com.iread.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadIconSize
import com.iread.core.designsystem.token.IReadRadius
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType

const val SEARCH_FIELD_TEST_TAG = "iread:search-field"

@Composable
fun IReadSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},

    onClear: (() -> Unit)? = null,
    clearDescription: String = "清除搜索",
) {
    val interactionSource = remember { MutableInteractionSource() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = true,
        textStyle = IReadType.Body.copy(
            color = IReadColor.TextPrimary,

            lineHeight = 20.sp,
        ),
        cursorBrush = SolidColor(IReadColor.Brand),
        interactionSource = interactionSource,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()

                    .heightIn(min = IReadSize.fileSearchHeight)
                    .clip(RoundedCornerShape(IReadRadius.md))
                    .background(searchFieldFill())
                    .padding(horizontal = IReadSpacing.md)
                    .testTag(SEARCH_FIELD_TEST_TAG),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphSearch(tint = IReadColor.TextSecondary, modifier = Modifier.size(IReadIconSize.md))
                Spacer(Modifier.width(IReadSpacing.sm))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {

                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = IReadType.Caption,
                            color = IReadColor.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }

                if (value.isNotEmpty()) {
                    IconButton(
                        onClick = { if (onClear != null) onClear() else onValueChange("") },

                        modifier = Modifier.size(IReadSize.fileSearchHeight),
                    ) {
                        GlyphClose(
                            contentDescription = clearDescription,
                            tint = IReadColor.TextSecondary,
                            modifier = Modifier.size(IReadIconSize.md),
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun searchFieldFill(): Color = IReadColor.Divider.copy(alpha = 0.62f)
