package com.iread.feature.bookshelf

import org.junit.Assert.assertEquals
import org.junit.Test

class ShelfInteractionRulesTest {

    private fun state(
        selectionMode: Boolean = false,
        searchVisible: Boolean = false,
        groupFilter: String? = null,
    ) = ShelfUiState(
        selectionMode = selectionMode,
        searchVisible = searchVisible,
        groupFilter = groupFilter,
    )

    @Test
    fun `平铺书架按返回交给上层`() {

        assertEquals(ShelfBackTarget.PAGE, ShelfInteractionRules.backTarget(state()))
    }

    @Test
    fun `多选态按返回先退出多选`() {
        assertEquals(
            ShelfBackTarget.EXIT_SELECTION,
            ShelfInteractionRules.backTarget(state(selectionMode = true)),
        )
    }

    @Test
    fun `多选优先于搜索`() {

        assertEquals(
            ShelfBackTarget.EXIT_SELECTION,
            ShelfInteractionRules.backTarget(state(selectionMode = true, searchVisible = true)),
        )
    }

    @Test
    fun `搜索态按返回先收起搜索`() {
        assertEquals(
            ShelfBackTarget.EXIT_SEARCH,
            ShelfInteractionRules.backTarget(state(searchVisible = true)),
        )
    }

    @Test
    fun `搜索优先于分组`() {

        assertEquals(
            ShelfBackTarget.EXIT_SEARCH,
            ShelfInteractionRules.backTarget(state(searchVisible = true, groupFilter = "g1")),
        )
    }

    @Test
    fun `分组内按返回回到分类书架_不能落到退出应用`() {
        assertEquals(
            ShelfBackTarget.EXIT_GROUP,
            ShelfInteractionRules.backTarget(state(groupFilter = "g1")),
        )
    }

    @Test
    fun `只要在分组里_返回就一定有人接`() {

        for (selection in listOf(false, true)) {
            for (search in listOf(false, true)) {
                val target = ShelfInteractionRules.backTarget(
                    state(selectionMode = selection, searchVisible = search, groupFilter = "g1"),
                )
                assertEquals(
                    "多选=$selection 搜索=$search 时返回键落在了 PAGE（会退出应用）",
                    false,
                    target == ShelfBackTarget.PAGE,
                )
            }
        }
    }
}
