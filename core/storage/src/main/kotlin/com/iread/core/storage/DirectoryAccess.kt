package com.iread.core.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.coroutines.coroutineContext

data class DirEntry(
    val uri: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L,
    val lastModified: Long = 0L,

    val parentUri: String = "",
)

interface DirectoryAccess {

    suspend fun canList(dirUri: String): Boolean

    suspend fun list(dirUri: String, limit: Int = Int.MAX_VALUE, offset: Int = 0): List<DirEntry>

    suspend fun createDirectory(parentUri: String, name: String): String?

    suspend fun displayName(uri: String): String?
}

class DirectoryAccessException(message: String, cause: Throwable? = null) : Exception(message, cause)

fun documentIdOfUri(uri: Uri): String =
    documentIdIn(uri.pathSegments)
        ?: throw IllegalArgumentException("不是 SAF 的 URI：$uri")

internal fun documentIdIn(pathSegments: List<String>): String? = when {

    pathSegments.size >= 2 && pathSegments[0] == SEGMENT_DOCUMENT -> pathSegments[1]

    pathSegments.size >= 4 &&
        pathSegments[0] == SEGMENT_TREE &&
        pathSegments[2] == SEGMENT_DOCUMENT -> pathSegments[3]

    pathSegments.size >= 2 && pathSegments[0] == SEGMENT_TREE -> pathSegments[1]

    else -> null
}

private const val SEGMENT_DOCUMENT = "document"
private const val SEGMENT_TREE = "tree"

