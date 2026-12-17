#!/usr/bin/env python3


import base64
import json
import os
import shutil
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
OUT_DIR = os.path.join(HERE, "samples")


PNG_1PX = base64.b64decode(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
)

CONTAINER = """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles>
    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
  </rootfiles>
</container>
"""


def content_doc(title, body, css=None, lang="zh-CN"):
    css_link = f'<link rel="stylesheet" type="text/css" href="{css}"/>' if css else ""
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" xml:lang="{lang}">
<head>
  <meta charset="utf-8"/>
  <title>{title}</title>
  {css_link}
</head>
<body>
  <h1>{title}</h1>
{body}
</body>
</html>
"""


def opf_epub2(title, identifier, manifest_items, spine_ids, ncx_id="ncx"):
    """EPUB 2.0 OPF，目录走 NCX。"""
    items = "\n".join(
        f'    <item id="{i}" href="{h}" media-type="{m}"/>' for i, h, m in manifest_items
    )
    spine = "\n".join(f'    <itemref idref="{s}"/>' for s in spine_ids)
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="bookid">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>{title}</dc:title>
    <dc:language>zh-CN</dc:language>
    <dc:identifier id="bookid">{identifier}</dc:identifier>
    <dc:creator>iread 测试样本</dc:creator>
  </metadata>
  <manifest>
{items}
  </manifest>
  <spine toc="{ncx_id}">
{spine}
  </spine>
</package>
"""


def opf_epub3(title, identifier, manifest_items, spine_ids, nav_id="nav", extra_meta=""):
    """EPUB 3.0 OPF，目录走 nav.xhtml。"""
    items = "\n".join(
        f'    <item id="{i}" href="{h}" media-type="{m}"'
        + (' properties="nav"' if i == nav_id else "")
        + "/>"
        for i, h, m in manifest_items
    )
    spine = "\n".join(f'    <itemref idref="{s}"/>' for s in spine_ids)
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="bookid">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>{title}</dc:title>
    <dc:language>zh-CN</dc:language>
    <dc:identifier id="bookid">{identifier}</dc:identifier>
    <dc:creator>iread 测试样本</dc:creator>
    <meta property="dcterms:modified">2026-10-29T00:00:00Z</meta>
{extra_meta}
  </metadata>
  <manifest>
{items}
  </manifest>
  <spine>
{spine}
  </spine>
</package>
"""


def ncx(title, points):
    """points: [(id, label, src)]"""
    nav_points = "\n".join(
        f"""    <navPoint id="{pid}" playOrder="{idx + 1}">
      <navLabel><text>{label}</text></navLabel>
      <content src="{src}"/>
    </navPoint>"""
        for idx, (pid, label, src) in enumerate(points)
    )
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
  <head>
    <meta name="dtb:uid" content="iread-sample"/>
    <meta name="dtb:depth" content="1"/>
  </head>
  <docTitle><text>{title}</text></docTitle>
  <navMap>
{nav_points}
  </navMap>
</ncx>
"""


def nav_doc(title, entries):
    """entries: [(label, href)]"""
    items = "\n".join(f'      <li><a href="{h}">{l}</a></li>' for l, h in entries)
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
<head><meta charset="utf-8"/><title>目录</title></head>
<body>
  <nav epub:type="toc" id="toc">
    <h1>{title}</h1>
    <ol>
{items}
    </ol>
  </nav>
