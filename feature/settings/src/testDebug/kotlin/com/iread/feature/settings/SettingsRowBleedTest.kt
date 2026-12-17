package com.iread.feature.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.component.IReadGroupCard
import com.iread.core.designsystem.theme.IReadTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class SettingsRowBleedTest {

    @get:Rule
    val compose = createComposeRule()

    private fun content(onClick: () -> Unit) {
        compose.setContent {
            IReadTheme {
                    IReadGroupCard(
                        modifier = Modifier.testTag("card"),

                        contentPadding = PaddingValues(vertical = CARD_PADDING),
                    ) {
                        SettingsRow(title = "阅读设置", onClick = onClick)
                    }
            }
        }
    }

    @Test
    fun `点在卡片左边缘也能命中整行`() {
        var clicked = false
        content { clicked = true }

        val card = compose.onNodeWithTag("card").getUnclippedBoundsInRoot()
        val row = compose.onNodeWithText("阅读设置").getUnclippedBoundsInRoot()
        val density = compose.density

        val x = with(density) { (card.left + 2.dp).toPx() }
        val y = with(density) { ((row.top.value + row.bottom.value) / 2f).dp.toPx() }
        compose.onRoot().performTouchInput { click(Offset(x, y)) }

        compose.runOnIdle { assertTrue("点在卡片内边距里没有命中这一行", clicked) }
    }

    @Test
    fun `文字位置不因出血而移动`() {
        content { }

        val card = compose.onNodeWithTag("card").getUnclippedBoundsInRoot()

        val text = compose.onNodeWithText("阅读设置", useUnmergedTree = true).getUnclippedBoundsInRoot()

        val delta = (text.left - card.left).value
        assertEquals("card=$card text=$text delta=$delta", CARD_PADDING.value, delta, 1f)
    }

    @Test
    fun `卡片底部内边距不属于任何行`() {
        var clicked = false
        content { clicked = true }

        val card = compose.onNodeWithTag("card").getUnclippedBoundsInRoot()
        val row = compose.onNodeWithText("阅读设置").getUnclippedBoundsInRoot()
        val density = compose.density

        val centerX = (card.left.value + card.right.value) / 2f
        val x = with(density) { centerX.dp.toPx() }
        val y = with(density) { (row.bottom + 6.dp).toPx() }
        compose.onRoot().performTouchInput { click(Offset(x, y)) }

        compose.runOnIdle { assertFalse("卡片底部内边距被误当成了行", clicked) }
    }
}
