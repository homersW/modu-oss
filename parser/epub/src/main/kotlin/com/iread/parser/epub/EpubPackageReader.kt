package com.iread.parser.epub

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.StringReader
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory

internal object EpubPackageReader {

    private const val NS_DC = "http://purl.org/dc/elements/1.1/"

    private const val NS_OPS = "http://www.idpf.org/2007/ops"

    const val CONTAINER_PATH = "META-INF/container.xml"
    const val ENCRYPTION_PATH = "META-INF/encryption.xml"

    fun readRootfile(containerXml: ByteArray): String? {
        val doc = parse(containerXml) ?: return null
        val rootfile = doc.elements("rootfile").firstOrNull() ?: return null
        return rootfile.getAttribute("full-path").trim().ifBlank { null }
    }

    data class OpfPackage(
        val title: String?,
        val author: String?,
        val epubVersion: Int,

        val spineHrefs: List<String>,

        val navPath: String?,

        val ncxPath: String?,

        val coverPath: String? = null,
    )

    fun readOpf(opfBytes: ByteArray, opfPath: String): OpfPackage {
        val doc = parse(opfBytes)
            ?: throw EpubNotValidException("包文件 $opfPath 不是合法 XML")
        val opfDir = EpubArchive.dirOf(opfPath)

        val title = textOfFirst(doc, NS_DC, "title")
        val author = textOfFirst(doc, NS_DC, "creator")
        val version = doc.documentElement?.getAttribute("version")?.trim()
        val epubVersion = version?.substringBefore('.')?.toIntOrNull() ?: 2

        val manifest = HashMap<String, Item>()
        for (element in doc.elements("item")) {
            val id = element.getAttribute("id").trim()
            val href = element.getAttribute("href").trim()
            if (id.isEmpty() || href.isEmpty()) continue
            manifest[id] = Item(
                path = EpubArchive.resolve(opfDir, href),
                mediaType = element.getAttribute("media-type").trim().lowercase(),
                properties = element.getAttribute("properties").trim().lowercase(),
            )
        }

        val spineElement = doc.elements("spine").firstOrNull()
        val spineHrefs = spineElement?.children("itemref")
            ?.mapNotNull { it.getAttribute("idref").trim().ifBlank { null } }
            ?.mapNotNull { manifest[it]?.path }

            ?.fold(ArrayList<String>()) { acc, path ->
                if (acc.lastOrNull() != path) acc += path
                acc
            }
            ?: emptyList()

        val navPath = manifest.values.firstOrNull { "nav" in it.properties.split(' ') }?.path

        val ncxByToc = spineElement?.getAttribute("toc")?.trim()?.ifBlank { null }
            ?.let { manifest[it]?.path }
        val ncxPath = ncxByToc
            ?: manifest.values.firstOrNull { it.mediaType == "application/x-dtbncx+xml" }?.path

        return OpfPackage(
            title = title,
            author = author,
            epubVersion = epubVersion,
            spineHrefs = spineHrefs,
            navPath = navPath,
            ncxPath = ncxPath,
            coverPath = findCoverPath(doc, manifest),
        )
    }

    private fun findCoverPath(doc: Document, manifest: Map<String, Item>): String? {
        manifest.values.firstOrNull {
            "cover-image" in it.properties.split(' ') && it.mediaType.startsWith("image/")
        }?.let { return it.path }

        val coverId = doc.elements("meta")
            .firstOrNull { it.getAttribute("name").equals("cover", ignoreCase = true) }
            ?.getAttribute("content")?.trim()?.ifBlank { null }
        if (coverId != null) {
            manifest[coverId]?.takeIf { it.mediaType.startsWith("image/") }?.let { return it.path }
        }

        return manifest.values.firstOrNull {
            it.mediaType.startsWith("image/") &&
                it.path.substringAfterLast('/').contains("cover", ignoreCase = true)
        }?.path
    }

    fun encryptsContentDocuments(encryptionXml: ByteArray?): Boolean {
        if (encryptionXml == null || encryptionXml.isEmpty()) return false
        val doc = parse(encryptionXml) ?: return false
        return doc.elements("CipherReference").any { reference ->
            val uri = reference.getAttribute("URI").lowercase()
            uri.endsWith(".xhtml") || uri.endsWith(".html") || uri.endsWith(".htm") || uri.endsWith(".opf")
        }
    }

