#!/usr/bin/env python3

from __future__ import annotations

import argparse
import collections
import io
import os
import re
import subprocess
import sys

VISIBILITY = re.compile(r"^(private|internal) (?=(fun|val|const val|class|object|interface|sealed))")


def normalize(text: str) -> collections.Counter:
    lines = []
    for raw in text.split("\n"):
        line = raw.rstrip()
        if not line.strip():
            continue
        if line.startswith("package ") or line.startswith("import "):
            continue
        lines.append(VISIBILITY.sub("", line))
    return collections.Counter(lines)


def read_before(spec: str) -> str:
    """`ref:path` → git show；否则当作本地文件。"""
    if ":" in spec and not os.path.exists(spec):
        ref, path = spec.split(":", 1)
        out = subprocess.run(
            ["git", "show", f"{ref}:{path}"],
            capture_output=True,
            text=True,
            encoding="utf-8",
        )
        if out.returncode != 0:
            sys.exit(f"git show {ref}:{path} 失败：{out.stderr.strip()}")
        return out.stdout
    return io.open(spec, encoding="utf-8").read()


def expand_after(paths: list[str]) -> list[str]:
    files: list[str] = []
    for p in paths:
        if os.path.isdir(p):
            for root, _dirs, names in os.walk(p):
                files.extend(os.path.join(root, n) for n in names if n.endswith(".kt"))
        else:
            files.append(p)
    return files


def main() -> int:
    ap = argparse.ArgumentParser(description="验证纯搬运重构（逐行等价）")
    ap.add_argument("--before", required=True, help="基线：git 引用:路径，或本地文件")
    ap.add_argument("--after", required=True, nargs="+", help="拆分后的文件或目录")
    args = ap.parse_args()

    before = normalize(read_before(args.before))
    after: collections.Counter = collections.Counter()
    files = expand_after(args.after)
    if not files:
        sys.exit("--after 没有匹配到任何 .kt 文件")
    for f in files:
        after += normalize(io.open(f, encoding="utf-8").read())

    missing = list((before - after).elements())
    extra = list((after - before).elements())

    print(f"基线 {sum(before.values())} 行 / 结果 {sum(after.values())} 行（{len(files)} 个文件）")
    print(f"丢失 {len(missing)} 行，多出 {len(extra)} 行")
    for line in missing[:10]:
        print("  - " + line[:100])
    for line in extra[:10]:
        print("  + " + line[:100])

    if missing or extra:
        print("\nFAIL：内容有差异，这不是纯搬运")
        return 1
    print("\nPASS：逐行等价")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
