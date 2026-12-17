package com.iread.core.data.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.security.MessageDigest

object BackupCodec {

    private val json = Json {

        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun encode(snapshot: BackupSnapshot): String {
        val payload = encodePayload(snapshot)
        val root = buildJsonObject {
            put("format", BackupFormat.MAGIC)
            put("version", BackupFormat.VERSION)
            put("createdAt", snapshot.createdAt)
            put("appVersion", snapshot.appVersion)
            put("checksum", sha256(payload))
            put("payload", parseObject(payload))
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    fun decode(text: String): BackupReadResult {
        val root = try {
            json.parseToJsonElement(text).jsonObject
        } catch (_: Exception) {
            return BackupReadResult.Failed(BackupReadResult.Reason.NOT_JSON)
        }

        val magic = root.stringOrNull("format")
        if (magic != BackupFormat.MAGIC) {
            return BackupReadResult.Failed(BackupReadResult.Reason.NOT_BACKUP)
        }

        val version = root.intOrNull("version") ?: 0
        if (version > BackupFormat.VERSION) {

            return BackupReadResult.Failed(BackupReadResult.Reason.VERSION_TOO_NEW, "version=$version")
        }

        val payloadElement = root["payload"]
            ?: return BackupReadResult.Failed(BackupReadResult.Reason.NOT_BACKUP, "缺少 payload")

        val snapshot = try {
            decodePayload(
                payload = payloadElement,
                createdAt = root.longOrNull("createdAt") ?: 0L,
                appVersion = root.stringOrNull("appVersion").orEmpty(),
            )
        } catch (e: Exception) {
            return BackupReadResult.Failed(BackupReadResult.Reason.NOT_BACKUP, e.message.orEmpty())
        }

        val expected = root.stringOrNull("checksum")
        if (expected != null && expected != sha256(encodePayload(snapshot))) {
            return BackupReadResult.Failed(BackupReadResult.Reason.CHECKSUM_MISMATCH)
        }

        if (snapshot.isEmpty) {
            return BackupReadResult.Failed(BackupReadResult.Reason.EMPTY)
        }
        return BackupReadResult.Ok(snapshot)
    }

    private fun encodePayload(snapshot: BackupSnapshot): String {
        val payload = buildJsonObject {
            put("categories", buildJsonArray {
                snapshot.categories.forEach { c ->
                    add(buildJsonObject {
                        put("name", c.name)
                        put("sortOrder", c.sortOrder)
                        put("isDefault", c.isDefault)
                    })
                }
            })
            put("groups", buildJsonArray {
                snapshot.groups.forEach { g ->
                    add(buildJsonObject {
                        put("categoryName", g.categoryName)
                        put("name", g.name)
                        put("sortOrder", g.sortOrder)
                    })
                }
            })
            put("books", buildJsonArray {
                snapshot.books.forEach { b ->
                    add(buildJsonObject {
                        put("id", b.id)
                        put("title", b.title)
                        put("author", b.author)
                        put("format", b.format)
                        put("categoryName", b.categoryName)
                        put("groupName", b.groupName)
                        put("sourceUri", b.sourceUri)
                        put("sourceState", b.sourceState)
                        put("coverPath", b.coverPath)
                        put("fileSize", b.fileSize)
                        put("contentHash", b.contentHash)
                        put("encoding", b.encoding)
                        put("pinned", b.pinned)
                        put("readState", b.readState)
                        put("progressPercent", b.progressPercent)
                        put("createdAt", b.createdAt)
                        put("updatedAt", b.updatedAt)
                    })
                }
            })
            put("progress", buildJsonArray {
                snapshot.progress.forEach { p ->
                    add(buildJsonObject {
                        put("bookId", p.bookId)
                        put("chapterIndex", p.chapterIndex)
                        put("charOffset", p.charOffset)
                        put("virtualPage", p.virtualPage)
                        put("progressPercent", p.progressPercent)
                        put("updatedAt", p.updatedAt)
                    })
                }
            })
            put("bookmarks", buildJsonArray {
                snapshot.bookmarks.forEach { m ->
                    add(buildJsonObject {
                        put("id", m.id)
                        put("bookId", m.bookId)
                        put("chapterIndex", m.chapterIndex)
                        put("charOffset", m.charOffset)
                        put("chapterTitle", m.chapterTitle)
                        put("createdAt", m.createdAt)

                        put("quote", m.quote)
                        put("contextBefore", m.contextBefore)
                        put("contextAfter", m.contextAfter)
                        put("locateState", m.locateState)
                    })
                }
            })
            put("notes", buildJsonArray {
                snapshot.notes.forEach { n ->
                    add(buildJsonObject {
                        put("id", n.id)
                        put("bookId", n.bookId)
                        put("chapterIndex", n.chapterIndex)
                        put("charOffset", n.charOffset)
                        put("quote", n.quote)
                        put("contextBefore", n.contextBefore)
                        put("contextAfter", n.contextAfter)
                        put("content", n.content)
                        put("locateState", n.locateState)
                        put("createdAt", n.createdAt)
                    })
                }
            })
        }
        return json.encodeToString(JsonObject.serializer(), payload)
    }

    private fun decodePayload(payload: JsonElement, createdAt: Long, appVersion: String): BackupSnapshot {
        val obj = payload.jsonObject
        return BackupSnapshot(

            createdAt = createdAt,
            appVersion = appVersion,
            categories = obj.array("categories").map { it.jsonObject.toCategory() },
            groups = obj.array("groups").map { it.jsonObject.toGroup() },
            books = obj.array("books").map { it.jsonObject.toBook() },
            progress = obj.array("progress").map { it.jsonObject.toProgress() },
            bookmarks = obj.array("bookmarks").map { it.jsonObject.toBookmark() },
            notes = obj.array("notes").map { it.jsonObject.toNote() },
        )
    }

    private fun JsonObject.toCategory() = BackupCategory(
        name = stringOrNull("name").orEmpty(),
        sortOrder = intOrNull("sortOrder") ?: 0,
        isDefault = booleanOrNull("isDefault") ?: false,
    )

    private fun JsonObject.toGroup() = BackupGroup(
        categoryName = stringOrNull("categoryName").orEmpty(),
        name = stringOrNull("name").orEmpty(),
        sortOrder = intOrNull("sortOrder") ?: 0,
    )

    private fun JsonObject.toBook() = BackupBook(
        id = stringOrNull("id").orEmpty(),
        title = stringOrNull("title").orEmpty(),
        author = stringOrNull("author").orEmpty(),
        format = stringOrNull("format") ?: "TXT",
        categoryName = stringOrNull("categoryName").orEmpty(),
        groupName = stringOrNull("groupName")?.takeIf { it.isNotBlank() },
        sourceUri = stringOrNull("sourceUri").orEmpty(),
        sourceState = stringOrNull("sourceState") ?: "UNVERIFIED",
        coverPath = stringOrNull("coverPath"),
        fileSize = longOrNull("fileSize") ?: 0L,
        contentHash = stringOrNull("contentHash"),
        encoding = stringOrNull("encoding"),
        pinned = booleanOrNull("pinned") ?: false,
        readState = stringOrNull("readState") ?: "UNREAD",
        progressPercent = intOrNull("progressPercent") ?: 0,
        createdAt = longOrNull("createdAt") ?: 0L,
        updatedAt = longOrNull("updatedAt") ?: 0L,
    )

    private fun JsonObject.toProgress() = BackupProgress(
        bookId = stringOrNull("bookId").orEmpty(),
        chapterIndex = intOrNull("chapterIndex") ?: 0,
        charOffset = intOrNull("charOffset") ?: 0,
        virtualPage = intOrNull("virtualPage") ?: 0,
        progressPercent = intOrNull("progressPercent") ?: 0,
        updatedAt = longOrNull("updatedAt") ?: 0L,
    )

    private fun JsonObject.toBookmark() = BackupBookmark(
        id = stringOrNull("id").orEmpty(),
        bookId = stringOrNull("bookId").orEmpty(),
        chapterIndex = intOrNull("chapterIndex") ?: 0,
        charOffset = intOrNull("charOffset") ?: 0,
        chapterTitle = stringOrNull("chapterTitle").orEmpty(),
        createdAt = longOrNull("createdAt") ?: 0L,

        quote = stringOrNull("quote").orEmpty(),
        contextBefore = stringOrNull("contextBefore").orEmpty(),
        contextAfter = stringOrNull("contextAfter").orEmpty(),
        locateState = stringOrNull("locateState") ?: "RESOLVED",
    )

    private fun JsonObject.toNote() = BackupNote(
        id = stringOrNull("id").orEmpty(),
        bookId = stringOrNull("bookId").orEmpty(),
        chapterIndex = intOrNull("chapterIndex") ?: 0,
        charOffset = intOrNull("charOffset") ?: 0,
        quote = stringOrNull("quote").orEmpty(),
        contextBefore = stringOrNull("contextBefore").orEmpty(),
        contextAfter = stringOrNull("contextAfter").orEmpty(),
        content = stringOrNull("content").orEmpty(),
        locateState = stringOrNull("locateState") ?: "RESOLVED",
        createdAt = longOrNull("createdAt") ?: 0L,
    )

    private fun JsonObject.jsonArrayOrNull(key: String): JsonArray? = this[key] as? JsonArray

    private fun JsonObject.array(key: String): List<JsonElement> {
        val array = jsonArrayOrNull(key) ?: return emptyList()
        if (array.size > BackupFormat.MAX_ITEMS_PER_KIND) {
            throw IllegalArgumentException("$key 超过 ${BackupFormat.MAX_ITEMS_PER_KIND} 条，疑似文件异常")
        }
        return array
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.intOrNull(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.longOrNull(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.booleanOrNull(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun parseObject(text: String): JsonObject =
        json.parseToJsonElement(text).jsonObject

    fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        digest.forEach { byte ->
            val value = byte.toInt() and 0xFF
            if (value < 0x10) hex.append('0')
            hex.append(value.toString(16))
        }
        return "sha256:$hex"
    }
}