</body>
</html>
"""


def write_epub(filename, files, truncate_ratio=None):
    """files 为 {相对路径: bytes|str}；mimetype 固定为首条且不压缩。"""
    os.makedirs(OUT_DIR, exist_ok=True)
    path = os.path.join(OUT_DIR, filename)
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as zf:
        info = zipfile.ZipInfo("mimetype")
        info.compress_type = zipfile.ZIP_STORED
        zf.writestr(info, "application/epub+zip")
        for name, data in files.items():
            payload = data.encode("utf-8") if isinstance(data, str) else data
            zf.writestr(name, payload)
    if truncate_ratio:
        size = os.path.getsize(path)
        with open(path, "r+b") as fp:
            fp.truncate(int(size * truncate_ratio))
    return path



def sample_epub2_ncx():
    ch1 = content_doc("第一章 起点", "<p>这是第一章的正文，用于验证 NCX 目录解析。</p>")
    ch2 = content_doc("第二章 转折", "<p>这是第二章的正文。</p>")
    manifest = [
        ("ncx", "toc.ncx", "application/x-dtbncx+xml"),
        ("cover-img", "images/cover.png", "image/png"),
        ("ch1", "text/ch1.xhtml", "application/xhtml+xml"),
        ("ch2", "text/ch2.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub2("EPUB2 标准样本", "urn:uuid:iread-01", manifest, ["ch1", "ch2"]),
        "OEBPS/toc.ncx": ncx("EPUB2 标准样本", [
            ("np1", "第一章 起点", "text/ch1.xhtml"),
            ("np2", "第二章 转折", "text/ch2.xhtml"),
        ]),
        "OEBPS/text/ch1.xhtml": ch1,
        "OEBPS/text/ch2.xhtml": ch2,
        "OEBPS/images/cover.png": PNG_1PX,
    }
    return write_epub("01-epub2-ncx.epub", files)



def sample_epub3_nav():
    chs = [content_doc(f"第{i}章", f"<p>EPUB3 nav 目录样本，第 {i} 段正文。</p>") for i in (1, 2, 3)]
    manifest = [
        ("nav", "nav.xhtml", "application/xhtml+xml"),
        ("ch1", "text/ch1.xhtml", "application/xhtml+xml"),
        ("ch2", "text/ch2.xhtml", "application/xhtml+xml"),
        ("ch3", "text/ch3.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub3("EPUB3 ncx 缺失样本", "urn:uuid:iread-02", manifest, ["ch1", "ch2", "ch3"]),
        "OEBPS/nav.xhtml": nav_doc("目录", [
            ("第1章", "text/ch1.xhtml"),
            ("第2章", "text/ch2.xhtml"),
            ("第3章", "text/ch3.xhtml"),
        ]),
        "OEBPS/text/ch1.xhtml": chs[0],
        "OEBPS/text/ch2.xhtml": chs[1],
        "OEBPS/text/ch3.xhtml": chs[2],
    }
    return write_epub("02-epub3-nav.epub", files)



def sample_complex_css():
    css = """@page { margin: 12pt; }
