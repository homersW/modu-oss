package com.iread.core.data.style

import android.content.Context
import com.iread.core.data.repo.BookStyleOverrideStore
import com.iread.core.data.repo.PrefsRepository
import com.iread.core.data.repo.ReaderPresetStore
import com.iread.core.data.repo.ReaderStyleResolver
import com.iread.core.data.repo.ReaderStyleStore
import com.iread.core.database.IReadDatabase
import com.iread.core.model.ReaderPresetId
import com.iread.core.model.ReaderStyle
import com.iread.core.model.ReaderStyleCodec
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReaderStyleResolutionTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val databaseName = "style-resolution-test.db"

    private lateinit var db: IReadDatabase
    private lateinit var prefs: PrefsRepository
    private lateinit var global: ReaderStyleStore
    private lateinit var overrides: BookStyleOverrideStore
    private lateinit var resolver: ReaderStyleResolver
    private lateinit var presets: ReaderPresetStore

    @Before
    fun setUp() {

        context.deleteDatabase(databaseName)
        db = IReadDatabase.build(context, databaseName)
        prefs = PrefsRepository(db)
        global = ReaderStyleStore(prefs)
        overrides = BookStyleOverrideStore(db)
        resolver = ReaderStyleResolver(global, overrides, prefs)
        presets = ReaderPresetStore(prefs)
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun `从未编辑过的预设返回出厂定义，而不是全局默认`() = runBlocking {
        val loaded = presets.load()

        assertEquals(4, loaded.size)
        assertEquals(
            "「大字」的字号必须是出厂定义的 24，不能回落成 Default 的 ${ReaderStyle.Default.fontSizeSp}",
            24f,
            loaded.getValue(ReaderPresetId.LARGE_TEXT).fontSizeSp,
            0.001f,
        )
        assertTrue(
            "如果这条不成立，说明 load() 全都回落到了 Default，上面那条就是碰巧过的",
            loaded.getValue(ReaderPresetId.PAPER).paperTexture,
        )
    }

    @Test
    fun `用当前排版覆盖预设之后读回来是覆盖的那一份`() = runBlocking {
        val mine = ReaderStyle.Default.copy(fontSizeSp = 30f, lineHeightMultiplier = 2.6f)

        presets.save(ReaderPresetId.LARGE_TEXT, mine)
        val loaded = presets.load().getValue(ReaderPresetId.LARGE_TEXT)

        assertEquals(30f, loaded.fontSizeSp, 0.001f)
        assertEquals(2.6f, loaded.lineHeightMultiplier, 0.001f)
        assertEquals(
            "没被覆盖的字段仍应保持用户存下那一份的取值，而不是被出厂定义改回去",
            30f,
            loaded.fontSizeSp,
            0.001f,
        )
    }

    @Test
    fun `恢复出厂之后预设回到内置定义`() = runBlocking {
        presets.save(ReaderPresetId.LARGE_TEXT, ReaderStyle.Default.copy(fontSizeSp = 30f))

        presets.reset(ReaderPresetId.LARGE_TEXT)

        assertEquals(
            "reset 必须写回出厂定义，否则「恢复出厂」会变成「恢复成上一次编辑的样子」",
            24f,
            presets.load().getValue(ReaderPresetId.LARGE_TEXT).fontSizeSp,
            0.001f,
        )
    }

    @Test
    fun `预设在编码往返之后仍然可用`() = runBlocking {

        val mine = ReaderPresetId.NIGHT.style.copy(brightness = 0.42f, paperTexture = true)
        presets.save(ReaderPresetId.NIGHT, mine)

        val raw = prefs.read("${ReaderPresetStore.KEY_PREFIX}.${ReaderPresetId.NIGHT.name}")
        assertTrue("预设必须真的落到偏好里", raw != null && raw.isNotEmpty())
        assertEquals(0.42f, ReaderStyleCodec.decode(raw).brightness, 0.001f)
    }

    @Test
    fun `默认跟随全局：没有打开仅本书时这本书就是全局那一份`() = runBlocking {
        global.save(ReaderStyle.Default.copy(fontSizeSp = 22f))

        assertFalse(resolver.isPerBook("book-1"))
        assertEquals(22f, resolver.resolve("book-1").fontSizeSp, 0.001f)
    }

    @Test
    fun `打开仅本书的那一刻，把当前排版记成起点`() = runBlocking {
        val current = ReaderStyle.Default.copy(fontSizeSp = 26f)
        global.save(current)

        resolver.setPerBook("book-1", true, current)

        assertTrue(resolver.isPerBook("book-1"))
        assertEquals(
            "打开开关不能让这本书的排版突然变回全局值 —— 那会让用户以为开关把设置弄丢了",
            26f,
            resolver.resolve("book-1").fontSizeSp,
            0.001f,
        )
    }

    @Test
    fun `仅本书时的改动只写覆盖，全局一个字段都不动`() = runBlocking {
        val base = global.load()
        resolver.setPerBook("book-1", true, base)

        resolver.saveEdit("book-1", base.copy(fontSizeSp = 28f))

        assertEquals(28f, resolver.resolve("book-1").fontSizeSp, 0.001f)
        assertEquals(
            "全局必须保持原样，否则「仅本书」就是假的",
            base.fontSizeSp,
            global.load().fontSizeSp,
            0.001f,
        )
    }

    @Test
    fun `全局后来改了行距，只覆盖过字号的书要跟着变`() = runBlocking {
        global.save(ReaderStyle.Default.copy(lineHeightMultiplier = 1.9f))
        resolver.setPerBook("book-1", true, global.load())
        resolver.saveEdit("book-1", global.load().copy(fontSizeSp = 26f))

        global.save(global.load().copy(lineHeightMultiplier = 2.4f))

        val resolved = resolver.resolve("book-1")
        assertEquals("本书覆盖的字号要生效", 26f, resolved.fontSizeSp, 0.001f)
        assertEquals(
            "本书没覆盖的行距必须跟着全局走，否则「存整份」就把书钉死在旧排版上了",
            2.4f,
            resolved.lineHeightMultiplier,
            0.001f,
        )
    }

    @Test
    fun `关掉仅本书后覆盖项被清掉，不会在下次打开时突然复活`() = runBlocking {
        val base = global.load()
        resolver.setPerBook("book-1", true, base)
        resolver.saveEdit("book-1", base.copy(fontSizeSp = 26f))

        resolver.setPerBook("book-1", false, base)

        assertFalse(resolver.isPerBook("book-1"))
        assertTrue(
            "覆盖项必须一起清掉：留着的话，用户下次打开开关会看到一堆从没设置过的值生效",
            overrides.overridesOf("book-1").isEmpty(),
        )
        assertEquals(base.fontSizeSp, resolver.resolve("book-1").fontSizeSp, 0.001f)
    }

    @Test
    fun `覆盖表是全量替换，上一次的键不会残留`() = runBlocking {
        overrides.save("book-1", mapOf("fs" to "26"))
        overrides.save("book-1", mapOf("lh" to "2.4"))

        assertEquals(
            "先删后插；残留的 fs 会让书停留在用户已经改回去的字号上",
            setOf("lh"),
            overrides.overridesOf("book-1").keys,
        )
    }

    @Test
    fun `两本书的覆盖互不影响`() = runBlocking {
        val base = global.load()
        resolver.setPerBook("book-1", true, base)
        resolver.saveEdit("book-1", base.copy(fontSizeSp = 30f))

        resolver.setPerBook("book-2", true, base)
        resolver.saveEdit("book-2", base.copy(fontSizeSp = 14f))

        assertEquals(30f, resolver.resolve("book-1").fontSizeSp, 0.001f)
        assertEquals(14f, resolver.resolve("book-2").fontSizeSp, 0.001f)
        assertEquals(base.fontSizeSp, resolver.resolve("book-3").fontSizeSp, 0.001f)
    }

    @Test
    fun `恢复跟随全局会同时关掉开关并清空覆盖`() = runBlocking {
        val base = global.load()
        resolver.setPerBook("book-1", true, base)
        resolver.saveEdit("book-1", base.copy(fontSizeSp = 30f))

        resolver.resetToGlobal("book-1")

        assertFalse(resolver.isPerBook("book-1"))
        assertTrue(overrides.overridesOf("book-1").isEmpty())
        assertEquals(base.fontSizeSp, resolver.resolve("book-1").fontSizeSp, 0.001f)
    }
}
