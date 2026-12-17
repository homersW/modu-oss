package com.iread.core.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SimpleSQLiteQuery
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val databaseName = "iread-migration-test.db"

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun `v1 升到当前版本后书和书签都还在，新列拿到默认值`() {
        createHistoricalDatabase(1)
        seedV1Data()

        val database = openDatabase()

        val books = runBlocking { database.bookDao().allBooks() }
        assertEquals("升级后书不能少", 1, books.size)
        val book = books.single()
        assertEquals("斗破苍穹", book.title)
        assertEquals("升级后旧列的值不能变", 42, book.progressPercent)
        assertNull("encoding 是 v2 才加的列，老书应该是空（下次打开会重新检测一次编码）", book.encoding)

        val bookmarks = runBlocking { database.readerDao().allBookmarks() }
        assertEquals("升级后书签不能少", 1, bookmarks.size)
        val bookmark = bookmarks.single()
        assertEquals("第三章", bookmark.chapterTitle)
        assertEquals("老书签没有摘录，升级后是空串而不是 null", "", bookmark.quote)
        assertEquals("老书签不该被升级打成「待校正」", "RESOLVED", bookmark.locateState)
    }

    @Test
    fun `每一个历史版本都能单独升到当前版本，且表一张不少`() {
        val current = currentSchemaVersion()
        val expectedTables = readSchema(current).tables.keys

        for (version in 1 until current) {
            context.deleteDatabase(databaseName)
            createHistoricalDatabase(version)

            val database = openDatabase()
            try {

                val actualVersion = database.openHelper.writableDatabase.version
                assertEquals("v$version 没升到 v$current", current, actualVersion)

                val actualTables = tableNames(database)
                assertEquals("v$version → v$current 之后表集合不对", expectedTables, actualTables)
            } finally {
                database.close()
            }
        }
    }

    @Test
    fun `空库从零建出来的结构与迁移上来的结构一致`() {

        val fresh = openDatabase()
        val freshTables = try {
            tableNames(fresh)
        } finally {
            fresh.close()
        }

        context.deleteDatabase(databaseName)
        createHistoricalDatabase(1)
        val migrated = openDatabase()
        val migratedTables = try {
            tableNames(migrated)
        } finally {
            migrated.close()
        }

        assertEquals(freshTables, migratedTables)
    }

    private fun openDatabase(): IReadDatabase =
        Room.databaseBuilder(context, IReadDatabase::class.java, databaseName)
            .addMigrations(*IReadDatabase.ALL_MIGRATIONS)

            .allowMainThreadQueries()
            .build()

    private fun createHistoricalDatabase(version: Int) {
        val snapshot = readSchema(version)
        val database = context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null)
        try {
            snapshot.createStatements().forEach(database::execSQL)
            database.version = snapshot.version
        } finally {
            database.close()
        }
    }

    private fun seedV1Data() {
        val database = context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null)
        try {
            database.execSQL(
                "INSERT INTO categories (id, name, sortOrder, isDefault) VALUES ('cat_default', '图书', 0, 1)",
            )
            database.execSQL(
                """
                INSERT INTO books (
                    id, title, author, format, categoryId, sourceUri, sourceState,
                    fileSize, pinned, readState, progressPercent, createdAt, updatedAt
                ) VALUES ('b1', '斗破苍穹', '天蚕土豆', 'TXT', 'cat_default', 'content://demo/b1', 'OK',
                    1024, 0, 'UNREAD', 42, 1700000000000, 1700000000000)
                """.trimIndent(),
            )
            database.execSQL(
                """
                INSERT INTO bookmarks (id, bookId, chapterIndex, charOffset, chapterTitle, createdAt)
                VALUES ('m1', 'b1', 2, 100, '第三章', 1700000001000)
                """.trimIndent(),
            )
        } finally {
            database.close()
        }
    }

    private fun tableNames(database: IReadDatabase): Set<String> =
        database.query(SimpleSQLiteQuery("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'"))
            .use { cursor ->
                val names = buildSet {
                    while (cursor.moveToNext()) add(cursor.getString(0))
                }
                assertTrue("库是空的，迁移根本没跑", names.isNotEmpty())

                names - setOf("room_master_table", "android_metadata")
            }
}