class DocumentTreeAccess(
    private val context: Context,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : DirectoryAccess {

    private val resolver get() = context.contentResolver

    override suspend fun canList(dirUri: String): Boolean = withContext(io) {
        runCatching { queryChildren(dirUri, limit = 1) }.isSuccess
    }

    override suspend fun list(dirUri: String, limit: Int, offset: Int): List<DirEntry> = withContext(io) {
        try {
            queryChildren(dirUri, limit = limit, offset = offset)
        } catch (e: SecurityException) {
            throw DirectoryAccessException("这个目录的访问授权已经失效", e)
        } catch (e: FileNotFoundException) {
            throw DirectoryAccessException("这个目录已经不在了", e)
        } catch (e: IllegalArgumentException) {

            throw DirectoryAccessException("这个目录的地址格式认不出来", e)
        } catch (e: Exception) {
            throw DirectoryAccessException("打不开这个目录", e)
        }
    }

    override suspend fun createDirectory(parentUri: String, name: String): String? = withContext(io) {
        try {
            val parentDocument = DocumentsContract.buildDocumentUriUsingTree(
                Uri.parse(parentUri),
                documentIdOfUri(Uri.parse(parentUri)),
            )
            val created = DocumentsContract.createDocument(
                resolver,
                parentDocument,
                DocumentsContract.Document.MIME_TYPE_DIR,
                name,
            )
            created?.toString()
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun displayName(uri: String): String? = withContext(io) {
        runCatching {
            val documentUri = DocumentsContract.buildDocumentUriUsingTree(
                Uri.parse(uri),
                documentIdOfUri(Uri.parse(uri)),
            )
            resolver.query(
                documentUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun queryChildren(dirUri: String, limit: Int, offset: Int = 0): List<DirEntry> {
        val parsed = Uri.parse(dirUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            parsed,
            documentIdOfUri(parsed),
        )
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val out = ArrayList<DirEntry>()

        var index = 0
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext() && out.size < limit) {
                if (index++ < offset) continue
                val documentId = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                val mime = cursor.getString(2) ?: ""
                val size = if (cursor.isNull(3)) 0L else cursor.getLong(3)
                val modified = if (cursor.isNull(4)) 0L else cursor.getLong(4)
                out += DirEntry(
                    uri = DocumentsContract.buildDocumentUriUsingTree(parsed, documentId).toString(),
                    name = name,
                    isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                    sizeBytes = size,
                    lastModified = modified,
                    parentUri = dirUri,
                )
            }
        }
        return out
    }
}

class InMemoryDirectoryAccess : DirectoryAccess, DirectoryWriter {

    private val children = LinkedHashMap<String, MutableList<DirEntry>>()
    private val names = HashMap<String, String>()
    private val denied = HashSet<String>()

    fun addDirectory(parentUri: String, name: String): String {
        val uri = "$parentUri/$name"
        childList(parentUri) += DirEntry(uri = uri, name = name, isDirectory = true, parentUri = parentUri)

        childList(uri)
        names[uri] = name
        return uri
    }

    fun addFile(parentUri: String, name: String, size: Long = 1024L, modified: Long = 0L): String {
        val uri = "$parentUri/$name"
        childList(parentUri) += DirEntry(
            uri = uri,
            name = name,
            isDirectory = false,
            sizeBytes = size,
            lastModified = modified,
            parentUri = parentUri,
        )
        names[uri] = name
        return uri
    }

    fun registerRoot(uri: String, name: String) {
        names[uri] = name
        childList(uri)
    }

    fun deny(uri: String) {
        denied += uri
    }

    override suspend fun canList(dirUri: String): Boolean =
        dirUri !in denied && children.containsKey(dirUri) && isListable(dirUri)

    override suspend fun list(dirUri: String, limit: Int, offset: Int): List<DirEntry> {
        if (dirUri in denied) throw DirectoryAccessException("这个目录的访问授权已经失效")

        if (!isListable(dirUri)) {
            throw DirectoryAccessException("打不开这个目录", IllegalArgumentException("Invalid URI: $dirUri"))
        }
        val all = children[dirUri] ?: throw DirectoryAccessException("打不开这个目录")
        return all.drop(offset).take(limit)
    }

    private fun isListable(uri: String): Boolean {
        if (!uri.startsWith("content://")) return true
        if (!uri.contains("/document/")) return true
        return uri.contains("/tree/")
    }

    override suspend fun createDirectory(parentUri: String, name: String): String? =
        if (children.containsKey(parentUri)) addDirectory(parentUri, name) else null

    override suspend fun displayName(uri: String): String? = names[uri]

    override suspend fun delete(uri: String): Boolean {
        if (uri in denied) return false

        if (children[uri]?.isNotEmpty() == true) return false
        var removed = false
        children.values.forEach { list -> if (list.removeAll { it.uri == uri }) removed = true }
        if (!removed) return false
        children.remove(uri)
        names.remove(uri)
        return true
    }

    override suspend fun rename(uri: String, newName: String): String? {
        if (uri in denied) return null
        val parentUri = children.entries.firstOrNull { (_, list) -> list.any { it.uri == uri } }?.key
            ?: return null
        val list = children.getValue(parentUri)
        val index = list.indexOfFirst { it.uri == uri }
        if (index < 0) return null

        if (list.any { it.uri != uri && it.name == newName }) return null
        val old = list[index]
        val newUri = "$parentUri/$newName"
        list[index] = old.copy(uri = newUri, name = newName)
        names.remove(uri)
        names[newUri] = newName
        if (old.isDirectory) children.remove(uri)?.let { children[newUri] = it }
        return newUri
    }

    override suspend fun copy(
        entry: DirEntry,
        targetDirUri: String,
        onProgress: (Long, Long) -> Unit,
    ): TransferResult {
        if (targetDirUri in denied) return TransferResult.Failed("没有写入这个目录的权限")
        if (!children.containsKey(targetDirUri)) return TransferResult.Failed("目标目录打不开")
        if (entry.isDirectory && isInsideOf(targetDirUri, entry.uri)) {
            return TransferResult.Skipped("不能放进自己里面")
        }

        val name = uniqueName(targetDirUri, entry.name)
        val newUri = "$targetDirUri/$name"
        childList(targetDirUri) += DirEntry(
            uri = newUri,
            name = name,
            isDirectory = entry.isDirectory,
            sizeBytes = entry.sizeBytes,
            lastModified = entry.lastModified,
            parentUri = targetDirUri,
        )
        names[newUri] = name

        if (entry.isDirectory) {

            val source = children[entry.uri].orEmpty().toList()
            val target = childList(newUri)
            source.forEach { child ->
                val childUri = "$newUri/${child.name}"
                target += child.copy(uri = childUri, parentUri = newUri)
                names[childUri] = child.name
                if (child.isDirectory) children[childUri] = mutableListOf()
            }
        } else {
            onProgress(entry.sizeBytes, entry.sizeBytes)
        }
        return TransferResult.Done(newUri)
    }

    override suspend fun move(
        entry: DirEntry,
        targetDirUri: String,
        onProgress: (Long, Long) -> Unit,
    ): TransferResult {
        val copied = copy(entry, targetDirUri, onProgress)
        if (copied !is TransferResult.Done) return copied

        if (!delete(entry.uri)) return TransferResult.Partial(copied.uri, "原文件删不掉，两份都在")
        return copied
    }

    private fun uniqueName(dirUri: String, name: String): String {
        val taken = children[dirUri].orEmpty().map { it.name }.toSet()
        if (name !in taken) return name
        val base = name.substringBeforeLast('.', name)
        val ext = if (name.contains('.')) name.substringAfterLast('.') else ""
        var index = 1
        while (true) {
            val candidate = if (ext.isEmpty()) "$base ($index)" else "$base ($index).$ext"
            if (candidate !in taken) return candidate
            index++
        }
    }

    private fun isInsideOf(candidate: String, ancestor: String): Boolean =
        candidate == ancestor || candidate.startsWith("$ancestor/")

    private fun childList(uri: String): MutableList<DirEntry> = children.getOrPut(uri) { mutableListOf() }
}

sealed interface TransferResult {

    data class Done(val uri: String) : TransferResult

    data class Partial(val uri: String, val reason: String) : TransferResult

    data class Skipped(val reason: String) : TransferResult

    data class Failed(val reason: String) : TransferResult
}

interface DirectoryWriter {

    suspend fun delete(uri: String): Boolean

    suspend fun rename(uri: String, newName: String): String?

    suspend fun copy(
        entry: DirEntry,
        targetDirUri: String,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): TransferResult

    suspend fun move(
        entry: DirEntry,
        targetDirUri: String,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): TransferResult
}

class DocumentTreeWriter(
    private val context: Context,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : DirectoryWriter {

    private val resolver get() = context.contentResolver

    override suspend fun delete(uri: String): Boolean = withContext(io) {
        runCatching { DocumentsContract.deleteDocument(resolver, asDocumentUri(uri)) }.getOrDefault(false)
    }

    override suspend fun rename(uri: String, newName: String): String? = withContext(io) {
        runCatching {

            DocumentsContract.renameDocument(resolver, asDocumentUri(uri), newName)?.toString() ?: uri
        }.getOrNull()
    }

    override suspend fun copy(
        entry: DirEntry,
        targetDirUri: String,
        onProgress: (Long, Long) -> Unit,
    ): TransferResult = withContext(io) {
        if (entry.isDirectory) copyDirectory(entry, targetDirUri) else copyFile(entry, targetDirUri, onProgress)
    }

    override suspend fun move(
        entry: DirEntry,
        targetDirUri: String,
        onProgress: (Long, Long) -> Unit,
    ): TransferResult {
        val copied = copy(entry, targetDirUri, onProgress)
        if (copied !is TransferResult.Done) return copied
        return if (delete(entry.uri)) {
            copied
        } else {
            TransferResult.Partial(copied.uri, "原文件删不掉，两份都在")
        }
    }

    private fun copyDirectory(entry: DirEntry, targetDirUri: String): TransferResult = runCatching {
        DocumentsContract.copyDocument(resolver, asDocumentUri(entry.uri), asDocumentUri(targetDirUri))
    }.fold(
        onSuccess = { created ->
            if (created != null) {
                TransferResult.Done(created.toString())
            } else {

                TransferResult.Failed("这个位置不支持直接复制文件夹，请进去逐个复制")
            }
        },
        onFailure = { TransferResult.Failed("这台设备不支持直接复制文件夹，请进去逐个复制") },
    )

    private suspend fun copyFile(
        entry: DirEntry,
        targetDirUri: String,
        onProgress: (Long, Long) -> Unit,
    ): TransferResult {
        val parent = runCatching { asDocumentUri(targetDirUri) }.getOrNull()
            ?: return TransferResult.Failed("目标目录打不开")

        val created = runCatching {
            DocumentsContract.createDocument(resolver, parent, mimeOf(entry.name), entry.name)
        }.getOrNull() ?: return TransferResult.Failed("目标目录不接受新文件")

        return try {
            val source = resolver.openInputStream(asDocumentUri(entry.uri))
                ?: run {
                    deleteQuietly(created)
                    return TransferResult.Failed("读不到源文件")
                }
            source.use { input ->
                val sink = resolver.openOutputStream(created)
                    ?: run {
                        deleteQuietly(created)
                        return TransferResult.Failed("写不进目标目录")
                    }
                sink.use { output ->
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    var copied = 0L
                    while (true) {

                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        onProgress(copied, entry.sizeBytes)
                    }
                    output.flush()
                }
            }
            TransferResult.Done(created.toString())
        } catch (e: CancellationException) {

            deleteQuietly(created)
            throw e
        } catch (e: Exception) {
            deleteQuietly(created)
            TransferResult.Failed(reasonOf(e))
        }
    }

    private fun deleteQuietly(uri: Uri) {
        runCatching { DocumentsContract.deleteDocument(resolver, uri) }
    }

    private fun mimeOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return "application/octet-stream"
        if (ext == "epub") return "application/epub+zip"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private fun reasonOf(e: Exception): String = when (e) {
        is SecurityException -> "没有写入这个目录的权限"
        is FileNotFoundException -> "目标目录已经不可写"
        is IOException -> "写入中断，存储可能已经满了"
        else -> "复制失败"
    }

    private fun asDocumentUri(uri: String): Uri = runCatching {
        val parsed = Uri.parse(uri)
        DocumentsContract.buildDocumentUriUsingTree(parsed, documentIdOfUri(parsed))
    }.getOrDefault(Uri.parse(uri))

    private companion object {

        const val COPY_BUFFER_BYTES = 64 * 1024
    }
}
