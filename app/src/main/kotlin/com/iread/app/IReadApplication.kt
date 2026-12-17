package com.iread.app

import android.app.Application
import android.graphics.Typeface
import com.iread.app.bookshelf.FileShelfFilePort
import com.iread.app.fonts.FileFontStore
import com.iread.app.import.BookImporter
import com.iread.app.import.BookParsingRouter
import com.iread.app.import.EpubBookParsingAdapter
import com.iread.app.import.FolderImportScanner
import com.iread.app.import.RelinkBookAction
import com.iread.app.import.TxtBookParsingAdapter
import com.iread.app.reading.EpubArtifactStore
import com.iread.app.reading.FileCoverStore
import com.iread.feature.settings.CacheStats
import com.iread.feature.settings.CacheStatsSource
import com.iread.app.reading.IReadReaderGateway
import com.iread.core.data.IReadData
import com.iread.core.data.backup.BackupRepository
import com.iread.core.data.font.LocalFontStore
import com.iread.core.data.usecase.BookParsingPort
import com.iread.core.data.usecase.DerivedContentInvalidator
import com.iread.core.data.usecase.ImportBookUseCase
import com.iread.core.data.usecase.RebuildChaptersUseCase
import com.iread.core.data.usecase.RelinkBookUseCase
import com.iread.core.data.usecase.RoomImportSink
import com.iread.core.data.usecase.RoomRebuildSink
import com.iread.core.database.IReadDatabase
import com.iread.core.storage.DirectoryAccess
import com.iread.core.storage.DirectoryWriter
import com.iread.core.storage.DocumentSourceAccess
import com.iread.core.storage.DocumentTreeAccess
import com.iread.core.storage.DocumentTreeWriter
import com.iread.core.storage.SourceAccess
import com.iread.core.storage.UriPermissionStore
import com.iread.feature.bookshelf.ShelfFilePort
import com.iread.feature.bookshelf.ShelfRelinkPort
import com.iread.feature.reader.ReaderGateway
import com.iread.feature.reader.ReaderFonts
import java.io.File

/** 应用入口：初始化全局状态并完成依赖装配。 */
class IReadApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        installCrashLogger()

        kotlin.concurrent.thread(isDaemon = true, name = "derived-cleanup") {
            runCatching { java.io.File(filesDir, "epub").deleteRecursively() }
        }
        ReaderFonts.install { id ->
            fonts.fileOf(id)?.let { file -> runCatching { Typeface.createFromFile(file) }.getOrNull() }
        }
    }

    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val text = buildString {
                    appendLine("time=${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())}")
                    appendLine("thread=${thread.name}")
                    appendLine("device=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} / SDK ${android.os.Build.VERSION.SDK_INT}")
                    appendLine("version=${packageManager.getPackageInfo(packageName, 0).versionName}")
                    appendLine(error.stackTraceToString())
                }
                java.io.File(filesDir, "crash_last.txt").writeText(text)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    val fonts: LocalFontStore by lazy { FileFontStore(this) }

    val data: IReadData by lazy {
        IReadData.create(
            context = this,
            derived = DerivedContentInvalidator { bookId ->
                epubArtifacts.invalidate(bookId)

                covers.invalidate(bookId)
            },
        )
    }

    val sourceAccess: SourceAccess by lazy { DocumentSourceAccess(this) }

    val uriPermissions: UriPermissionStore by lazy { UriPermissionStore(this) }

    val parsing: BookParsingPort by lazy {
        BookParsingRouter(txt = TxtBookParsingAdapter(), epub = EpubBookParsingAdapter())
    }

    val bookImporter: BookImporter by lazy {
        BookImporter(
            useCase = ImportBookUseCase(
                sink = RoomImportSink(data.database),
                parsing = parsing,
                access = sourceAccess,

                covers = covers,
            ),
            permissions = uriPermissions,
        )
    }

    val cacheStats: CacheStatsSource by lazy {
        object : CacheStatsSource {
            override suspend fun stats(): CacheStats = CacheStats(
                derivedBytes = epubArtifacts.totalBytes(),
                coverBytes = covers.totalBytes(),
            )

            override suspend fun clearDerived(): Long = epubArtifacts.clearAll()
        }
    }

    val covers: FileCoverStore by lazy {
        FileCoverStore(root = File(filesDir, "covers"))
    }

    val dataMaintenance: com.iread.feature.settings.DataMaintenancePort by lazy {
        object : com.iread.feature.settings.DataMaintenancePort {
            override suspend fun annotationCount(): Int = data.reader.annotationCount()

            override suspend fun clearAnnotations(): Int = data.reader.clearAllAnnotations()

            override suspend fun sessionCount(): Int = data.stats.sessionCount()

            override suspend fun clearSessions(): Int = data.stats.clearSessions()
        }
    }

    val backupRepository: BackupRepository by lazy {
        BackupRepository(
            db = data.database,
            parsing = parsing,
            access = sourceAccess,
            appVersion = BuildConfig.VERSION_NAME,
        )
    }

    val epubArtifacts: EpubArtifactStore by lazy {

        EpubArtifactStore(root = File(filesDir, "derived/epub-v2"), access = sourceAccess)
    }

    suspend fun sweepOrphanArtifacts(): Long = runCatching {
        val ids = data.books.allIds().toSet()
        epubArtifacts.purgeOrphans(ids) + covers.purgeOrphans(ids)
    }.getOrDefault(0L)

    val bookRelink: ShelfRelinkPort by lazy {
        RelinkBookAction(
            useCase = RelinkBookUseCase(
                sink = data.books,
                parsing = parsing,
                access = sourceAccess,

                invalidator = DerivedContentInvalidator { bookId ->
                    epubArtifacts.invalidate(bookId)
                    covers.invalidate(bookId)
                },
            ),
            permissions = uriPermissions,
        )
    }

    val bookFiles: ShelfFilePort by lazy {
        FileShelfFilePort(context = this, covers = covers)
    }

    val chapterRebuild: RebuildChaptersUseCase by lazy {
        RebuildChaptersUseCase(
            sink = RoomRebuildSink(data.database),
            parsing = parsing,
            access = sourceAccess,
        )
    }

    val readerGateway: ReaderGateway by lazy {
        IReadReaderGateway(
            books = data.books,
            reader = data.reader,
            styleResolver = data.readerStyleResolver,
            presetStore = data.readerPresets,
            access = sourceAccess,
            stats = data.stats,
            epubArtifacts = epubArtifacts,
            chapterRebuild = chapterRebuild,
        )
    }

    val database: IReadDatabase get() = data.database

    val directoryTree: DirectoryAccess by lazy { DocumentTreeAccess(this) }

    val directoryWriter: DirectoryWriter by lazy { DocumentTreeWriter(this) }

    val folderScanner: FolderImportScanner by lazy { FolderImportScanner(directoryTree) }

}
