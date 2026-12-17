package com.iread.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.lang.reflect.Proxy

internal data class SchemaSnapshot(
    val version: Int,
    val identityHash: String,
    val tables: Map<String, SchemaTable>,
    val setupQueries: List<String>,
) {

    fun createStatements(): List<String> =
        tables.values.flatMap { it.createStatements() } + setupQueries
}

internal data class SchemaTable(
    val tableName: String,
    val createSql: String,
    val columns: Map<String, SchemaColumn>,
    val indexSql: List<String>,
) {
    fun createStatements(): List<String> =
        listOf(createSql.substituteTableName()) + indexSql.map { it.substituteTableName() }

    private fun String.substituteTableName(): String = replace("${'$'}{TABLE_NAME}", tableName)
}

internal data class SchemaColumn(
    val name: String,
    val affinity: String,
    val notNull: Boolean,
    val defaultValue: String?,
)

internal data class AddColumnStatement(
    val table: String,
    val column: String,
    val affinity: String,
    val notNull: Boolean,
    val hasDefault: Boolean,
)

internal const val SCHEMA_RESOURCE_DIR = "com.iread.core.database.IReadDatabase"

internal fun currentSchemaVersion(): Int {
    val versions = availableSchemaVersions()
    check(versions.isNotEmpty()) {
        "在 classpath 上找不到任何 schema json（`$SCHEMA_RESOURCE_DIR/*.json`）。" +
            "检查 core/database/build.gradle.kts 里的 test resources 配置。"
    }
    return versions.max()
}

internal fun availableSchemaVersions(probeLimit: Int = 200): List<Int> =
    (1..probeLimit).filter { version ->
        SchemaSnapshot::class.java.classLoader?.getResource("$SCHEMA_RESOURCE_DIR/$version.json") != null
    }

internal fun readSchema(version: Int): SchemaSnapshot {
    val path = "$SCHEMA_RESOURCE_DIR/$version.json"
    val text = SchemaSnapshot::class.java.classLoader
        ?.getResourceAsStream(path)
        ?.bufferedReader()
        ?.use { it.readText() }
        ?: error(
            "找不到 schema 资源 `$path`。三种可能：\n" +
                "1) `core/database/build.gradle.kts` 里的 " +
                "`sourceSets[\"test\"].resources.srcDir(\"schemas\")` 被删了；\n" +
                "2) `core/database/schemas/$SCHEMA_RESOURCE_DIR/` 里的历史 json 被删了" +
                "（它们是迁移测试的起点，**不能删**）；\n" +
                "3) KSP 的 `room.schemaLocation` 改到了别处。",
        )

    val database = Json.parseToJsonElement(text).jsonObject["database"]!!.jsonObject
    val tables = database["entities"]!!.jsonArray.associate { element ->
        val entity = element.jsonObject
        val tableName = entity["tableName"]!!.jsonPrimitive.content
        tableName to SchemaTable(
            tableName = tableName,
            createSql = entity["createSql"]!!.jsonPrimitive.content,
            columns = entity["fields"]!!.jsonArray.associate { fieldElement ->
                val field = fieldElement.jsonObject
                val columnName = field["columnName"]!!.jsonPrimitive.content
                columnName to SchemaColumn(
                    name = columnName,
                    affinity = field["affinity"]!!.jsonPrimitive.content,
                    notNull = field["notNull"]!!.jsonPrimitive.boolean,
                    defaultValue = field["defaultValue"]?.jsonPrimitive?.content,
                )
            },
            indexSql = entity["indices"]!!.jsonArray.map { it.jsonObject["createSql"]!!.jsonPrimitive.content },
        )
    }

    return SchemaSnapshot(
        version = database["version"]!!.jsonPrimitive.int,
        identityHash = database["identityHash"]!!.jsonPrimitive.content,
        tables = tables,
        setupQueries = database["setupQueries"]!!.jsonArray.map { it.jsonPrimitive.content },
    )
}

internal fun sqlOf(migration: Migration): List<String> {
    val recorded = mutableListOf<String>()
    val recorder = Proxy.newProxyInstance(
        SupportSQLiteDatabase::class.java.classLoader,
        arrayOf(SupportSQLiteDatabase::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "execSQL" -> {
                val sql = args?.firstOrNull() as? String
                if (sql != null) recorded += sql
                null
            }
            "equals" -> proxy === args?.firstOrNull()
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "RecordingSupportSQLiteDatabase(已记 ${recorded.size} 条)"
            else -> zeroOf(method.returnType)
        }
    } as SupportSQLiteDatabase

    migration.migrate(recorder)
    return recorded
}

private fun zeroOf(type: Class<*>): Any? = when (type) {
    java.lang.Boolean.TYPE -> false
    java.lang.Integer.TYPE -> 0
    java.lang.Long.TYPE -> 0L
    java.lang.Short.TYPE -> 0.toShort()
    java.lang.Byte.TYPE -> 0.toByte()
    java.lang.Double.TYPE -> 0.0
    java.lang.Float.TYPE -> 0f
    java.lang.Character.TYPE -> '\u0000'
    else -> null
}

private val ADD_COLUMN = Regex(
    """ALTER\s+TABLE\s+(\S+)\s+ADD\s+COLUMN\s+(\S+)\s+(\w+)(.*)""",
    RegexOption.IGNORE_CASE,
)

internal fun addColumnStatements(sql: List<String>): List<AddColumnStatement> =
    sql.mapNotNull { statement ->
        val match = ADD_COLUMN.find(statement) ?: return@mapNotNull null
        val rest = match.groupValues[4].uppercase()
        AddColumnStatement(
            table = match.groupValues[1].trim('`', '"', '[', ']'),
            column = match.groupValues[2].trim('`', '"', '[', ']'),
            affinity = match.groupValues[3].trim('`', '"', '[', ']').uppercase(),
            notNull = rest.contains("NOT NULL"),
            hasDefault = rest.contains("DEFAULT"),
        )
    }

internal fun addedColumns(from: SchemaSnapshot, to: SchemaSnapshot): Map<String, SchemaColumn> =
    buildMap {
        to.tables.forEach { (tableName, table) ->
            val before = from.tables[tableName]?.columns.orEmpty()
            table.columns.forEach { (columnName, column) ->
                if (columnName !in before) put("$tableName.$columnName", column)
            }
        }
    }
