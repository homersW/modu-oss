package com.iread.app.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iread.core.designsystem.component.GlyphFolder
import com.iread.core.designsystem.component.GlyphShelf
import com.iread.core.designsystem.component.GlyphSliders
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadType

internal val BOTTOM_BAR_CONTENT_HEIGHT: Dp = 86.dp

@Composable
internal fun AppBottomBar(
    tabs: List<TabItem>,
    currentRoute: String?,
    onSelect: (TabItem) -> Unit,
    modifier: Modifier = Modifier,
    barInsets: WindowInsets = WindowInsets.navigationBars,
) {
    Column(
        modifier = modifier

            .background(IReadColor.AppBackground)
            .windowInsetsPadding(barInsets),
    ) {

        HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)
        NavigationBar(

            modifier = Modifier.height(BOTTOM_BAR_CONTENT_HEIGHT),

            windowInsets = WindowInsets(0, 0, 0, 0),

            containerColor = IReadColor.AppBackground,
            tonalElevation = 0.dp,
        ) {
            tabs.forEach { tab ->
                NavigationBarItem(
                    selected = currentRoute == tab.route,
                    onClick = { onSelect(tab) },
                    icon = {
                        val tint = if (currentRoute == tab.route) {
                            IReadColor.TabSelected
                        } else {
                            IReadColor.TextSecondary
                        }
                        when (tab.glyph) {
                            TabGlyph.SHELF -> GlyphShelf(tint = tint)
                            TabGlyph.FOLDER -> GlyphFolder(tint = tint)
                            TabGlyph.SETTINGS -> GlyphSliders(tint = tint)
                        }
                    },
                    label = {
                        Text(
                            stringResource(tab.labelRes),

                            style = IReadType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        )
                    },

                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = IReadColor.TabSelected,
                        selectedTextColor = IReadColor.TabSelected,
                        unselectedIconColor = IReadColor.TextSecondary,
                        unselectedTextColor = IReadColor.TextSecondary,
                        indicatorColor = Color.Transparent,
                    ),
                )
            }
        }
    }
}
