package com.iread.core.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

interface SourceAccess {

    suspend fun checkAccess(uri: String): AccessState

    suspend fun openStream(uri: String): InputStream?

    suspend fun stat(uri: String): SourceStat?
}

enum class AccessState { GRANTED, PERMISSION_LOST, MISSING }

data class SourceStat(
    val displayName: String,
    val sizeBytes: Long,
    val lastModified: Long,
)

class DocumentSourceAccess(
    private val context: Context,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : SourceAccess {

    private val resolver: ContentResolver get() = context.contentResolver

    override suspend fun checkAccess(uri: String): AccessState = withContext(io) {
        val parsed = Uri.parse(uri)
        try {
            resolver.openInputStream(parsed)?.use { stream ->
                stream.read()
                AccessState.GRANTED
            } ?: AccessState.PERMISSION_LOST
        } catch (_: SecurityException) {
            AccessState.PERMISSION_LOST
        } catch (_: FileNotFoundException) {

            AccessState.MISSING
        } catch (_: IOException) {

            AccessState.PERMISSION_LOST
        }
    }

    override suspend fun openStream(uri: String): InputStream? = withContext(io) {
        try {
            resolver.openInputStream(Uri.parse(uri))
        } catch (_: SecurityException) {
            null
        } catch (_: FileNotFoundException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    override suspend fun stat(uri: String): SourceStat? = withContext(io) {
        val parsed = Uri.parse(uri)
        try {
            val cursor = resolver.query(
                parsed,
                arrayOf(
                    android.provider.OpenableColumns.DISPLAY_NAME,
                    android.provider.OpenableColumns.SIZE,
                    android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                ),
                null,
                null,
                null,
            )
            cursor?.use {
                if (!it.moveToFirst()) return@withContext null
                val name = it.getString(0) ?: parsed.lastPathSegment ?: ""
                val size = if (it.isNull(1)) 0L else it.getLong(1)
                val modified = if (it.isNull(2)) 0L else it.getLong(2)
                return@withContext SourceStat(name, size, modified)
            }
        } catch (_: SecurityException) {
            return@withContext null
        } catch (_: IOException) {
            return@withContext null
        }
        return@withContext null
    }
}

class LocalFileSourceAccess(
    private val root: File? = null,
) : SourceAccess {

    override suspend fun checkAccess(uri: String): AccessState {
        val file = resolve(uri) ?: return AccessState.PERMISSION_LOST
        return when {
            file.isFile && file.canRead() -> AccessState.GRANTED
            file.exists() -> AccessState.PERMISSION_LOST
            else -> AccessState.MISSING
        }
    }

    override suspend fun openStream(uri: String): InputStream? {
        val file = resolve(uri) ?: return null
        return if (file.isFile) file.inputStream() else null
    }

    override suspend fun stat(uri: String): SourceStat? {
        val file = resolve(uri) ?: return null
        if (!file.exists()) return null
        return SourceStat(file.name, file.length(), file.lastModified())
    }

    private fun resolve(uri: String): File? {
        if (!uri.startsWith("file:")) return null
        val file = fileOf(uri) ?: return null
        val base = root ?: return file

        return if (file.canonicalPath.startsWith(base.canonicalPath)) file else null
    }

    private fun fileOf(uri: String): File? = try {
        File(java.net.URI(uri))
    } catch (_: Exception) {

        runCatching { File(uri.removePrefix("file://").removePrefix("file:")) }.getOrNull()
    }
}

class UriPermissionStore(private val context: Context) {

    fun takePersistableRead(uri: Uri): Boolean = try {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        true
    } catch (_: SecurityException) {
        false
    }

    fun takePersistableReadWrite(uri: Uri): Boolean = try {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        true
    } catch (_: SecurityException) {
        takePersistableRead(uri)
    }

    fun release(uri: Uri) {
        try {
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {

        }
    }

    fun persistedReadUris(): Set<String> = context.contentResolver.persistedUriPermissions
        .filter { it.isReadPermission }
        .map { it.uri.toString() }
        .toSet()

    fun canRead(uri: Uri): Boolean = try {
        context.checkUriPermission(
            uri,
            Process.myPid(),
            Process.myUid(),
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    } catch (_: SecurityException) {
        false
    }
}