body { font-family: serif; text-align: justify; }
h1 { page-break-before: always; }
table { width: 120%; border-collapse: collapse; }
td { border: 1px solid #999; padding: 2pt; white-space: nowrap; }
.float-box { float: left; width: 45%; margin: 0 8pt 8pt 0; }
.fixed { position: absolute; top: 10pt; left: 10pt; }
#huge { font-size: 42pt; line-height: 1.1; }
"""
    body = """
<p class="float-box">左浮动段落，用于检验阅读器在浮动布局下的重排行为。</p>
<table>
  <tr><td>超宽表格单元 A</td><td>超宽表格单元 B</td><td>超宽表格单元 C</td></tr>
</table>
<p class="fixed">绝对定位文本（可能与正文重叠）。</p>
<p id="huge">超大字号段落</p>
"""
    manifest = [
        ("nav", "nav.xhtml", "application/xhtml+xml"),
        ("css", "styles/main.css", "text/css"),
        ("ch1", "text/ch1.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub3("复杂 CSS 样本", "urn:uuid:iread-03", manifest, ["ch1"]),
        "OEBPS/nav.xhtml": nav_doc("目录", [("复杂排版章", "text/ch1.xhtml")]),
        "OEBPS/styles/main.css": css,
        "OEBPS/text/ch1.xhtml": content_doc("复杂排版章", body, css="../styles/main.css"),
    }
    return write_epub("03-complex-css.epub", files)



def sample_footnote():
    body = """
<p>正文中的脚注引用<span epub:type="noteref" id="fnref1"><a href="#fn1">[1]</a></span>，用于验证脚注跳转与返回。</p>
<aside epub:type="footnote" id="fn1"><p>[1] 这是一个脚注的正文内容。</p></aside>
"""
    manifest = [
        ("nav", "nav.xhtml", "application/xhtml+xml"),
        ("ch1", "text/ch1.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub3("脚注样本", "urn:uuid:iread-04", manifest, ["ch1"]),
        "OEBPS/nav.xhtml": nav_doc("目录", [("含脚注章", "text/ch1.xhtml")]),
        "OEBPS/text/ch1.xhtml": content_doc("含脚注章", body),
    }
    return write_epub("04-footnote.epub", files)



def sample_missing_image():
    body = """
<p>下面这张图片在包内不存在，用于验证缺图降级：<img src="../images/not-exist.png" alt="缺失的图片"/></p>
<p>缺图不应导致整本打不开。</p>
"""
    manifest = [
        ("nav", "nav.xhtml", "application/xhtml+xml"),
        ("ch1", "text/ch1.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub3("缺图样本", "urn:uuid:iread-05", manifest, ["ch1"]),
        "OEBPS/nav.xhtml": nav_doc("目录", [("缺图章", "text/ch1.xhtml")]),
        "OEBPS/text/ch1.xhtml": content_doc("缺图章", body),
    }
    return write_epub("05-missing-image.epub", files)



def sample_script_inject():
    body = """
<p onclick="alert('inline-handler')">带内联事件属性的段落。</p>
<script>alert('inline-script'); document.body.innerHTML='被脚本改写';</script>
<p><a href="javascript:alert('js-url')">javascript 伪协议链接</a></p>
<iframe src="about:blank" srcdoc="&lt;script&gt;alert('iframe')&lt;/script&gt;"></iframe>
"""
    manifest = [
        ("nav", "nav.xhtml", "application/xhtml+xml"),
        ("ch1", "text/ch1.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub3("脚本注入样本", "urn:uuid:iread-06", manifest, ["ch1"]),
        "OEBPS/nav.xhtml": nav_doc("目录", [("脚本章", "text/ch1.xhtml")]),
        "OEBPS/text/ch1.xhtml": content_doc("脚本章", body),
    }
    return write_epub("06-script-inject.epub", files)



def sample_remote_resource():
    body = """
<p>远程图片：<img src="https://example.com/tracker.png" alt="remote"/></p>
<p>协议相对图片：<img src="//example.com/a.png" alt="remote2"/></p>
<div style="background-image:url(http://example.com/bg.png)">带远程背景的块</div>
<p><a href="https://example.com/page">外部链接</a></p>
"""
    head_css = '<link rel="stylesheet" type="text/css" href="https://cdn.example.com/remote.css"/>'
    doc = content_doc("远程资源章", body).replace("</head>", head_css + "\n</head>")
    manifest = [
        ("nav", "nav.xhtml", "application/xhtml+xml"),
        ("ch1", "text/ch1.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub3("远程资源样本", "urn:uuid:iread-07", manifest, ["ch1"]),
        "OEBPS/nav.xhtml": nav_doc("目录", [("远程资源章", "text/ch1.xhtml")]),
        "OEBPS/text/ch1.xhtml": doc,
    }
    return write_epub("07-remote-resource.epub", files)



def sample_drm():
    encryption = """<?xml version="1.0" encoding="UTF-8"?>
<encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container"
            xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
  <enc:EncryptedData>
    <enc:EncryptionMethod Algorithm="http://www.w3.org/2001/04/xmlenc#aes256-cbc"/>
    <enc:CipherData>
      <enc:CipherReference URI="OEBPS/text/ch1.xhtml"/>
    </enc:CipherData>
  </enc:EncryptedData>
</encryption>
"""
    rights = """<?xml version="1.0" encoding="UTF-8"?>
<rights xmlns="http://www.idpf.org/2013/08/rights">
  <license token="sample-drm-token"/>
</rights>
"""
    manifest = [
        ("nav", "nav.xhtml", "application/xhtml+xml"),
        ("ch1", "text/ch1.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "META-INF/encryption.xml": encryption,
        "META-INF/rights.xml": rights,
        "OEBPS/content.opf": opf_epub3("DRM 样本", "urn:uuid:iread-08", manifest, ["ch1"]),
        "OEBPS/nav.xhtml": nav_doc("目录", [("加密章", "text/ch1.xhtml")]),
        
        "OEBPS/text/ch1.xhtml": b"\x00\x01\x02encrypted-payload\xff\xfe",
    }
    return write_epub("08-drm.epub", files)



def sample_truncated():
    ch1 = content_doc("截断样本", "<p>" + "填充内容。" * 400 + "</p>")
    manifest = [
        ("nav", "nav.xhtml", "application/xhtml+xml"),
        ("ch1", "text/ch1.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub3("截断样本", "urn:uuid:iread-09", manifest, ["ch1"]),
        "OEBPS/nav.xhtml": nav_doc("目录", [("截断章", "text/ch1.xhtml")]),
        "OEBPS/text/ch1.xhtml": ch1,
    }
    return write_epub("09-truncated.epub", files, truncate_ratio=0.55)



def sample_fixed_layout():
    body = '<div style="width:600px;height:860px;position:relative;"><p>固定版式页面内容</p></div>'
    doc = content_doc("固定版式章", body)
    doc = doc.replace(
        "<head>",
        '<head>\n  <meta name="viewport" content="width=600, height=860"/>',
    )
    extra_meta = """    <meta property="rendition:layout">pre-paginated</meta>
    <meta property="rendition:orientation">portrait</meta>
    <meta property="rendition:spread">none</meta>"""
    manifest = [
        ("nav", "nav.xhtml", "application/xhtml+xml"),
        ("ch1", "text/ch1.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub3(
            "固定版式样本", "urn:uuid:iread-10", manifest, ["ch1"], extra_meta=extra_meta
        ),
        "OEBPS/nav.xhtml": nav_doc("目录", [("固定版式章", "text/ch1.xhtml")]),
        "OEBPS/text/ch1.xhtml": doc,
    }
    return write_epub("10-fixed-layout.epub", files)



def sample_no_toc():
    ch1 = content_doc("无目录章一", "<p>本书既没有 NCX 也没有 nav。</p>")
    ch2 = content_doc("无目录章二", "<p>阅读顺序只能来自 spine。</p>")
    manifest = [
        ("ch1", "text/ch1.xhtml", "application/xhtml+xml"),
        ("ch2", "text/ch2.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub3("无目录样本", "urn:uuid:iread-11", manifest, ["ch1", "ch2"], nav_id="none"),
        "OEBPS/text/ch1.xhtml": ch1,
        "OEBPS/text/ch2.xhtml": ch2,
    }
    return write_epub("11-no-toc.epub", files)



def sample_deep_path():
    body = '<p>深层目录中的章节，引用上两级样式与上三级图片。</p>' \
           '<p><img src="../../../images/pic.png" alt="deep"/></p>'
    doc = content_doc("深层路径章", body, css="../../../styles/base.css")
    manifest = [
        ("nav", "nav.xhtml", "application/xhtml+xml"),
        ("css", "styles/base.css", "text/css"),
        ("img", "images/pic.png", "image/png"),
        ("ch1", "a/b/c/ch1.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub3("深层路径样本", "urn:uuid:iread-12", manifest, ["ch1"]),
        "OEBPS/nav.xhtml": nav_doc("目录", [("深层路径章", "a/b/c/ch1.xhtml")]),
        "OEBPS/styles/base.css": "body{font-family:serif;}",
        "OEBPS/images/pic.png": PNG_1PX,
        "OEBPS/a/b/c/ch1.xhtml": doc,
    }
    return write_epub("12-deep-path.epub", files)



def sample_cfi_anchor():
    """目录项带 fragment 锚点，用于验证锚点跳转（不得引入 CFI 作为主定位）。"""
    ch1 = content_doc(
        "锚点章",
        '<p id="sec2">第二节起始段落。</p>\n<p>后续正文。</p>',
    )
    manifest = [
        ("nav", "nav.xhtml", "application/xhtml+xml"),
        ("ncx", "toc.ncx", "application/x-dtbncx+xml"),
        ("ch1", "text/ch1.xhtml", "application/xhtml+xml"),
    ]
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub3("锚点样本", "urn:uuid:iread-13", manifest, ["ch1"]),
        "OEBPS/nav.xhtml": nav_doc("目录", [
            ("锚点章（开头）", "text/ch1.xhtml"),
            ("锚点章·第二节", "text/ch1.xhtml#sec2"),
        ]),
        "OEBPS/toc.ncx": ncx("锚点样本", [
            ("np1", "锚点章（开头）", "text/ch1.xhtml"),
            ("np2", "锚点章·第二节", "text/ch1.xhtml#sec2"),
        ]),
        "OEBPS/text/ch1.xhtml": ch1,
    }
    return write_epub("13-toc-fragment.epub", files)







def sample_wrapped_dir():
    """整包多套一层目录：所有条目都在 wrapped/ 下，container.xml 也在那一层。

    来路：先建个文件夹再压缩、或某些批量转换工具导出。
    兜底：规范化路径按「路径尾部」匹配条目名。
    """
    ch1 = content_doc("第一章 起点", "<p>整包多套了一层目录，正文照样能读。</p>")
    ch2 = content_doc("第二章 转折", "<p>第二章的正文。</p>")
    files = {
        
        
        "wrapped/META-INF/container.xml": CONTAINER,
        "wrapped/OEBPS/content.opf": opf_epub2(
            "套目录样本",
            "urn:wrapped",
            [
                ("c1", "Text/ch1.xhtml", "application/xhtml+xml"),
                ("c2", "Text/ch2.xhtml", "application/xhtml+xml"),
                ("ncx", "toc.ncx", "application/x-dtbncx+xml"),
            ],
            ["c1", "c2"],
        ),
        "wrapped/OEBPS/toc.ncx": ncx("套目录样本", [
            ("np1", "第一章 起点", "Text/ch1.xhtml"),
            ("np2", "第二章 转折", "Text/ch2.xhtml"),
        ]),
        "wrapped/OEBPS/Text/ch1.xhtml": ch1,
        "wrapped/OEBPS/Text/ch2.xhtml": ch2,
    }
    return write_epub("14-wrapped-dir.epub", files)


def sample_case_mismatch():
    """OPF 里写的 href 是 `Text/Ch1.xhtml`，包里实际叫 `ch1.xhtml`。

    来路：Windows 上打包（文件系统不区分大小写），后来改了文件名的大小写而 OPF 没跟着改。
    兜底：条目名比对忽略大小写。
    """
    ch1 = content_doc("第一章 起点", "<p>OPF 写的是 Ch1.xhtml，包里是小写的 ch1.xhtml。</p>")
    ch2 = content_doc("第二章 转折", "<p>第二章的正文。</p>")
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub2(
            "大小写样本",
            "urn:case",
            [
                ("c1", "Text/Ch1.xhtml", "application/xhtml+xml"),
                ("c2", "Text/Ch2.xhtml", "application/xhtml+xml"),
                ("ncx", "toc.ncx", "application/x-dtbncx+xml"),
            ],
            ["c1", "c2"],
        ),
        "OEBPS/toc.ncx": ncx("大小写样本", [
            ("np1", "第一章 起点", "Text/Ch1.xhtml"),
            ("np2", "第二章 转折", "Text/Ch2.xhtml"),
        ]),
        
        "OEBPS/Text/ch1.xhtml": ch1,
        "OEBPS/Text/ch2.xhtml": ch2,
    }
    return write_epub("15-case-mismatch.epub", files)


def sample_no_spine():
    """OPF 里 spine 是空的，但正文 XHTML 齐全。

    来路：脚本批量生成的书、或 OPF 被精简过。
    兜底：spine 为空时按名字顺序把包里所有 XHTML 当正文。
    """
    ch1 = content_doc("第一章 起点", "<p>这本书的 OPF 没有 spine，只能靠包里的 XHTML 兜底。</p>")
    ch2 = content_doc("第二章 转折", "<p>第二章的正文。</p>")
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/content.opf": opf_epub2(
            "无 spine 样本",
            "urn:nospine",
            [
                ("c1", "Text/ch1.xhtml", "application/xhtml+xml"),
                ("c2", "Text/ch2.xhtml", "application/xhtml+xml"),
            ],
            
            [],
            ncx_id="",
        ),
        "OEBPS/Text/ch1.xhtml": ch1,
        "OEBPS/Text/ch2.xhtml": ch2,
    }
    return write_epub("16-no-spine.epub", files)


def sample_opf_mismatch():
    """container.xml 指名 `OEBPS/content.opf`，包里实际叫 `OEBPS/package.opf`。

    来路：改过包文件名、或打包时重命名但漏改 container.xml。
    兜底：找不到指名的 OPF 时，改用包里名字最短的那个 `.opf`。
    """
    ch1 = content_doc("第一章 起点", "<p>container.xml 指的文件不存在，包里只有一个 package.opf。</p>")
    ch2 = content_doc("第二章 转折", "<p>第二章的正文。</p>")
    files = {
        "META-INF/container.xml": CONTAINER,
        "OEBPS/package.opf": opf_epub2(
            "OPF 改名样本",
            "urn:opfname",
            [
                ("c1", "Text/ch1.xhtml", "application/xhtml+xml"),
                ("c2", "Text/ch2.xhtml", "application/xhtml+xml"),
                ("ncx", "toc.ncx", "application/x-dtbncx+xml"),
            ],
            ["c1", "c2"],
        ),
        "OEBPS/toc.ncx": ncx("OPF 改名样本", [
            ("np1", "第一章 起点", "Text/ch1.xhtml"),
            ("np2", "第二章 转折", "Text/ch2.xhtml"),
        ]),
        "OEBPS/Text/ch1.xhtml": ch1,
        "OEBPS/Text/ch2.xhtml": ch2,
    }
    return write_epub("17-opf-mismatch.epub", files)



def sample_no_container():
    """完全没有 META-INF/container.xml，但正文与图片都在。

    来路：手工打包时漏了 META-INF、或用脚本把 XHTML 目录直接 zip 起来。
    旧代码：「缺少 META-INF/container.xml，可能不是 EPUB 文件」→ 整本打不开。
    1.0.3 起走暴力模式：按条目名顺序抽取，图片照旧落盘。
    """
    ch1 = content_doc("第一章 起点", "<p>这本书没有 container.xml。</p><p><img src='../Images/pic.png'/></p>")
    ch2 = content_doc("第二章 转折", "<p>第二章的正文。</p>")
    files = {
        
        "Text/ch1.xhtml": ch1,
        "Text/ch2.xhtml": ch2,
        "Images/pic.png": PNG_1PX,
    }
    return write_epub("18-no-container.epub", files)


SAMPLES = [
    ("01-epub2-ncx.epub", "EPUB2 + NCX 目录", sample_epub2_ncx),
    ("02-epub3-nav.epub", "EPUB3 + nav 目录", sample_epub3_nav),
    ("03-complex-css.epub", "复杂 CSS（浮动/超宽表格/绝对定位/超大字号）", sample_complex_css),
    ("04-footnote.epub", "脚注 noteref + aside", sample_footnote),
    ("05-missing-image.epub", "缺图降级", sample_missing_image),
    ("06-script-inject.epub", "脚本注入（必须拦截）", sample_script_inject),
    ("07-remote-resource.epub", "远程资源（必须拦截）", sample_remote_resource),
    ("08-drm.epub", "DRM 保护（必须提示不支持）", sample_drm),
    ("09-truncated.epub", "文件截断损坏", sample_truncated),
    ("10-fixed-layout.epub", "固定版式 pre-paginated", sample_fixed_layout),
    ("11-no-toc.epub", "无任何目录（仅 spine）", sample_no_toc),
    ("12-deep-path.epub", "深层相对路径", sample_deep_path),
    ("13-toc-fragment.epub", "目录锚点 fragment", sample_cfi_anchor),
    ("14-wrapped-dir.epub", "整包多套一层目录（按路径尾部兜底）", sample_wrapped_dir),
    ("15-case-mismatch.epub", "OPF 大小写与实际条目名不一致", sample_case_mismatch),
    ("16-no-spine.epub", "空 spine（按包里 XHTML 兜底）", sample_no_spine),
    ("17-opf-mismatch.epub", "container 指名的 OPF 不存在", sample_opf_mismatch),
    ("18-no-container.epub", "完全没有 container.xml（走暴力模式）", sample_no_container),
]


def main():
    if os.path.isdir(OUT_DIR):
        shutil.rmtree(OUT_DIR)
    os.makedirs(OUT_DIR, exist_ok=True)

    manifest = []
    for filename, purpose, builder in SAMPLES:
        path = builder()
        size = os.path.getsize(path)
        
        try:
            with zipfile.ZipFile(path) as zf:
                entries = len(zf.namelist())
        except zipfile.BadZipFile:
            entries = -1
        manifest.append({
            "file": filename,
            "purpose": purpose,
            "sizeBytes": size,
            "entries": entries,
            "intentionallyCorrupt": entries == -1,
        })
        entry_text = "已损坏" if entries == -1 else f"{entries:>2} entries"
        print(f"{filename:26} {size:>7} B  {entry_text:>11}  {purpose}")

    with open(os.path.join(OUT_DIR, "manifest.json"), "w", encoding="utf-8") as fp:
        json.dump(manifest, fp, ensure_ascii=False, indent=2)
    print(f"\n共 {len(manifest)} 个样本，输出目录：{OUT_DIR}")


if __name__ == "__main__":
    main()
