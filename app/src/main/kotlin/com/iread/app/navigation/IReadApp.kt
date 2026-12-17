package com.iread.app.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadType
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.iread.app.IReadApplication
import com.iread.app.R
import com.iread.app.fonts.FontManagerSheet
import com.iread.app.import.BatchImportResultCard
import com.iread.app.import.FolderImportScanner
import com.iread.app.import.ImportCandidate
import com.iread.app.import.ImportProgressOverlay
import com.iread.app.import.ImportTask
import com.iread.core.data.font.LocalFont
import com.iread.core.data.usecase.ImportOutcome
import com.iread.core.model.ReaderStyle
import com.iread.core.storage.DirEntry
import com.iread.feature.backup.BackupScreen
import com.iread.feature.bookshelf.BookshelfScreen
import com.iread.feature.bookshelf.relinkMessage
import com.iread.feature.reader.ReaderScreen
import com.iread.feature.bookshelf.ShelfManageScreen
import com.iread.feature.settings.AboutScreen
import com.iread.feature.settings.SettingsScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 应用内页面路由。 */
object Routes {
    const val BOOKSHELF = "bookshelf"
    const val FILE_MANAGER = "filemanager"
    const val SETTINGS = "settings"
    const val STATISTICS = "statistics"
    const val BACKUP = "backup"

    const val BACKUP_EXPORT = "backup_export"
    const val ABOUT = "about"

    const val SHELF_MANAGE = "shelf/manage"
    const val READER = "reader"

    fun reader(bookId: String): String = "$READER/$bookId"
}

internal enum class TabGlyph { SHELF, FOLDER, SETTINGS }

internal data class TabItem(
    val route: String,
    val labelRes: Int,
    val glyph: TabGlyph,
)

@Composable
private fun bottomTabs(): List<TabItem> = buildList {
    add(TabItem(Routes.BOOKSHELF, R.string.tab_bookshelf, TabGlyph.SHELF))
    fileManagerTabItem()?.let { add(it) }
    add(TabItem(Routes.SETTINGS, R.string.tab_settings, TabGlyph.SETTINGS))
}

