package com.iread.app.import

import com.iread.core.data.usecase.BookParsingPort
import com.iread.core.data.usecase.ImportBookUseCase
import com.iread.core.data.usecase.ImportOutcome
import com.iread.core.data.usecase.ImportPreparation
import com.iread.core.data.usecase.ImportProgress
import com.iread.core.data.usecase.ImportSink
import com.iread.core.data.usecase.ParsedBook
import com.iread.core.model.Book
import com.iread.core.model.Chapter
import com.iread.core.model.SourceState
import com.iread.core.storage.LocalFileSourceAccess
import com.iread.core.storage.SourceAccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class BatchImportConcurrencyTest {

    @Test
    fun `同一批里三本内容相同_只落库一本其余判重复`() = runBlocking {
        val dir = workDir("batch-dup").apply { mkdirs() }
        val origin = File(dir, "原件.txt").apply { writeText(BODY, Charsets.UTF_8) }

        val copies = listOf("副本一", "副本二").map { name ->
            File(dir, "$name.txt").apply { writeBytes(origin.readBytes()) }
        }
        val files = (listOf(origin) + copies).map { it.toURI().toString() }
        val sink = RecordingSink()

        val parsing = BarrierParsing(TxtBookParsingAdapter(), parties = files.size)

        val summary = runBatch(files, sink, parsing, workers = 3)

        assertEquals(1, summary.imported)
        assertEquals(files.size - 1, summary.duplicates)
        assertEquals(0, summary.failed)

        assertEquals(1, sink.bookCount)
        assertEquals(1, sink.insertCalls.get())

        assertEquals(files.size, parsing.entered.get())
    }

    @Test
    fun `内容各不相同_每本都落库且条数对得上`() = runBlocking {
        val dir = workDir("batch-distinct").apply { mkdirs() }
        val files = (1..6).map { i ->
            File(dir, "第${i}本.txt").apply { writeText("第1章 起\n这是第 $i 本，正文各不相同。\n", Charsets.UTF_8) }
        }.map { it.toURI().toString() }
        val sink = RecordingSink()

        val summary = runBatch(files, sink, TxtBookParsingAdapter(), workers = 3)

        assertEquals(files.size, summary.imported)
        assertEquals(files.size, sink.bookCount)
        assertTrue(summary.remaining.isEmpty())
    }

    @Test
    fun `落库顺序与用户看到的顺序一致`() = runBlocking {

        val dir = workDir("batch-order").apply { mkdirs() }
        val names = (1..6).map { "书$it" }
        val files = names.map { name ->
            File(dir, "$name.txt").apply { writeText("第1章 起\n$name 的正文\n", Charsets.UTF_8) }
        }.map { it.toURI().toString() }
        val sink = RecordingSink()

        runBatch(files, sink, TxtBookParsingAdapter(), workers = 3)

        val inserted = sink.insertedNames.toList()
        assertEquals(names.map { "$it.txt" }, inserted)
    }

    @Test
    fun `大文件独占一块_小文件按并发度攒块`() {
        val small = { name: String -> ImportCandidate("uri:$name", name, sizeBytes = 1L * 1024 * 1024) }
        val heavy = ImportCandidate("uri:heavy", "大书.epub", sizeBytes = 40L * 1024 * 1024)

        val smalls = listOf(small("a"), small("b"), small("c"), small("d"))
        assertEquals(3, chunkEndOf(smalls, 0, workers = 3))
        assertEquals(4, chunkEndOf(smalls, 3, workers = 3))

        val mixed = listOf(small("a"), heavy, small("b"))
        assertEquals(1, chunkEndOf(mixed, 0, workers = 4))
        assertEquals(2, chunkEndOf(mixed, 1, workers = 4))
        assertEquals(3, chunkEndOf(mixed, 2, workers = 4))
    }

    @Test
    fun `体积未知的候选按小文件处理`() {

        val unknown = (1..3).map { ImportCandidate("uri:$it", "书$it") }
        assertEquals(3, chunkEndOf(unknown, 0, workers = 3))
    }

    private suspend fun CoroutineScope.runBatch(
        uris: List<String>,
        sink: RecordingSink,
        parsing: BookParsingPort,
        workers: Int,
    ): BatchImportSummary {
        val useCase = ImportBookUseCase(
            sink = sink,
            parsing = parsing,
            access = LocalFileSourceAccess(),
            idFactory = { "book-${sink.nextId.incrementAndGet()}" },
        )
        val port = object : ImportPort {
            override suspend fun prepareBook(
                uri: String,
                force: Boolean,
                onProgress: (ImportProgress) -> Unit,
            ): ImportPreparation = useCase.prepare(uri, force = force, onProgress = onProgress)

            override suspend fun settleBook(
                preparation: ImportPreparation,
                onProgress: (ImportProgress) -> Unit,
            ): ImportOutcome = useCase.settle(preparation, onProgress)
        }
        val task = ImportTask(this, port, workers = workers)
        task.startBatch(uris.map { ImportCandidate(it, File(java.net.URI(it)).name) })
        task.job?.join()
        return requireNotNull(task.result) { "批量导入没有给出结果" }
    }

    private class RecordingSink : ImportSink {
        val books = mutableListOf<Book>()
        val insertedNames = mutableListOf<String>()
        val insertCalls = AtomicInteger(0)
        val nextId = AtomicInteger(0)

        val bookCount: Int get() = books.size

        override suspend fun findByUri(uri: String): Book? = books.firstOrNull { it.sourceUri == uri }

        override suspend fun findByHash(hash: String): Book? = books.firstOrNull { it.contentHash == hash }

        override suspend fun insert(book: Book, chapters: List<Chapter>) {
            insertCalls.incrementAndGet()
            books += book
            insertedNames += book.sourceUri.substringAfterLast('/')
        }

        override suspend fun updateSourceState(bookId: String, state: SourceState) = Unit
    }

    private class BarrierParsing(
        private val delegate: BookParsingPort,
        parties: Int,
    ) : BookParsingPort {
        private val latch = CountDownLatch(parties)
        val entered = AtomicInteger(0)

        override suspend fun parse(
            uri: String,
            displayName: String,
            access: SourceAccess,
            encodingOverride: String?,
            onProgress: (Float) -> Unit,
        ): ParsedBook {
            entered.incrementAndGet()
            latch.countDown()
            latch.await(3, TimeUnit.SECONDS)
            return delegate.parse(uri, displayName, access, encodingOverride, onProgress)
        }
    }

    private fun workDir(name: String): File = File(userDir(), "build/tmp-test/$name")

    private fun userDir(): File = File(System.getProperty("user.dir") ?: ".").absoluteFile

    private companion object {

        const val BODY = "第一章 起\n正文内容一样\n第二章 承\n还是正文\n"
    }
}
