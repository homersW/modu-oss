package com.iread.parser.epub

import org.junit.Assert.assertEquals
import org.junit.Test

class XhtmlTextTest {

    @Test
    fun `p 标签之间产生空行`() {
        val html = "<body><p>第一段</p><p>第二段</p></body>"
        assertEquals("第一段\n\n第二段", XhtmlText.toText(html))
    }

    @Test
    fun `br 只换行不分段`() {
        val html = "<p>上句<br/>下句</p>"
        assertEquals("上句\n下句", XhtmlText.toText(html))
    }

    @Test
    fun `div 与标题都算块级`() {
        val html = "<div>甲</div><div>乙</div><h1>丙</h1>"
        assertEquals("甲\n\n乙\n\n丙", XhtmlText.toText(html))
    }

    @Test
    fun `行内标签不断行`() {
        val html = "<p>这<span>是</span>一句<em>话</em></p>"
        assertEquals("这是一句话", XhtmlText.toText(html))
    }

    @Test
    fun `列表项各自成段`() {
        val html = "<ul><li>一</li><li>二</li></ul>"
        assertEquals("一\n\n二", XhtmlText.toText(html))
    }

    @Test
    fun `style 与 script 整段丢弃`() {
        val html = """
            <html><head><title>不该出现</title></head>
            <body><style>p { margin: 0 }</style>
            <script>alert('x')</script>
            <p>正文</p></body></html>
        """.trimIndent()
        assertEquals("正文", XhtmlText.toText(html))
    }

    @Test
    fun `ruby 的注音被丢弃`() {
        val html = "<p><ruby>漢<rp>(</rp><rt>kan</rt><rp>)</rp></ruby>字</p>"
        assertEquals("漢字", XhtmlText.toText(html))
    }

    @Test
    fun `注释与 svg 丢弃`() {
        val html = "<p>前<!-- 编辑批注 -->后<svg><path d=\"M0 0\"/></svg></p>"
        assertEquals("前后", XhtmlText.toText(html))
    }

    @Test
    fun `xml 声明与 DOCTYPE 不算正文`() {
        val html = "<?xml version=\"1.0\" encoding=\"utf-8\"?><!DOCTYPE html><p>正文</p>"
        assertEquals("正文", XhtmlText.toText(html))
    }

    @Test
    fun `命名实体被解码`() {
        val html = "<p>A &amp; B &lt; C &gt; D &quot;E&quot; &hellip; &mdash;</p>"
        assertEquals("A & B < C > D \"E\" … —", XhtmlText.toText(html))
    }

    @Test
    fun `数字实体被解码，含十六进制与代理对之外的码位`() {
        assertEquals("中", XhtmlText.toText("<p>&#20013;</p>"))
        assertEquals("中", XhtmlText.toText("<p>&#x4E2D;</p>"))
        assertEquals("\uD83D\uDCD6", XhtmlText.toText("<p>&#x1F4D6;</p>"))
    }

    @Test
    fun `不认识的实体原样保留`() {
        assertEquals("&weird;", XhtmlText.toText("<p>&weird;</p>"))
    }

    @Test
    fun `转义的尖括号不会被当成标签`() {
        val html = "<p>请写 &lt;script&gt; 标签</p>"
        assertEquals("请写 <script> 标签", XhtmlText.toText(html))
    }

    @Test
    fun `nbsp 变成普通空格`() {
        assertEquals("甲 乙", XhtmlText.toText("<p>甲&nbsp;乙</p>"))
    }

    @Test
    fun `连续空行压成一个空行`() {
        val html = "<p>甲</p><div><br/><br/><br/></div><p>乙</p>"
        assertEquals("甲\n\n乙", XhtmlText.toText(html))
    }

    @Test
    fun `行首尾空白被去掉`() {
        val html = "<p>  甲  </p>\n\n   <p> 乙 </p>"
        assertEquals("甲\n\n乙", XhtmlText.toText(html))
    }

    @Test
    fun `空文档得到空串`() {
        assertEquals("", XhtmlText.toText("").trim())
        assertEquals("", XhtmlText.toText("<html><head></head><body></body></html>").trim())
    }

    @Test
    fun `没有标题时整篇是一段`() {
        val segments = XhtmlText.splitByHeadings("<body><p>一整篇</p></body>")
        assertEquals(1, segments.size)
        assertEquals(null, segments[0].heading)
    }

    @Test
    fun `每个 h1 切成一段并带标题`() {
        val html = "<body><h1>第一章</h1><p>甲</p><h1>第二章</h1><p>乙</p></body>"
        val segments = XhtmlText.splitByHeadings(html)
        assertEquals(2, segments.size)
        assertEquals(listOf("第一章", "第二章"), segments.map { it.heading })
        assertEquals("第一章\n\n甲", XhtmlText.toText(segments[0].xhtml))
    }

    @Test
    fun `h3 不参与切分`() {
        val html = "<body><h1>第一章</h1><h3>小标题</h3><p>甲</p></body>"
        assertEquals(1, XhtmlText.splitByHeadings(html).size)
    }

    @Test
    fun `第一个标题之前的内容单独成段`() {
        val html = "<body><p>版权页</p><h1>第一章</h1><p>甲</p></body>"
        val segments = XhtmlText.splitByHeadings(html)
        assertEquals(2, segments.size)
        assertEquals(null, segments[0].heading)
        assertEquals("第一章", segments[1].heading)
    }

    @Test
    fun `标题前只有空白时不产生空段`() {
        val html = "<body>   \n  <h1>第一章</h1><p>甲</p></body>"
        assertEquals(1, XhtmlText.splitByHeadings(html).size)
    }

    @Test
    fun `标题里的行内标签被剥掉`() {
        val html = "<body><h1>第<span>一</span>章</h1><p>甲</p></body>"
        assertEquals("第一章", XhtmlText.splitByHeadings(html).single().heading)
    }
}
