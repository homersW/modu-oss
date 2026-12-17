#!/usr/bin/env python3


import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_CORPUS = os.path.normpath(os.path.join(HERE, "..", "..", "..", "txt"))
SAMPLE_BYTES = 512 * 1024
CHUNK = 1024 * 1024


RE_CN_CHAPTER = re.compile(
    r"^\s{0,6}(第\s*[0-9零一二三四五六七八九十百千万两〇]+\s*[章回节篇集])(?![0-9])"
)
RE_CN_VOLUME = re.compile(r"^\s{0,6}第\s*[0-9零一二三四五六七八九十百千万两〇]+\s*卷")
RE_EN_CHAPTER = re.compile(r"^\s{0,6}(?:Chapter|CHAPTER|chapter)\s+[0-9IVXLC]+")
RE_URL = re.compile(r"(https?://|www\.|\.com|\.net|\.cn|微信|公众号)", re.IGNORECASE)


def sniff_encoding(path):
    """BOM → UTF-8 严格 → GB18030 兜底。"""
    with open(path, "rb") as fp:
        head = fp.read(SAMPLE_BYTES)

    if head.startswith(b"\xef\xbb\xbf"):
        return "UTF-8-BOM", head[3:]
    if head.startswith(b"\xff\xfe"):
        return "UTF-16-LE", head[2:]
    if head.startswith(b"\xfe\xff"):
        return "UTF-16-BE", head[2:]

    cut = head.rfind(b"\n")
    probe = head[: cut + 1] if cut > 0 else head
    try:
        probe.decode("utf-8")
        encoding = "UTF-8"
    except UnicodeDecodeError:
        encoding = "GB18030"
    return encoding, probe


def analyze_file(path):
    encoding, probe = sniff_encoding(path)
    text = None
    for enc in {encoding, "utf-8", "gb18030"}:
        try:
            text = probe.decode(enc)
            break
        except UnicodeDecodeError:
            continue
    if text is None:
        text = probe.decode("gb18030", errors="replace")

    crlf = text.count("\r\n")
    lf_only = text.count("\n") - crlf
    encoding_used = encoding
    if encoding == "GB18030" and crlf > 0 and text.count("\r") > crlf:
        encoding_used = "GB18030"

    result = {
        "file": os.path.basename(path),
        "sizeBytes": os.path.getsize(path),
        "encoding": encoding_used,
        "newline": "CRLF" if crlf > lf_only else "LF",
        "sampleChars": len(text),
        "sampleLines": text.count("\n") + 1,
        "titles": [],
        "chapterHits": 0,
        "volumeHits": 0,
        "englishHits": 0,
        "urlLines": 0,
        "blankRatio": 0.0,
        "firstLine": "",
    }

    
    lines = text.split("\n")
    blank = 0
    for raw in lines:
        line = raw.rstrip("\r")
        if not line.strip():
            blank += 1
            continue
        if RE_URL.search(line):
            result["urlLines"] += 1
        if RE_CN_VOLUME.match(line):
            result["volumeHits"] += 1
        if RE_CN_CHAPTER.match(line):
            result["chapterHits"] += 1
            if len(result["titles"]) < 3:
                result["titles"].append(line.strip()[:40])
        if RE_EN_CHAPTER.match(line):
            result["englishHits"] += 1
    result["blankRatio"] = round(blank / max(1, len(lines)), 3)
    result["firstLine"] = next((l.strip()[:60] for l in lines if l.strip()), "")

    
    total_chapters = 0
    total_volumes = 0
    carry = ""
    with open(path, "rb") as fp:
        while True:
            chunk = fp.read(CHUNK)
            if not chunk:
                break
            try:
                piece = chunk.decode(encoding_used if encoding_used != "UTF-8-BOM" else "utf-8",
                                     errors="replace")
            except LookupError:
                piece = chunk.decode("utf-8", errors="replace")
            piece = carry + piece
            cut = piece.rfind("\n")
            if cut < 0:
                carry = piece
                continue
            body, carry = piece[:cut], piece[cut + 1:]
            for line in body.split("\n"):
                line = line.rstrip("\r")
                if RE_CN_CHAPTER.match(line):
                    total_chapters += 1
                elif RE_CN_VOLUME.match(line):
                    total_volumes += 1
    if carry:
        if RE_CN_CHAPTER.match(carry):
            total_chapters += 1
    result["chapters"] = total_chapters
    result["volumes"] = total_volumes
    return result


def main():
    corpus = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_CORPUS
    if not os.path.isdir(corpus):
        print(f"语料目录不存在：{corpus}")
        return 1

    files = sorted(
        os.path.join(corpus, n) for n in os.listdir(corpus) if n.lower().endswith(".txt")
    )
    if not files:
        print(f"目录内没有 .txt：{corpus}")
        return 1

    reports = [analyze_file(p) for p in files]

    print(f"语料目录：{corpus}\n文件数：{len(reports)}\n")
    header = f"{'编码':<10}{'大小(MB)':>9}{'换行':>6}{'章节数':>7}{'卷':>4}{'空行率':>7}{'URL行':>6}  文件"
    print(header)
    print("-" * len(header))
    for r in sorted(reports, key=lambda x: -x["sizeBytes"]):
        print(
            f"{r['encoding']:<10}{r['sizeBytes'] / 1048576:>9.2f}{r['newline']:>6}"
            f"{r['chapters']:>7}{r['volumes']:>4}{r['blankRatio']:>7.2f}{r['urlLines']:>6}  {r['file']}"
        )

    print("\n各样本前 3 个章节标题：")
    for r in reports:
        titles = " | ".join(r["titles"]) if r["titles"] else "（采样段无章节标记）"
        print(f"  - {r['file'][:40]:<42} {titles}")

    out = os.path.join(HERE, "corpus_report.json")
    with open(out, "w", encoding="utf-8") as fp:
        json.dump(reports, fp, ensure_ascii=False, indent=2)
    print(f"\n报告已写入：{out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
