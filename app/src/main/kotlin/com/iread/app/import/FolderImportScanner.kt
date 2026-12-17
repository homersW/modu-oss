package com.iread.app.import

import com.iread.core.storage.DirEntry
import com.iread.core.storage.DirectoryAccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

class FolderImportScanner(
    private val directory: DirectoryAccess,
    private val maxDepth: Int = MAX_DEPTH,
    private val maxFiles: Int = MAX_FILES,

    private val maxEntriesPerDir: Int = MAX_ENTRIES_PER_DIR,
) {

    data class Result(
        val files: List<DirEntry>,
        val truncated: Boolean = false,
        val unreadableDirs: Int = 0,
        val oversizedDirs: Int = 0,
    ) {
        val isEmpty: Boolean get() = files.isEmpty()
    }

    suspend fun scan(rootUri: String): Result {
        val files = ArrayList<DirEntry>()

        val queue = ArrayDeque<Pair<String, Int>>()
        queue += rootUri to 0
        var unreadable = 0
        var oversized = 0

        while (queue.isNotEmpty()) {

            coroutineContext.ensureActive()
            val (uri, depth) = queue.removeFirst()

            val children = try {
                directory.list(uri, limit = maxEntriesPerDir)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                unreadable++
                continue
            }

            if (children.size >= maxEntriesPerDir && hasEntriesBeyond(uri)) oversized++

            for (child in children) {
                if (child.isDirectory) {

                    if (depth + 1 < maxDepth) queue += child.uri to (depth + 1)
                    continue
                }
                if (!isBookFile(child.name)) continue
                if (files.size >= maxFiles) {
                    return Result(
                        files = files,
                        truncated = true,
                        unreadableDirs = unreadable,
                        oversizedDirs = oversized,
                    )
                }
                files += child
            }
        }
        return Result(
            files = files,
            truncated = false,
            unreadableDirs = unreadable,
            oversizedDirs = oversized,
        )
    }

    private suspend fun hasEntriesBeyond(uri: String): Boolean = try {
        directory.list(uri, limit = 1, offset = maxEntriesPerDir).isNotEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {

        false
    }

    companion object {

        const val MAX_DEPTH = 8

        const val MAX_FILES = 20_000

        const val MAX_ENTRIES_PER_DIR = 2000

        fun isBookFile(name: String): Boolean {
            val extension = name.substringAfterLast('.', "").lowercase()
            return extension == "txt" || extension == "epub"
        }
    }
}
