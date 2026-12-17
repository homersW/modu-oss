package com.iread.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.token.IReadColor

@Composable
fun IReadGroupCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {

    val shape = RoundedCornerShape(CARD_CORNER)
    val top = IReadColor.CardGradientTop
    val mid = IReadColor.CardGradientMid
    val bottom = IReadColor.CardGradientBottom

    val card = remember(top, mid, bottom) { Brush.verticalGradient(listOf(top, mid, bottom)) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(card)

            .border(1.dp, IReadColor.CardBorder, shape)
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun pageBackgroundBrush(): Brush {
    val top = IReadColor.PageGradientTop
    val mid = IReadColor.PageGradientMid
    val bottom = IReadColor.PageGradientBottom
    return remember(top, mid, bottom) { Brush.verticalGradient(listOf(top, mid, bottom)) }
}

private val CARD_CORNER = 15.dp
