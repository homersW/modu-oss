#!/usr/bin/env python3


import os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT_DIR = os.path.join(HERE, "generated")

PARA = (
    "这是一段用于压力测试的中文正文，包含常见的标点、逗号、句号与引号“测试”，"
    "并刻意保持与真实网络小说相近的段落长度，以便评估分页与内存表现。"
)


def _text_body(chapter_no, paragraphs=30):
    lines = [f"第{chapter_no}章 压力测试章节 {chapter_no}", ""]
    for i in range(paragraphs):
        lines.append(f"{PARA}（段落 {i + 1}）")
        lines.append("")
    return "\n".join(lines) + "\n"


def gen_large_50mb(path, target_bytes=50 * 1024 * 1024):
    """标准章节 + 约 50MB，用于内存与首屏基准。"""
    written = 0
    idx = 1
    with open(path, "w", encoding="utf-8", newline="\n") as fp:
        while written < target_bytes:
            block = _text_body(idx)
            fp.write(block)
            written += len(block.encode("utf-8"))
            idx += 1
    return idx - 1


def gen_utf16_no_bom(path):
    """无 BOM 的 UTF-16-LE：BOM 检测失效，需靠 0x00 字节密度识别。"""
    body = "".join(_text_body(i) for i in range(1, 21))
    with open(path, "wb") as fp:
        fp.write(body.encode("utf-16-le"))
    return 20


def gen_mixed_newline(path):
    """前一半 CRLF、后一半 LF，验证换行规整化后 charOffset 是否仍一致。"""
    with open(path, "wb") as fp:
        for i in range(1, 41):
            block = _text_body(i, paragraphs=6)
            data = block.replace("\n", "\r\n") if i <= 20 else block
            fp.write(data.encode("utf-8"))
    return 40


def gen_bad_bytes(path):
    """UTF-8 正文中插入非法字节，验证解码容错不崩溃。"""
    with open(path, "wb") as fp:
        for i in range(1, 11):
            fp.write(_text_body(i, paragraphs=4).encode("utf-8"))
            if i == 5:
                fp.write(b"\xff\xfe\x00\x00 broken-bytes \xc3\x28\n")
    return 10


def gen_single_huge_chapter(path, target_bytes=8 * 1024 * 1024):
    """无任何章节标记的单块正文，验证均分兜底且不伪造标题。"""
    chunk = (PARA * 3 + "\n")
    with open(path, "w", encoding="utf-8", newline="\n") as fp:
        written = 0
        while written < target_bytes:
            fp.write(chunk)
            written += len(chunk.encode("utf-8"))
    return 1


def gen_no_chapter(path):
    """有段落但没有任何「第X章」标记。"""
    with open(path, "w", encoding="utf-8", newline="\n") as fp:
        for i in range(60):
            fp.write(f"{PARA}（无章节段落 {i + 1}）\n\n")
    return 1


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    tasks = []

    p = os.path.join(OUT_DIR, "synthetic-50mb.txt")
    chapters = gen_large_50mb(p)
    tasks.append((p, chapters, "50MB 标准章节（内存/首屏基准）"))

    p = os.path.join(OUT_DIR, "utf16-no-bom.txt")
    tasks.append((p, gen_utf16_no_bom(p), "无 BOM 的 UTF-16-LE（编码误判风险）"))

    p = os.path.join(OUT_DIR, "mixed-newline.txt")
    tasks.append((p, gen_mixed_newline(p), "CRLF/LF 混排"))

    p = os.path.join(OUT_DIR, "bad-bytes.txt")
    tasks.append((p, gen_bad_bytes(p), "含非法字节"))

    p = os.path.join(OUT_DIR, "single-huge-chapter.txt")
    tasks.append((p, gen_single_huge_chapter(p), "单章 8MB 无章节标记"))

    p = os.path.join(OUT_DIR, "no-chapter.txt")
    tasks.append((p, gen_no_chapter(p), "完全无章节标记"))

    print(f"{'文件':<26}{'大小(MB)':>10}{'章节':>7}  说明")
    print("-" * 74)
    for path, chapters, note in tasks:
        size = os.path.getsize(path) / 1048576
        print(f"{os.path.basename(path):<26}{size:>10.2f}{chapters:>7}  {note}")
    print(f"\n输出目录：{OUT_DIR}")


if __name__ == "__main__":
    main()
