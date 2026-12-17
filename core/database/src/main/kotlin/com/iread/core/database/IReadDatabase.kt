package com.iread.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.iread.core.database.dao.BookDao
import com.iread.core.database.dao.BookStyleOverrideDao
import com.iread.core.database.dao.PrefsDao
import com.iread.core.database.dao.ReaderDao
import com.iread.core.database.dao.ShelfDao
import com.iread.core.database.dao.StatsDao
import com.iread.core.database.entity.BookEntity
import com.iread.core.database.entity.BookStyleOverrideEntity
import com.iread.core.database.entity.BookmarkEntity
import com.iread.core.database.entity.CategoryEntity
import com.iread.core.database.entity.ChapterEntity
import com.iread.core.database.entity.GroupEntity
import com.iread.core.database.entity.NoteEntity
import com.iread.core.database.entity.PreferenceEntity
import com.iread.core.database.entity.ReadingProgressEntity
import com.iread.core.database.entity.ReadingSessionEntity
import com.iread.core.database.entity.SearchHistoryEntity

/** 应用 Room 数据库（schema v3）。 */
@Database(
    entities = [
        BookEntity::class,
        CategoryEntity::class,
        GroupEntity::class,
        ChapterEntity::class,
        ReadingProgressEntity::class,
        BookmarkEntity::class,
        NoteEntity::class,
        ReadingSessionEntity::class,
        SearchHistoryEntity::class,
        PreferenceEntity::class,
        BookStyleOverrideEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class IReadDatabase : RoomDatabase() {

    abstract fun bookDao(): BookDao
    abstract fun shelfDao(): ShelfDao
    abstract fun readerDao(): ReaderDao
    abstract fun statsDao(): StatsDao
    abstract fun prefsDao(): PrefsDao
    abstract fun bookStyleOverrideDao(): BookStyleOverrideDao

    companion object {
        const val NAME = "iread.db"
        const val DEFAULT_CATEGORY_ID = "cat_default"
        const val DEFAULT_CATEGORY_NAME = "图书"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN encoding TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN quote TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN contextBefore TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN contextAfter TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN locateState TEXT NOT NULL DEFAULT 'RESOLVED'")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)

        private const val DEFAULT_CATEGORY_SQL =
            "INSERT OR IGNORE INTO categories (id, name, sortOrder, isDefault) " +
                "VALUES ('$DEFAULT_CATEGORY_ID', '$DEFAULT_CATEGORY_NAME', 0, 1)"

        fun buildSafely(context: Context, name: String = NAME): IReadDatabase {
            val first = build(context, name)
            if (runCatching { first.openHelper.writableDatabase }.isSuccess) return first
            runCatching { first.close() }
            runCatching {
                val base = context.getDatabasePath(name)
                val stamp = System.currentTimeMillis()
                listOf("", "-wal", "-shm").forEach { suffix ->
                    val f = java.io.File(base.path + suffix)
                    if (f.exists()) f.renameTo(java.io.File("${base.path}.corrupt-$stamp$suffix"))
                }
            }
            return build(context, name)
        }

        fun build(context: Context, name: String = NAME): IReadDatabase =
            Room.databaseBuilder(context, IReadDatabase::class.java, name)
                .addMigrations(*ALL_MIGRATIONS)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(DEFAULT_CATEGORY_SQL)
                    }

                    override fun onOpen(db: SupportSQLiteDatabase) {
                        db.execSQL(DEFAULT_CATEGORY_SQL)
                        db.execSQL(
                            "UPDATE books SET categoryId = '$DEFAULT_CATEGORY_ID' " +
                                "WHERE categoryId NOT IN (SELECT id FROM categories)",
                        )
                    }
                })
                .build()
    }
}