/** 根组合：导航、底部栏与全局导入流程。 */
@Composable
fun IReadApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val tabs = bottomTabs()

    var shelfSelectionMode by remember { mutableStateOf(false) }
    val showBottomBar = tabs.any { it.route == currentRoute } && !shelfSelectionMode

    val app = LocalContext.current.applicationContext as IReadApplication
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        app.sweepOrphanArtifacts()
    }

    val importTask = remember(app) { ImportTask(scope, app.bookImporter) }

    var duplicatePrompt by remember { mutableStateOf<DuplicatePrompt?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult

        importTask.start(uri.toString()) { outcome ->
            if (outcome == null) {
                Toast.makeText(context, "已取消导入", Toast.LENGTH_SHORT).show()
            } else if (outcome is ImportOutcome.SkippedDuplicate) {
                duplicatePrompt = DuplicatePrompt(outcome.bookId, uri.toString())
            } else {
                Toast.makeText(context, importMessage(outcome), Toast.LENGTH_LONG).show()

                openableBookId(outcome)?.let { navController.navigate(Routes.reader(it)) }
            }
        }
    }

    val launchImport: () -> Unit = {
        importLauncher.launch(arrayOf("*/*"))
    }

    var scanningFolder by remember { mutableStateOf(false) }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    val folderImportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
            if (treeUri == null) {

                Toast.makeText(
                    context,
                    "没有选择文件夹。注意：系统不允许授权「内部存储」或「下载」的根目录，请选择里面的子文件夹",
                    Toast.LENGTH_LONG,
                ).show()
                return@rememberLauncherForActivityResult
            }

            val persisted = app.uriPermissions.takePersistableReadWrite(treeUri)
            scanningFolder = true
            scanJob = scope.launch {
                try {
                    val scan = try {
                        app.folderScanner.scan(treeUri.toString())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Toast.makeText(
                            context,
                            "打不开这个文件夹：${e.message ?: "读取被系统拒绝"}。换一个子文件夹再试通常可行",
                            Toast.LENGTH_LONG,
                        ).show()
                        return@launch
                    }
                    when {

                        scan.isEmpty && scan.unreadableDirs > 0 ->
                            Toast.makeText(
                                context,
                                "没能读到书：${scan.unreadableDirs} 个子文件夹进不去。" +
                                    "别选「内部存储」或「下载」的根目录，选里面具体的子文件夹再试",
                                Toast.LENGTH_LONG,
                            ).show()

                        scan.isEmpty ->
                            Toast.makeText(context, "这个文件夹里没有 TXT 或 EPUB", Toast.LENGTH_LONG).show()

                        else -> {

                            val notes = buildList {
                                if (scan.truncated) {
                                    add("文件太多，只导入前 ${scan.files.size} 本")
                                }
                                if (scan.oversizedDirs > 0) {
                                    add("${scan.oversizedDirs} 个目录太大，每个只取了前 ${FolderImportScanner.MAX_ENTRIES_PER_DIR} 项")
                                }
                            }
                            if (notes.isNotEmpty()) {
                                Toast.makeText(context, notes.joinToString("；"), Toast.LENGTH_LONG).show()
                            }

                            importTask.startBatch(
                                scan.files.map { ImportCandidate(it.uri, it.name, it.sizeBytes) },
                            )
                        }
                    }
                    if (!persisted) {
                        Toast.makeText(
                            context,
                            "本次可用，但系统没有授予长期访问权限：重启 App 后可能需要重新选择这个文件夹",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                } finally {
                    scanningFolder = false
                    scanJob = null
                }
            }
        }
    val launchImportFolder: () -> Unit = { folderImportLauncher.launch(null) }

    val importFromFileManager: (DirEntry) -> Unit = { entry ->
        importTask.start(entry.uri, displayName = entry.name) { outcome ->
            if (outcome == null) {
                Toast.makeText(context, "已取消导入", Toast.LENGTH_SHORT).show()
            } else if (outcome is ImportOutcome.SkippedDuplicate) {
                duplicatePrompt = DuplicatePrompt(outcome.bookId, entry.uri, entry.name)
            } else {
                Toast.makeText(context, importMessage(outcome), Toast.LENGTH_LONG).show()
                openableBookId(outcome)?.let { navController.navigate(Routes.reader(it)) }
            }
        }
    }

    val importSelectedFiles: (List<DirEntry>) -> Unit = { entries ->
        if (entries.isEmpty()) {
            Toast.makeText(context, "选中的文件里没有可导入的 TXT 或 EPUB", Toast.LENGTH_SHORT).show()
        } else {
            importTask.startBatch(entries.map { ImportCandidate(it.uri, it.name, it.sizeBytes) })
        }
    }

    val openExternally: (DirEntry) -> Unit = { entry ->
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse(entry.uri), mimeOf(entry.name))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val opened = runCatching { context.startActivity(intent) }.isSuccess
        if (!opened) Toast.makeText(context, "没有能打开这个文件的应用", Toast.LENGTH_LONG).show()
    }

    val shareEntries: (List<DirEntry>) -> Unit = { entries ->
        val files = entries.filterNot { it.isDirectory }
        when {
            files.isEmpty() ->
                Toast.makeText(context, "文件夹不能分享", Toast.LENGTH_SHORT).show()

            files.size == 1 -> {
                val uri = Uri.parse(files.single().uri)
                val intent = Intent(Intent.ACTION_SEND)
                    .setType(mimeOf(files.single().name))
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val shared = runCatching {
                    context.startActivity(Intent.createChooser(intent, "分享"))
                }.isSuccess
                if (!shared) Toast.makeText(context, "没有能接收分享的应用", Toast.LENGTH_LONG).show()
            }

            else -> {
                val uris = ArrayList(files.map { Uri.parse(it.uri) })
                val intent = Intent(Intent.ACTION_SEND_MULTIPLE)
                    .setType("*/*")
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val shared = runCatching {
                    context.startActivity(Intent.createChooser(intent, "分享 ${files.size} 个文件"))
                }.isSuccess
                if (!shared) Toast.makeText(context, "没有能接收分享的应用", Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {

                AppBottomBar(
                    tabs = tabs,
                    currentRoute = currentRoute,
                    onSelect = { tab ->
                        if (currentRoute != tab.route) {

                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                )
            }
        },
    ) { innerPadding ->

        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = Routes.BOOKSHELF,
                modifier = Modifier.fillMaxSize(),
            ) {
                composable(Routes.BOOKSHELF) {
                    BookshelfScreen(
                        modifier = Modifier.padding(innerPadding),
                        books = app.data.books,
                        shelf = app.data.shelf,
                        prefs = app.data.prefs,

                        relink = app.bookRelink,

                        files = app.bookFiles,
                        onOpenBook = { bookId -> navController.navigate(Routes.reader(bookId)) },
                        onOpenImport = launchImport,
                        onOpenImportFolder = launchImportFolder,
                        onSelectionModeChange = { shelfSelectionMode = it },
                        onOpenManage = { navController.navigate(Routes.SHELF_MANAGE) },
                    )
                }

                fileManagerDestination(
                    app = app,
                    onOpenBook = { bookId -> navController.navigate(Routes.reader(bookId)) },
                    onImportFile = importFromFileManager,
                    onImportFiles = importSelectedFiles,
                    onOpenExternally = openExternally,
                    onShare = shareEntries,
                )

                composable(Routes.SETTINGS) {

                    val globalStyle by app.data.readerStyle.observe()
                        .collectAsState(initial = ReaderStyle.Default)
                    var showFonts by remember { mutableStateOf(false) }

                    var fontList by remember { mutableStateOf(emptyList<LocalFont>()) }
                    LaunchedEffect(globalStyle.fontId, showFonts) {
                        fontList = try {
                            app.fonts.list()
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }

                    SettingsScreen(
                        modifier = Modifier.padding(innerPadding),

                        styleStore = app.data.readerStyle,
                        onOpenBackup = { navController.navigate(Routes.BACKUP) },
                        onExportBackup = { navController.navigate(Routes.BACKUP_EXPORT) },

                        stats = app.data.stats,

                        cache = app.cacheStats,

                        maintenance = app.dataMaintenance,

                        presetStore = app.data.readerPresets,
                        localFontLabel = fontList.firstOrNull { it.id == globalStyle.fontId }?.displayName,
                        localFontCount = fontList.size,
                        onOpenFonts = { showFonts = true },

                        onOpenAbout = { navController.navigate(Routes.ABOUT) },
                    )

                    if (showFonts) {
                        FontManagerSheet(
                            store = app.fonts,
                            currentFontId = globalStyle.fontId,
                            onPick = { fontId ->

                                scope.launch {
                                    app.data.readerStyle.save(globalStyle.copy(fontId = fontId))
                                }
                            },
                            onDismiss = { showFonts = false },
                        )
                    }
                }

                composable("${Routes.READER}/{bookId}") { entry ->
                    ReaderScreen(
                        bookId = entry.arguments?.getString("bookId").orEmpty(),
                        gateway = app.readerGateway,
                        onBack = { navController.popBackStack() },

                        onBookOpened = com.iread.core.data.benchmark.OpenTraceLog::record,
                    )
                }

                composable(Routes.BACKUP_EXPORT) {
                    BackupScreen(
                        modifier = Modifier.padding(innerPadding),
                        repository = app.backupRepository,
                        onBack = { navController.popBackStack() },
                        autoExport = true,
                    )
                }
                composable(Routes.BACKUP) {
                    BackupScreen(
                        modifier = Modifier.padding(innerPadding),
                        repository = app.backupRepository,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.SHELF_MANAGE) {
                    ShelfManageScreen(
                        modifier = Modifier.padding(innerPadding),
                        shelf = app.data.shelf,
                        books = app.data.books,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.ABOUT) {
                    val openTraces by com.iread.core.data.benchmark.OpenTraceLog.traces
                        .collectAsState()
                    AboutScreen(
                        modifier = Modifier.padding(innerPadding),
                        onBack = { navController.popBackStack() },
                        openTraces = openTraces,
                        onClearOpenTraces = com.iread.core.data.benchmark.OpenTraceLog::clear,
                    )
                }
            }

            ImportProgressOverlay(
                state = importTask.state,

                onCancel = {
                    if (scanningFolder) scanJob?.cancel() else importTask.cancel()
                },
                scanning = if (scanningFolder) "正在扫描文件夹" else null,
            )

            importTask.result?.let { summary ->
                BatchImportResultCard(
                    summary = summary,
                    onRetryFailed = { importTask.retryFailed() },
                    onDismiss = { importTask.dismissResult() },
                    onResume = { importTask.resumeBatch() },
                )
            }

            duplicatePrompt?.let { prompt ->
                DuplicateImportDialog(
                    fileName = prompt.fileName,
                    onOverwrite = {
                        duplicatePrompt = null
                        scope.launch {
                            val message = relinkMessage(app.bookRelink.relink(prompt.bookId, prompt.uri))
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                    },

                    onImportAnyway = {
                        val target = prompt
                        duplicatePrompt = null
                        importTask.start(target.uri, target.fileName, force = true) { outcome ->
                            if (outcome == null) {
                                Toast.makeText(context, "已取消导入", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, importMessage(outcome), Toast.LENGTH_LONG).show()
                                openableBookId(outcome)?.let { navController.navigate(Routes.reader(it)) }
                            }
                        }
                    },
                    onOpenExisting = {
                        duplicatePrompt = null
                        navController.navigate(Routes.reader(prompt.bookId))
                    },
                    onDismiss = { duplicatePrompt = null },
                )
            }
        }
    }
}

@Composable
private fun DuplicateImportDialog(
    fileName: String?,
    onOverwrite: () -> Unit,

    onImportAnyway: () -> Unit,
    onOpenExisting: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("这本书已经在书架里了") },
        text = {
            Column {
                Text(
                    buildString {
                        if (!fileName.isNullOrBlank()) {
                            append("「$fileName」与书架里的书内容完全相同。")
                        } else {
                            append("这个文件与书架里的书内容完全相同。")
                        }
                        append("\n\n如果是换了位置后重新导入，选「覆盖」最省事：")
                        append("书架里那条记录会改指向这个文件，进度、书签和笔记都保留。")
                    },
                    style = IReadType.Body,
                    color = IReadColor.TextPrimary,
                )

                DuplicateOptionRow(
                    title = "打开已有的",
                    subtitle = "直接打开书架上那一本，不新建记录",
                    onClick = onOpenExisting,
                )
                DuplicateOptionRow(
                    title = "仍然导入",
                    subtitle = "另外建一条记录，两份各自记进度",
                    onClick = onImportAnyway,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onOverwrite) {
                Text(text = "覆盖", style = IReadType.Body, color = IReadColor.Brand)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消", style = IReadType.Body, color = IReadColor.TextSecondary)
            }
        },
    )
}

@Composable
private fun DuplicateOptionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
            Text(text = title, style = IReadType.Body, color = IReadColor.TextPrimary)
            Text(text = subtitle, style = IReadType.Caption, color = IReadColor.TextSecondary)
        }
        Text(text = "›", style = IReadType.Body, color = IReadColor.TextSecondary)
    }
}

private data class DuplicatePrompt(
    val bookId: String,
    val uri: String,
    val fileName: String? = null,
)

private fun importMessage(outcome: ImportOutcome): String = when (outcome) {
    is ImportOutcome.Imported -> "已导入，共 ${outcome.chapterCount} 章"
    is ImportOutcome.OpenedExisting ->
        if (outcome.permissionLost) "书架上已有这本书，但源文件授权已失效，请重新关联" else "书架上已有这本书"
    is ImportOutcome.SkippedDuplicate -> "这本书已经在书架里了"
    is ImportOutcome.Failed -> when (outcome.reason) {
        ImportOutcome.Failure.SOURCE_UNAVAILABLE -> "打不开这个文件：可能已被移动或授权已失效"

        ImportOutcome.Failure.PARSE_ERROR ->
            "解析失败：文件可能已损坏，或不是 TXT / EPUB" +
                (outcome.detail?.let { "（$it）" } ?: "")
        ImportOutcome.Failure.EMPTY_CONTENT -> "这个文件没有可读内容"

        ImportOutcome.Failure.DRM_PROTECTED -> "这本书有 DRM 加密保护，无法打开"
    }
}

private fun openableBookId(outcome: ImportOutcome): String? = when (outcome) {
    is ImportOutcome.Imported -> outcome.bookId
    is ImportOutcome.SkippedDuplicate -> outcome.bookId
    is ImportOutcome.OpenedExisting -> outcome.bookId.takeUnless { outcome.permissionLost }
    is ImportOutcome.Failed -> null
}

private fun mimeOf(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
    "txt" -> "text/plain"
    "epub" -> "application/epub+zip"
    "pdf" -> "application/pdf"
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "mp3" -> "audio/mpeg"
    "mp4" -> "video/mp4"
    else -> "*/*"
}