    fun readToc(files: Map<String, ByteArray>, pkg: OpfPackage): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val deepest = HashMap<String, Int>()
        for (link in readTocLinks(files, pkg)) {
            val known = deepest[link.path]
            if (known == null || link.level > known) {
                out[link.path] = link.title
                deepest[link.path] = link.level
            }
        }
        return out
    }

    fun readTocLinks(files: Map<String, ByteArray>, pkg: OpfPackage): List<EpubTocLink> {

        val navLinks = pkg.navPath?.let { path ->
            files[path]?.let { bytes ->
                runCatching { readNavLinks(bytes, EpubArchive.dirOf(path)) }.getOrNull()
            }
        }.orEmpty()
        val ncxLinks = pkg.ncxPath?.let { path ->
            files[path]?.let { bytes ->
                runCatching { readNcxLinks(bytes, EpubArchive.dirOf(path)) }.getOrNull()
            }
        }.orEmpty()
        return pickRicherToc(navLinks, ncxLinks)
    }

    private fun readNcxLinks(bytes: ByteArray, baseDir: String): List<EpubTocLink> {
        val doc = parse(bytes) ?: return emptyList()
        val out = ArrayList<EpubTocLink>()
        for (navPoint in doc.elements("navPoint")) {

            val title = navPoint.descendants("text").firstOrNull()
                ?.textContent?.replace(WHITESPACE, " ")?.trim().orEmpty()
            val src = navPoint.descendants("content").firstOrNull()
                ?.getAttribute("src")?.trim().orEmpty()
            if (title.isEmpty() || src.isEmpty()) continue
            out += EpubTocLink(
                path = EpubArchive.resolve(baseDir, src),
                fragment = fragmentOf(src),
                title = title,
                level = ancestorCount(navPoint, "navPoint"),
            )
        }
        return out.distinctBy { "${it.path}#${it.fragment}" }
    }

    private fun readNavLinks(bytes: ByteArray, baseDir: String): List<EpubTocLink> {
        val doc = parse(bytes) ?: return emptyList()
        val navs = doc.elements("nav")

        val scope: Element = navs.firstOrNull { navTypeOf(it).contains("toc") }
            ?: navs.firstOrNull { roleOf(it).contains("doc-toc") }
            ?: navs.firstOrNull()
            ?: doc.documentElement
            ?: return emptyList()
        val out = ArrayList<EpubTocLink>()
        for (anchor in scope.descendants("a")) {
            val href = anchor.getAttribute("href").trim()
            if (href.isEmpty()) continue
            val title = anchor.textContent?.replace(WHITESPACE, " ")?.trim().orEmpty()
            if (title.isEmpty()) continue
            out += EpubTocLink(
                path = EpubArchive.resolve(baseDir, href),
                fragment = fragmentOf(href),
                title = title,
                level = (ancestorCount(anchor, "ol") - 1).coerceAtLeast(0),
            )
        }
        return out.distinctBy { "${it.path}#${it.fragment}" }
    }

    private fun roleOf(nav: Element): String =
        nav.getAttribute("role").orEmpty().lowercase()

    private fun navTypeOf(nav: Element): String {
        val byNs = nav.getAttributeNS(NS_OPS, "type").orEmpty()
        return (if (byNs.isNotBlank()) byNs else nav.getAttribute("epub:type")).lowercase()
    }

    private fun fragmentOf(href: String): String? =
        href.substringAfter('#', "").trim().ifBlank { null }

    private fun ancestorCount(element: Element, localName: String): Int {
        var count = 0
        var node = element.parentNode
        while (node != null) {
            if (node is Element) {
                val name = node.localName ?: node.tagName.substringAfter(':')
                if (name == localName) count++
            }
            node = node.parentNode
        }
        return count
    }

    private val WHITESPACE = Regex("\\s+")

    fun mediaTypeOf(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        else -> "application/octet-stream"
    }

    private data class Item(val path: String, val mediaType: String, val properties: String)

    private fun textOfFirst(doc: Document, ns: String, localName: String): String? {
        val byNs = doc.getElementsByTagNameNS(ns, localName)
        if (byNs.length > 0) {
            val text = byNs.item(0)?.textContent?.trim()
            if (!text.isNullOrBlank()) return text
        }
        val plain = doc.getElementsByTagName(localName)
        if (plain.length > 0) {
            val text = plain.item(0)?.textContent?.trim()
            if (!text.isNullOrBlank()) return text
        }
        return null
    }

    private fun Document.elements(localName: String): List<Element> {
        val byNs = getElementsByTagNameNS("*", localName)
        if (byNs.length > 0) {
            return (0 until byNs.length).mapNotNull { byNs.item(it) as? Element }
        }
        val plain = getElementsByTagName(localName)
        return (0 until plain.length).mapNotNull { plain.item(it) as? Element }
    }

    private fun Element.descendants(localName: String): List<Element> {
        val byNs = getElementsByTagNameNS("*", localName)
        if (byNs.length > 0) {
            return (0 until byNs.length).mapNotNull { byNs.item(it) as? Element }
        }
        val plain = getElementsByTagName(localName)
        return (0 until plain.length).mapNotNull { plain.item(it) as? Element }
    }

    private fun Element.children(localName: String): List<Element> {
        val out = ArrayList<Element>()
        val nodes = childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val element = node as Element
            val name = element.localName ?: element.tagName.substringAfter(':')
            if (name == localName) out += element
        }
        return out
    }

    private fun parse(bytes: ByteArray): Document? = try {
        newBuilder().parse(ByteArrayInputStream(bytes))
    } catch (_: Exception) {
        null
    }

    private fun newBuilder(): DocumentBuilder {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.isExpandEntityReferences = false
        factory.isXIncludeAware = false

        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        val builder = factory.newDocumentBuilder()

        builder.setEntityResolver { _, _ -> InputSource(StringReader("")) }
        return builder
    }

}

internal fun pickRicherToc(
    navLinks: List<EpubTocLink>,
    ncxLinks: List<EpubTocLink>,
): List<EpubTocLink> = when {
    navLinks.isEmpty() -> ncxLinks
    ncxLinks.isEmpty() -> navLinks
    tocRichness(ncxLinks) > tocRichness(navLinks) -> ncxLinks
    else -> navLinks
}

internal fun tocRichness(links: List<EpubTocLink>): Int =
    (links.maxOfOrNull { it.level } ?: 0) * 1000 + minOf(links.size, 999)
