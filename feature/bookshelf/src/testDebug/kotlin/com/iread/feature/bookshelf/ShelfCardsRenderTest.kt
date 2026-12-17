package com.iread.feature.bookshelf

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.theme.IReadTheme
import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ShelfCardsRenderTest {

    @get:Rule
    val compose = createComposeRule()

    private val book = Book(
        id = "b1",
        title = "三体全集",
        author = "刘慈欣",
        format = BookFormat.TXT,
        categoryId = "default",
        sourceUri = "content://test/b1.txt",
        fileSize = 1024L * 1024,
    )

    @Test
    fun `网格卡封面里画的是完整书名`() {
        compose.setContent {
            IReadTheme(darkTheme = false) {

                androidx.compose.foundation.layout.Box(Modifier.width(121.dp)) {
                    BookGridCard(
                        book = book,
                        selected = false,
                        selectionMode = false,
                        onClick = {},
                        onLongClick = {},
                    )
                }
            }
        }

        compose.onNodeWithText("三体全集").assertExists()

        compose.onAllNodesWithText("三").assertCountEquals(0)
    }

    private val readingBook = book.copy(
        id = "b2",
        title = "流浪地球",
        author = "刘慈欣",
        progressPercent = 37,
        chapterCount = 40,
        lastChapterIndex = 11,
        lastChapterTitle = "山雨欲来",
    )

    @Test
    fun `列表行显示作者格式与读到哪了`() {
        compose.setContent {
            IReadTheme(darkTheme = false) {
                BookListRow(
                    book = readingBook,
                    selected = false,
                    selectionMode = false,
                    onClick = {},
                    onLongClick = {},
                )
            }
        }

        compose.onNodeWithText("流浪地球").assertExists()

        compose.onNodeWithText("刘慈欣 · TXT", substring = true).assertExists()

        compose.onNodeWithText("已读 37% · 第 12 章 · 山雨欲来").assertExists()
    }

    @Test
    fun `列表行分组显示成员预览`() {
        compose.setContent {
            IReadTheme(darkTheme = false) {
                GroupListRow(
                    group = com.iread.core.model.Group(
                        id = "g1",
                        categoryId = "default",
                        name = "科幻",
                        memberCount = 1,
                    ),
                    covers = listOf(book),
                    onClick = {},
                )
            }
        }

        compose.onNodeWithText("科幻").assertExists()
        compose.onNodeWithText("分组 · 1 本书").assertExists()
        compose.onNodeWithText("三体全集 · 点击查看").assertExists()
    }

    @Test
    fun `列表行缩略图显示多行书名且右侧有完整书名`() {
        compose.setContent {
            IReadTheme(darkTheme = false) {
                BookListRow(
                    book = book,
                    selected = false,
                    selectionMode = false,
                    onClick = {},
                    onLongClick = {},
                )
            }
        }

        compose.onNodeWithText("三体全集").assertExists()
    }

    @Test
    fun `分组卡拼贴每格印书名`() {
        compose.setContent {
            IReadTheme(darkTheme = false) {
                androidx.compose.foundation.layout.Box(Modifier.width(121.dp)) {
                    GroupGridCard(
                        group = com.iread.core.model.Group(id = "g1", categoryId = "default", name = "科幻", memberCount = 1),
                        covers = listOf(book),
                        onClick = {},
                    )
                }
            }
        }

        compose.onNodeWithText("科幻").assertExists()
        compose.onNodeWithText("1 本").assertExists()

        compose.onNodeWithText("三体全集").assertExists()
    }
}
