package com.iread.core.data

import android.content.Context
import com.iread.core.data.repo.BookRepository
import com.iread.core.data.repo.PrefsRepository
import com.iread.core.data.repo.BookStyleOverrideStore
import com.iread.core.data.repo.ReaderPresetStore
import com.iread.core.data.repo.ReaderStyleResolver
import com.iread.core.data.repo.ReaderStyleStore
import com.iread.core.data.repo.ReaderRepository
import com.iread.core.data.repo.ShelfRepository
import com.iread.core.data.repo.StatsRepository
import com.iread.core.data.usecase.DerivedContentInvalidator
import com.iread.core.database.IReadDatabase

/** 数据层门面：提供数据库、偏好与各仓储实例。 */
class IReadData private constructor(
    val database: IReadDatabase,
    val books: BookRepository,
    val shelf: ShelfRepository,
    val reader: ReaderRepository,
    val stats: StatsRepository,
    val prefs: PrefsRepository,

    val readerStyle: ReaderStyleStore,

    val bookStyleOverride: BookStyleOverrideStore,

    val readerStyleResolver: ReaderStyleResolver,

    val readerPresets: ReaderPresetStore,
) {

    fun close() = database.close()

    companion object {

        fun create(
            context: Context,
            databaseName: String = IReadDatabase.NAME,
            clock: () -> Long = System::currentTimeMillis,

            derived: DerivedContentInvalidator = DerivedContentInvalidator { },
        ): IReadData {

            val db = IReadDatabase.buildSafely(context.applicationContext, databaseName)
            val prefs = PrefsRepository(db, clock)

            val styleStore = ReaderStyleStore(prefs)
            val overrideStore = BookStyleOverrideStore(db)
            return IReadData(
                database = db,
                books = BookRepository(db, clock, derived),
                shelf = ShelfRepository(db, clock),
                reader = ReaderRepository(db, clock),
                stats = StatsRepository(db, prefs, clock),
                prefs = prefs,

                readerStyle = styleStore,
                bookStyleOverride = overrideStore,
                readerPresets = ReaderPresetStore(prefs),
                readerStyleResolver = ReaderStyleResolver(
                    global = styleStore,
                    overrides = overrideStore,
                    prefs = prefs,
                ),
            )
        }
    }
}
