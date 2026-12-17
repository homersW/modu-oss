#!/usr/bin/env python3

from __future__ import annotations

import argparse
import io
import os



LEFT_PAGE = "M28,37.6 C33,33.2 43,32 52,36.3 L52,75.3 C43,73 33,72.8 28,75.6 Q26,76.3 26,74.2 L26,39.4 Q26,37.4 28,37.6 Z"
RIGHT_PAGE = "M80,37.6 C75,33.2 65,32 56,36.3 L56,75.3 C65,73 75,72.8 80,75.6 Q82,76.3 82,74.2 L82,39.4 Q82,37.4 80,37.6 Z"



TEXT_LINES = ("M32,43 H48 M32,50 H48 M32,57 H48 M32,64 H48 "
              "M60,43 H76 M60,50 H76 M60,57 H76 M60,64 H76")


PAPER_EDGE = "M28,75.6 C33,72.8 43,73 52,75.3 M80,75.6 C75,72.8 65,73 56,75.3"


SPINE = "M54,37.5 V75.5"

FOLD_RECT = (50.0, 36.5, 8.0, 39.0)  


FLAVORS = {
    "modu": dict(slug="modu", name="墨读（品牌橙）", bg="#E8833A",
                 line="#C96B2B", spine="#9C4A12", fold=False,
                 drawable="app/src/modu/res/drawable/ic_launcher_foreground.xml"),
}

MONOCHROME = "app/src/main/res/drawable/ic_launcher_monochrome.xml"
PREVIEW = "docs/preview/app-icons.html"


def vector(flavor: dict) -> str:
    fold = ""
    if flavor["fold"]:
        x, y, w, h = FOLD_RECT
        fold = f'''
    <!-- 书脊折缝暗带：横向渐变，正中略深、两侧透明 -->
    <path android:pathData="M{x},{y} H{x + w} V{y + h} H{x} Z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="linear"
                android:startX="{x}"
                android:startY="0"
                android:endX="{x + w}"
                android:endY="0">
                <item android:offset="0" android:color="#00000000" />
                <item android:offset="0.5" android:color="#1F000000" />
                <item android:offset="1" android:color="#00000000" />
            </gradient>
        </aapt:attr>
    </path>
'''
    aapt_ns = '\n    xmlns:aapt="http://schemas.android.com/aapt"' if flavor["fold"] else ""
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!--
  由 testing/gen_app_icons.py 生成，请勿手改；改几何或配色请改脚本后重跑。

  {flavor["name"]}：白色摊开的书 + 书脊 + 每页四条文字线。
  书是"朝书口张开"的：外缘高、书脊矮（纸张在书脊处卷进书沟）。
  内容全部落在 22–86，处于 72dp 安全区（18–90）内。
-->
<vector xmlns:android="http://schemas.android.com/apk/res/android"{aapt_ns}
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">

    <path
        android:fillColor="#FFFFFF"
        android:pathData="{LEFT_PAGE}" />
    <path
        android:fillColor="#FFFFFF"
        android:pathData="{RIGHT_PAGE}" />
{fold}
    <path
        android:strokeColor="{flavor["line"]}"
        android:strokeWidth="1.8"
        android:strokeLineCap="round"
        android:pathData="{TEXT_LINES}" />

    <path
        android:strokeColor="#14000000"
        android:strokeWidth="1.2"
        android:strokeLineCap="round"
        android:pathData="{PAPER_EDGE}" />

    <path
        android:strokeColor="{flavor["spine"]}"
        android:strokeWidth="2.2"
        android:strokeLineCap="round"
        android:pathData="{SPINE}" />
</vector>
'''


def monochrome() -> str:
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!--
  由 testing/gen_app_icons.py 生成，请勿手改。

  单色图标（Android 13+ 主题图标）：系统只取 alpha 通道并整体染色，
  所以画的是书页剪影 —— 两片实心页，书脊处留出的间隙就是折缝。
-->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#000000"
        android:pathData="{LEFT_PAGE}" />
    <path
        android:fillColor="#000000"
        android:pathData="{RIGHT_PAGE}" />
</vector>
'''


def icon_svg(flavor: dict, mask_id: str, mask: str) -> str:
    fold = ""
    if flavor["fold"]:
        x, y, w, h = FOLD_RECT
        fold = f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="url(#foldG)"/>'
    return f'''<svg width="108" height="108" viewBox="0 0 108 108">
          <defs><clipPath id="{mask_id}">{mask}</clipPath></defs>
          <g clip-path="url(#{mask_id})">
            <rect width="108" height="108" fill="{flavor["bg"]}"/>
            <path d="{LEFT_PAGE}" fill="#fff"/>
            <path d="{RIGHT_PAGE}" fill="#fff"/>
            {fold}
            <path d="{TEXT_LINES}" stroke="{flavor["line"]}" stroke-width="1.8" stroke-linecap="round"/>
            <path d="{PAPER_EDGE}" stroke="#000" stroke-opacity="0.08" stroke-width="1.2"
                  fill="none" stroke-linecap="round"/>
            <path d="{SPINE}" stroke="{flavor["spine"]}" stroke-width="2.2" stroke-linecap="round"/>
          </g>
        </svg>'''


