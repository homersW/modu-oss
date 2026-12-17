package com.iread.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchemaHistoryTest {

    @Test
    fun `schema 历史是连续的，最后一版就是 @Database 的版本`() {
        val current = currentSchemaVersion()
        assertEquals(
            "历史 schema 必须从 1 连续排到 $current，中间断号就意味着有一段升级路径没法测",
            (1..current).toList(),
            availableSchemaVersions(),
        )
        for (version in 1..current) {
            assertEquals(
                "schemas/$SCHEMA_RESOURCE_DIR/$version.json 里的 database.version 与文件名不一致",
                version,
                readSchema(version).version,
            )
        }
    }

    @Test
    fun `相邻两版之间只允许新增列，不允许悄悄改掉旧列`() {
        val current = currentSchemaVersion()
        for (version in 1 until current) {
            val from = readSchema(version)
            val to = readSchema(version + 1)

            assertEquals(
                "v$version → v${version + 1}：表集合变了。删表/加表都要在 MigrationTest 里单独验证数据不丢",
                from.tables.keys,
                to.tables.keys,
            )

            from.tables.forEach { (tableName, before) ->
                val after = to.tables.getValue(tableName)
                before.columns.forEach { (columnName, oldColumn) ->
                    val newColumn = after.columns[columnName]
                    assertTrue(
                        "v$version → v${version + 1}：$tableName.$columnName 被删了。" +
                            "删列只能靠重建表，必须补一条数据保留验证",
                        newColumn != null,
                    )
                    assertEquals(
                        "v$version → v${version + 1}：$tableName.$columnName 的类型被改了。" +
                            "改类型等于重建表，必须补一条数据保留验证",
                        oldColumn.affinity,
                        newColumn!!.affinity,
                    )
                    assertEquals(
                        "v$version → v${version + 1}：$tableName.$columnName 的可空性被改了",
                        oldColumn.notNull,
                        newColumn.notNull,
                    )
                }
            }
        }
    }

    @Test
    fun `迁移清单与版本链一一对齐，没有漏跳也没有多出来的`() {
        val current = currentSchemaVersion()
        val hops = IReadDatabase.ALL_MIGRATIONS.map { it.startVersion to it.endVersion }
        assertEquals(
            "`ALL_MIGRATIONS` 与 1..$current 的版本链不一致：" +
                "每一跳都必须有迁移，否则老用户升级时 Room 会直接抛异常",
            (1 until current).map { it to it + 1 },
            hops,
        )
    }

    @Test
    fun `每一跳的迁移语句恰好覆盖 schema 差值的每一列`() {
        val current = currentSchemaVersion()
        for (version in 1 until current) {
            val from = readSchema(version)
            val to = readSchema(version + 1)
            val migration = IReadDatabase.ALL_MIGRATIONS.single { it.startVersion == version }
            val statements = addColumnStatements(sqlOf(migration))

            val expected = addedColumns(from, to)
            val actual = statements.associateBy { "${it.table}.${it.column}" }

            assertEquals(
                "v$version → v${version + 1}：迁移漏了这些列（升级后 Room 校验会崩）",
                expected.keys.sorted(),
                actual.keys.sorted(),
            )

            expected.forEach { (key, column) ->
                val statement = actual.getValue(key)
                assertEquals(
                    "v$version → v${version + 1}：$key 在 @Entity 里是 ${column.affinity}，" +
                        "迁移语句里写的是 ${statement.affinity}",
                    column.affinity,
                    statement.affinity,
                )
                assertEquals(
                    "v$version → v${version + 1}：$key 的可空性与 @Entity 不一致",
                    column.notNull,
                    statement.notNull,
                )
                if (statement.notNull) {
                    assertTrue(
                        "v$version → v${version + 1}：$key 是 NOT NULL 却没写 DEFAULT。" +
                            "SQLite 的 ALTER TABLE ADD COLUMN 在有旧行时必须有默认值，否则升级当场失败",
                        statement.hasDefault,
                    )
                }
            }
        }
    }

    @Test
    fun `新增的索引必须由迁移自己建出来`() {
        val current = currentSchemaVersion()
        for (version in 1 until current) {
            val from = readSchema(version)
            val to = readSchema(version + 1)
            val migration = IReadDatabase.ALL_MIGRATIONS.single { it.startVersion == version }
            val sql = sqlOf(migration).joinToString("\n")

            to.tables.forEach { (tableName, table) ->
                val before = from.tables[tableName]?.indexSql.orEmpty()
                (table.indexSql - before.toSet()).forEach { newIndex ->
                    val indexName = INDEX_NAME.find(newIndex)?.groupValues?.get(1)
                    assertTrue(
                        "v$version → v${version + 1}：$tableName 上新增了索引 $indexName，" +
                            "但迁移里没建它 —— ADD COLUMN 不会自动带出索引，升级后 Room 校验会报缺索引",
                        indexName != null && sql.contains(indexName),
                    )
                }
            }
        }
    }

    @Test
    fun `迁移不许静默丢掉整张表`() {
        val current = currentSchemaVersion()
        IReadDatabase.ALL_MIGRATIONS.forEach { migration ->
            sqlOf(migration).forEach { statement ->
                assertFalse(
                    "v${migration.startVersion} → v${migration.endVersion} 里出现了「$statement」。" +
                        "丢表是不可逆的数据损失；确有重建表的需要时，请先把这条断言连同一条" +
                        "「重建前后行数一致」的验证一起改掉，而不是删掉这条测试",
                    statement.contains("DROP TABLE", ignoreCase = true) &&
                        !statement.contains("IF EXISTS", ignoreCase = true),
                )
            }
        }
    }
}

private val INDEX_NAME = Regex("""INDEX\s+(?:IF\s+NOT\s+EXISTS\s+)?[`"]?(\w+)[`"]?""", RegexOption.IGNORE_CASE)
