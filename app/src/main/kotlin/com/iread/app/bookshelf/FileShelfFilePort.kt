package com.iread.app.bookshelf

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import com.iread.app.reading.FileCoverStore
import com.iread.feature.bookshelf.ShelfFilePort
import com.iread.feature.bookshelf.ShelfFileResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** 书架对源文件的操作：删除、分享与更换封面。 */
class FileShelfFilePort(
    private val context: Context,
    private val covers: FileCoverStore,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ShelfFilePort {

    private val resolver: ContentResolver get() = context.contentResolver

    override suspend fun deleteSource(uri: String): ShelfFileResult = withContext(io) {
        val parsed = runCatching { Uri.parse(uri) }.getOrNull()
            ?: return@withContext ShelfFileResult.Rejected("这个文件地址用不了")
        if (!DocumentsContract.isDocumentUri(context, parsed)) {
            return@withContext ShelfFileResult.Rejected("这个来源不支持删除")
        }
        try {

            if (DocumentsContract.deleteDocument(resolver, parsed)) {
                ShelfFileResult.Done()
            } else {
                ShelfFileResult.Rejected("没有写权限，系统不允许删除")
            }
        } catch (e: SecurityException) {
            ShelfFileResult.Rejected("没有写权限，系统不允许删除")
        } catch (e: IOException) {
            ShelfFileResult.Rejected("删除被系统拒绝")
        }
    }

    override fun share(uri: String, title: String): Boolean {
        val parsed = runCatching { Uri.parse(uri) }.getOrNull() ?: return false
        val mime = runCatching { resolver.getType(parsed) }.getOrNull() ?: "application/octet-stream"
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, parsed)
            putExtra(Intent.EXTRA_SUBJECT, title)

            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "分享「$title」").apply {

            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooser)
            true
        } catch (_: ActivityNotFoundException) {

            false
        } catch (_: SecurityException) {
            false
        }
    }

    override suspend fun importCover(bookId: String, imageUri: String): ShelfFileResult =
        withContext(io) {
            val parsed = runCatching { Uri.parse(imageUri) }.getOrNull()
                ?: return@withContext ShelfFileResult.Rejected("这张图读不到")

            val bitmap = runCatching { loadScaled(parsed) }.getOrNull()
                ?: return@withContext ShelfFileResult.Rejected("这张图不是可识别的图片格式")

            covers.invalidate(bookId)

            val target = File(covers.rootDir(), "$bookId.c${System.currentTimeMillis()}.jpg")
            val tmp = File(target.parentFile, "${target.name}.tmp")
            try {
                target.parentFile?.mkdirs()
                tmp.outputStream().use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                        return@withContext ShelfFileResult.Rejected("这张图存不进去")
                    }
                }
                if (!tmp.renameTo(target)) {

                    target.delete()
                    if (!tmp.renameTo(target)) return@withContext ShelfFileResult.Rejected("这张图存不进去")
                }
                ShelfFileResult.Done(newUri = target.absolutePath)
            } catch (_: IOException) {
                ShelfFileResult.Rejected("没有空间存放这张封面")
            } finally {
                if (tmp.exists()) tmp.delete()
            }
        }

    override suspend fun clearCover(bookId: String): ShelfFileResult = withContext(io) {

        covers.invalidate(bookId)
        ShelfFileResult.Done()
    }

    private fun loadScaled(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_COVER_PX || bounds.outHeight / (sample * 2) >= MAX_COVER_PX) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private companion object {

        const val MAX_COVER_PX = 512

        const val JPEG_QUALITY = 88
    }
}