def preview() -> str:
    masks = [("圆形", 'circle cx="54" cy="54" r="54"'), ("方圆", 'rect x="0" y="0" width="108" height="108" rx="30"'),
             ("圆角方", 'rect x="0" y="0" width="108" height="108" rx="16"')]
    x, y, w, h = FOLD_RECT
    cards = []
    for key, f in FLAVORS.items():
        cells = []
        for i, (label, mk) in enumerate(masks):
            mk_id = f"{key}{i}"
            mk_tag = "<" + mk + "/>"
            cells.append(f'<div class="mask">{icon_svg(f, mk_id, mk_tag)}<span>{label}</span></div>')
        meta = f'底 {f["bg"]} · 书脊 {f["spine"]} · 文字线 {f["line"]} · ' + ("书脊带渐变暗影" if f["fold"] else "书脊无暗影")
        cards.append(f'''  <div class="card">
    <h2>{f["name"]}</h2>
    <div class="meta">{meta}</div>
    <div class="masks">
      {"".join(cells)}
    </div>
  </div>''')

    return f'''<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<title>墨读 启动图标</title>
<style>
  :root {{ --ink:#1f2328; --muted:#6b7280; --line:#e5e7eb; --bg:#f7f7f8; }}
  * {{ box-sizing:border-box; }}
  body {{ margin:0; padding:32px 24px 48px; background:var(--bg); color:var(--ink);
         font:15px/1.7 -apple-system,"Segoe UI","PingFang SC","Microsoft YaHei",sans-serif; }}
  h1 {{ font-size:20px; margin:0 0 6px; }}
  .sub {{ color:var(--muted); font-size:13px; margin-bottom:26px; max-width:760px; }}
  .row {{ display:flex; gap:28px; flex-wrap:wrap; }}
  .card {{ background:#fff; border:1px solid var(--line); border-radius:16px; padding:20px 22px 24px; }}
  .card h2 {{ font-size:15px; margin:0 0 2px; }}
  .meta {{ color:var(--muted); font-size:12px; margin-bottom:16px; }}
  .masks {{ display:flex; gap:18px; align-items:flex-end; }}
  .mask {{ text-align:center; }}
  .mask span {{ display:block; font-size:11px; color:var(--muted); margin-top:8px; }}
  .safe {{ margin-top:22px; padding-top:14px; border-top:1px dashed var(--line);
           font-size:12.5px; color:var(--muted); max-width:820px; line-height:1.85; }}
  .safe b {{ color:var(--ink); }}
  svg {{ display:block; }}
  .defs {{ position:absolute; width:0; height:0; overflow:hidden; }}
</style>
</head>
<body>

<h1>启动图标（自适应）</h1>
<div class="sub">
  108×108 设计稿，内容全在 22–86 之间。下面三种遮罩模拟桌面裁切。
  几何由 <code>testing/gen_app_icons.py</code> 生成 —— 预览与实际资源同源。
</div>

<svg class="defs" aria-hidden="true">
  <defs>
    <linearGradient id="foldG" x1="{x}" y1="0" x2="{x + w}" y2="0" gradientUnits="userSpaceOnUse">
      <stop offset="0" stop-color="#000" stop-opacity="0"/>
      <stop offset="0.5" stop-color="#000" stop-opacity="0.12"/>
      <stop offset="1" stop-color="#000" stop-opacity="0"/>
    </linearGradient>
  </defs>
</svg>

<div class="row">
{chr(10).join(cards)}
</div>

<div class="safe">
  <b>书页轮廓照 Bootstrap <code>book</code></b>：每页是圆角矩形（外角圆角）；
  顶边页中拱起、书脊处下凹成谷；底边页中拱起、两端（书脊/书口）略垂；
  两页之间留 4dp 缝 → 书脊。<br>
  （前一版是"两片叶子 + 16dp 宽渐变带"，被否；这一版把宽带收成 8dp 轻暗带。）<br>
  <b>安全区</b>：内容在 22–86，72dp 安全区（18–90）内留 4dp 余量。<br>
  <b>配色</b>：墨读用品牌橙 #E8833A 底 + 深橙文字线 #C96B2B / 书脊 #9C4A12，<b>不带</b>渐变暗带。
</div>

</body>
</html>
'''


def write(path: str, text: str) -> tuple[bool, str]:
    old = io.open(path, encoding="utf-8").read() if os.path.exists(path) else ""
    if old == text:
        return True, "未变化"
    io.open(path, "w", encoding="utf-8", newline="\n").write(text)
    return True, "已写入"


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true", help="只校验，不写入")
    args = ap.parse_args()

    targets = [(f["drawable"], vector(f)) for f in FLAVORS.values()]
    targets.append((MONOCHROME, monochrome()))
    targets.append((PREVIEW, preview()))

    problems = []
    for path, text in targets:
        old = io.open(path, encoding="utf-8").read() if os.path.exists(path) else ""
        if args.check:
            if old != text:
                problems.append(path)
            print(("一致   " if old == text else "不一致 ") + path)
        else:
            print(write(path, text)[1] + "  " + path)

    if args.check and problems:
        print(f"\n{len(problems)} 个文件与脚本不一致，请重跑生成")
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
