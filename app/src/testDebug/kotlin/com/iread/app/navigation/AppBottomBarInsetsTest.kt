package com.iread.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.iread.app.R
import com.iread.core.designsystem.theme.IReadTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(
    application = android.app.Application::class,

    sdk = [34],
    qualifiers = "zh-rCN-w411dp-h891dp-xhdpi",
)
class AppBottomBarInsetsTest {

    @get:Rule
    val compose = createComposeRule()

    private val tabs = listOf(
        TabItem(Routes.BOOKSHELF, R.string.tab_bookshelf, TabGlyph.SHELF),
        TabItem(Routes.SETTINGS, R.string.tab_settings, TabGlyph.SETTINGS),
    )

    @Test
    fun bottomInsetOnlyAddsOutside_86dpContentStays() {
        var insets by mutableStateOf<WindowInsets>(WindowInsets(0, 0, 0, 0))
        compose.setContent {
            IReadTheme {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    AppBottomBar(
                        tabs = tabs,
                        currentRoute = Routes.BOOKSHELF,
                        onSelect = {},
                        modifier = Modifier.testTag("bar"),
                        barInsets = insets,
                    )
                }
            }
        }
        compose.waitForIdle()

        fun bar() = compose.onNodeWithTag("bar").getUnclippedBoundsInRoot()
        fun label() = compose
            .onNodeWithText("书架", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()

        val bar0 = bar()
        val label0 = label()

        assertEquals(86.5f, (bar0.bottom - bar0.top).value, 0.8f)

        compose.runOnIdle { insets = WindowInsets(bottom = 48.dp) }
        compose.waitForIdle()

        val bar1 = bar()
        val label1 = label()

        assertEquals(86.5f + 48f, (bar1.bottom - bar1.top).value, 0.8f)

        assertEquals(86.5f, (bar1.bottom - 48.dp - bar1.top).value, 0.8f)

        assertEquals(
            (label0.top - bar0.top).value,
            (label1.top - bar1.top).value,
            0.8f,
        )

        assertTrue(label1.bottom <= bar1.bottom - 48.dp)
    }
}
