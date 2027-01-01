#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
从 408 真题试卷 PDF 中裁出每道题的图形（示意图 / 表格 / 结构图等），供 App 离线显示。

用法（在 QuizApp 目录下执行）：
    pip install pymupdf pillow
    python tools/extract_figures.py                     # 生成 assets/figures/*.webp + index.json
    python tools/extract_figures.py --sheet ../review   # 额外输出人工核对用的拼图

原理：
1. 用题号文本行（"12." / "12．"）把每页纵向切成 40 个题目区域（跨页题按页拆成多段）。
2. 在每页收集「非文字对象」：
   - 嵌入位图：page.get_image_info(xrefs=True)；
   - 矢量绘图：page.get_drawings()（过滤掉浅灰底色块——代码块的灰色底纹，裁出来会重复文字）。
3. 把互相靠近的绘图/位图聚成「图形簇」，按以下规则过滤：
   - 高度 < 8pt 的细横线簇 → 下划线/填空横线（408 试卷里大量存在），丢弃；
   - 簇里只有绘图且文字含代码符号（; { } // for( while( return …）→ 代码块（正文已含代码），丢弃；
   - 整个簇落在单行文字的纵向范围内且高 ≤ 30pt → 行内小图标（如 prev|data|next 结点图），丢弃；
   - 太大或太小的碎块丢弃；其余即视为图形。
4. 图形按 y 中心落在哪个题目区域归属该题；裁图前先做「擦边文字清理」：若某行正文的
   中心在图形簇 bbox 之外、只压到边线 4pt 以内，就把裁切边收到该行之外，避免图里带半行字。
5. 用 page.get_pixmap(clip=bbox, dpi=200) 渲染（矢量图放大依然清晰，位图也一并带上），
   转成 WebP 存到 app/src/main/assets/figures/{year}_{number}.webp，并写 index.json：
       { "202500": "figures/2025_00.webp" }  ← 键是题目 id（year * 100 + number）
6. 个别版式特殊的题在 tools/figure_overrides.json 里手动指定（当前有 10 条）：
       {
         "2016#1": {"page": 1, "bbox": [x0, y0, x1, y1]},  # 强制按此坐标裁图（PDF 坐标 pts）
         "2010#9": null                                    # 强制不裁图
       }
   已手动处理的版式：
   - 2010#8 / 2010#9、2022#7 / 2022#6：图在版面上靠近上一题/下一题，按 y 中心会归错题号，
     手动把图归给正确的题、并从原归属题去掉；
   - 2016#1、2016#28、2021#28、2021#37、2022#15：表格第一列/表头没有边框（开放表格），
     bbox 需向左/向上扩到文字列；
   - 2024#7：图注「题7 图」在图的下方，bbox 向下扩展到图注。

输出规模：2009–2025 共 77 张图（约 1.2 MB），与 questions.json 一起打进 APK。
"""
from __future__ import annotations

import argparse
import json
import math
import os
import re

import pymupdf
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC_DIR = "D:/xiaomi"
BANK_PATH = os.path.join(ROOT, "app", "src", "main", "assets", "questions.json")
OUT_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "figures")
INDEX_PATH = os.path.join(OUT_DIR, "index.json")
OVERRIDES_PATH = os.path.join(ROOT, "tools", "figure_overrides.json")

DPI = 200
PAD = 1.5  # 裁图四周留白（pt）
YEARS = list(range(2009, 2026))

QNUM_RE = re.compile(r"^\s*(\d{1,2})\s*[\.．、]")
CODE_RE = re.compile(
    r"[;{}]|//|for\s*\(|while\s*\(|if\s*\(|return|printf|cout|int\s+\w|void\s+\w|char\s+\w|"
    r"struct\s|unsigned|short\s+\w|#include|lvalue|lock\s*="
)

DEBUG = {"dropped": [], "trimmed": []}


# --------------------------------------------------------------------------- #
# 文本与题目区域
# --------------------------------------------------------------------------- #

def page_lines(page):
    """返回 [(bbox, text)]，按阅读顺序排序。"""
    out = []
    for block in page.get_text("dict")["blocks"]:
        if block.get("type") != 0:
            continue
        for line in block["lines"]:
            txt = "".join(span["text"] for span in line["spans"]).strip()
            if txt:
                out.append((pymupdf.Rect(line["bbox"]), txt))
    out.sort(key=lambda t: (round(t[0].y0, 1), t[0].x0))
    return out


def find_question_starts(doc):
    """按题号顺序找 1..40 题的起始行：[(number, page_idx, y_top, y_bottom)]。"""
    found, expect = [], 1
    for pno, page in enumerate(doc):
        for bbox, txt in page_lines(page):
            if "综合应用题" in txt:
                return found
            m = QNUM_RE.match(txt)
            if m and int(m.group(1)) == expect and expect <= 40:
                found.append((expect, pno, bbox.y0, bbox.y1))
                expect += 1
                if expect > 40:
                    return found
    return found


def question_regions(doc, starts):
    """{number: [(page_idx, y_from, y_to)]}；跨页题拆成多段，页眉页脚区域排除。"""
    page_h = doc[0].rect.height
    top, bottom = 38.0, page_h - 32.0
    regions = {}
    for i, (num, pno, y0, _) in enumerate(starts):
        if i + 1 < len(starts):
            _, pno2, ny0, _ = starts[i + 1]
        else:
            pno2, ny0 = pno, bottom
        segs = []
        if pno2 == pno:
            segs.append((pno, y0, ny0))
        else:
            segs.append((pno, y0, bottom))
            for p in range(pno + 1, pno2):
                segs.append((p, top, bottom))
            segs.append((pno2, top, ny0))
        regions[num] = segs
    return regions


# --------------------------------------------------------------------------- #
# 非文字对象与聚类
# --------------------------------------------------------------------------- #

def is_light_gray(fill):
    return (
        fill is not None
        and all(0.78 <= c <= 0.985 for c in fill)
        and max(fill) - min(fill) < 0.03
    )


def collect_page_objects(page):
    """[(kind, rect, meta)]；kind ∈ img / draw。过滤整页背景图和浅灰底纹。"""
    objs = []
    pw, ph = page.rect.width, page.rect.height
    for info in page.get_image_info(xrefs=True):
        r = pymupdf.Rect(info["bbox"]) & page.rect
        if r.is_empty:
            continue
        if r.width >= pw * 0.95 and r.height >= ph * 0.9:
            continue
        if r.width < 8 or r.height < 8:
            continue
        objs.append(("img", r, {"px_w": info.get("width"), "px_h": info.get("height")}))
    for d in page.get_drawings():
        r = pymupdf.Rect(d["rect"]) & page.rect
        if r.is_empty:
            continue
        if is_light_gray(d.get("fill")):
            continue  # 代码块的灰色底纹，不当作图形
        objs.append(("draw", r, {"items": len(d.get("items", []) or [])}))
    return objs


def cluster_objects(objs, margin=2.5):
    """把靠近/相交的对象聚成簇：[(union_rect, [obj, ...])]"""
    n = len(objs)
    parent = list(range(n))

    def find(x):
        while parent[x] != x:
            parent[x] = parent[parent[x]]
            x = parent[x]
        return x

    def union(a, b):
        ra, rb = find(a), find(b)
        if ra != rb:
            parent[rb] = ra

    grown = [o[1] + (-margin, -margin, margin, margin) for o in objs]
    for i in range(n):
        for j in range(i + 1, n):
            if grown[i].intersects(grown[j]):
                union(i, j)
    groups = {}
    for i in range(n):
        groups.setdefault(find(i), []).append(i)
    out = []
    for idxs in groups.values():
        rect = None
        for i in idxs:
            rect = objs[i][1] if rect is None else rect | objs[i][1]
        out.append((rect, [objs[i] for i in idxs]))
    return out


# --------------------------------------------------------------------------- #
# 分类：拿到一个簇，判断是图形还是噪声
# --------------------------------------------------------------------------- #

def classify_cluster(rect, items, page_lines_, content_width):
    """返回 (kind, info)；kind ∈ keep / thin / inline / code / small / tiny。"""
    imgs = [it for it in items if it[0] == "img"]
    draws = [it for it in items if it[0] == "draw"]
    w, h = rect.width, rect.height
    items_total = sum(it[2]["items"] for it in draws)

    inner_lines = [
        txt for b, txt in page_lines_
        if rect.contains(pymupdf.Point((b.x0 + b.x1) / 2, (b.y0 + b.y1) / 2))
    ]
    inner_text = " ".join(inner_lines)
    in_one_line = any(b.y0 - 1 <= rect.y0 and rect.y1 <= b.y1 + 1 for b, _ in page_lines_)

    if not imgs and h < 8:
        return "thin", {}
    if imgs and (w < 24 or h < 14):
        return "tiny", {}
    if not imgs and len(inner_lines) >= 1 and CODE_RE.search(inner_text):
        return "code", {"text": inner_text[:60]}
    if not imgs and len(inner_lines) >= 2 and _is_text_box(rect, page_lines_):
        return "textbox", {"text": inner_text[:60]}
    if not imgs and in_one_line and h <= 30:
        return "inline", {"text": inner_text[:40]}
    if not imgs and (w < 28 or h < 14 or (len(draws) < 2 and items_total < 3)):
        return "small", {}
    if not imgs and w >= 0.82 * content_width and h > 170:
        return "small", {}
    return "keep", {"imgs": len(imgs), "draws": len(draws)}



def _is_text_box(rect, page_lines_):
    """无绘图内容的“纯文字方框”（如 HTTP 报文示例框）：每行只有一个文本片段、左对齐。"""
    import math
    rows = {}
    for b, _ in page_lines_:
        mid = pymupdf.Point((b.x0 + b.x1) / 2, (b.y0 + b.y1) / 2)
        if not rect.contains(mid):
            continue
        key = round((b.y0 + b.y1) / 2 / 4)
        rows.setdefault(key, []).append(b)
    if len(rows) < 2:
        return False
    if any(len(v) > 1 for v in rows.values()):
        return False
    xs = [v[0].x0 for v in rows.values()]
    return max(xs) - min(xs) <= 15.0


# --------------------------------------------------------------------------- #
# 单年处理
# --------------------------------------------------------------------------- #

def content_width_of(doc):
    xs0, xs1 = [], []
    for page in doc:
        for b, _ in page_lines(page):
            xs0.append(b.x0)
            xs1.append(b.x1)
    return max(1.0, max(xs1) - min(xs0))


def detect_year(year, bank_by_key, overrides, debug=False):
    """返回 {number: {"page": pno, "bbox": Rect, "reason": str}}（同一题的多个簇取并集）。"""
    doc = pymupdf.open(os.path.join(SRC_DIR, f"{year}.pdf"))
    starts = find_question_starts(doc)
    regions = question_regions(doc, starts)
    content_w = content_width_of(doc)
    all_lines = [page_lines(page) for page in doc]

    # 每页图形簇
    page_clusters = []
    for pno, page in enumerate(doc):
        objs = collect_page_objects(page)
        page_clusters.append([(rect, items, pno) for rect, items in cluster_objects(objs)])

    # 每段区域的归属题号（按 y 中心）
    def owner_by_y(pno, cy):
        for num, segs in regions.items():
            for sp, ya, yb in segs:
                if sp == pno and ya - 1 <= cy <= yb + 1:
                    return num
        return None

    accepted = {}
    for pno, clusters in enumerate(page_clusters):
        for rect, items, _ in clusters:
            kind, info = classify_cluster(rect, items, all_lines[pno], content_w)
            if kind != "keep":
                DEBUG["dropped"].append((year, kind, tuple(round(v, 1) for v in rect), info))
                continue
            cy = (rect.y0 + rect.y1) / 2
            num = owner_by_y(pno, cy)
            if num is None:
                continue
            # 归属题不在题库中（如被剔除的纯图片选项题）→ 跳过
            if (year, num) not in bank_by_key:
                continue
            prev = accepted.get(num)
            if prev and prev["page"] == pno:
                prev["bbox"] |= rect
            elif prev:
                # 同一题跨页出现两个图簇：取面积大的那个
                if rect.width * rect.height > prev["bbox"].width * prev["bbox"].height:
                    accepted[num] = {"page": pno, "bbox": pymupdf.Rect(rect)}
            else:
                accepted[num] = {"page": pno, "bbox": pymupdf.Rect(rect)}

    # 手动覆盖
    for (y, num), spec in overrides.items():
        if y != year:
            continue
        if spec is None:
            accepted.pop(num, None)
        else:
            accepted[num] = {"page": spec["page"] - 1, "bbox": pymupdf.Rect(spec["bbox"])}

    # 留白 + 擦边文字清理 + 裁切到页面内
    override_nums = {n for (y, n), spec in overrides.items() if y == year and spec is not None}
    result = {}
    for num, info in accepted.items():
        pno = info["page"]
        raw = pymupdf.Rect(info["bbox"])
        rect = raw + (-PAD, -PAD, PAD, PAD)
        if num not in override_nums:
            rect = trim_against_text(rect, raw, all_lines[pno], year, num)
        rect &= doc[pno].rect
        result[num] = {"page": pno, "bbox": rect}
    doc.close()
    return result


def trim_against_text(rect, raw, lines, year, num):
    """裁掉与图框擦边的外部正文行（文字中心在原始簇 bbox 之外、只压到边线一点点）。

    图内的标签/表格文字中心落在 raw 内，不会被动；压入 raw 超过 4pt 的行也不动，避免切到图形。
    """
    for b, _txt in lines:
        if not rect.intersects(b):
            continue
        cx, cy = (b.x0 + b.x1) / 2, (b.y0 + b.y1) / 2
        if raw.contains(pymupdf.Point(cx, cy)):
            continue  # 图内文字（标签、表头等）
        depth = 4.0
        if cy < raw.y0 and b.y1 > raw.y0 - 1 and b.y1 - raw.y0 <= depth:
            new_top = max(rect.y0, b.y1 + 0.3)
            if new_top < raw.y1 - 8:
                rect = pymupdf.Rect(new_top, rect.y0, rect.x1, rect.y1) if False else pymupdf.Rect(rect.x0, new_top, rect.x1, rect.y1)
        elif cy > raw.y1 and b.y0 < raw.y1 + 1 and raw.y1 - b.y0 <= depth:
            new_bot = min(rect.y1, b.y0 - 0.3)
            if new_bot > raw.y0 + 8:
                rect = pymupdf.Rect(rect.x0, rect.y0, rect.x1, new_bot)
        elif cx < raw.x0 and b.x1 > raw.x0 - 1 and b.x1 - raw.x0 <= depth:
            new_left = max(rect.x0, b.x1 + 0.3)
            if new_left < raw.x1 - 8:
                rect = pymupdf.Rect(new_left, rect.y0, rect.x1, rect.y1)
        elif cx > raw.x1 and b.x0 < raw.x1 + 1 and raw.x1 - b.x0 <= depth:
            new_right = min(rect.x1, b.x0 - 0.3)
            if new_right > raw.x0 + 8:
                rect = pymupdf.Rect(rect.x0, rect.y0, new_right, rect.y1)
    return rect


# --------------------------------------------------------------------------- #
# 渲染 / 导出
# --------------------------------------------------------------------------- #

def render_webp(pdf_path, page_idx, bbox, out_path):
    doc = pymupdf.open(pdf_path)
    page = doc[page_idx]
    pix = page.get_pixmap(clip=bbox, dpi=DPI, alpha=False)
    img = Image.frombytes("RGB", (pix.width, pix.height), pix.samples)
    img.save(out_path, "WEBP", quality=85, method=6)
    doc.close()
    return pix.width, pix.height


def contact_sheets(entries, out_dir, cols=3, cell_w=340):
    """entries: [(label, path)] → out_dir/sheet_01.jpg ..."""
    os.makedirs(out_dir, exist_ok=True)
    if not entries:
        return []
    rows_per_sheet = 5
    per_sheet = cols * rows_per_sheet
    sheets = []
    for s in range(0, len(entries), per_sheet):
        chunk = entries[s:s + per_sheet]
        rows = math.ceil(len(chunk) / cols)
        cell_h = 260
        sheet = Image.new("RGB", (cols * (cell_w + 16) + 16, rows * (cell_h + 34) + 16), (238, 238, 242))
        draw = ImageDraw.Draw(sheet)
        for i, (label, path) in enumerate(chunk):
            r, c = divmod(i, cols)
            x = 16 + c * (cell_w + 16)
            y = 16 + r * (cell_h + 34)
            draw.rectangle([x, y, x + cell_w, y + cell_h], fill=(255, 255, 255), outline=(180, 180, 190))
            try:
                im = Image.open(path).convert("RGB")
                im.thumbnail((cell_w - 10, cell_h - 10), Image.LANCZOS)
                sheet.paste(im, (x + (cell_w - im.width) // 2, y + (cell_h - im.height) // 2))
            except Exception as e:  # noqa: BLE001
                draw.text((x + 8, y + 8), f"load error: {e}", fill=(200, 0, 0))
            draw.text((x + 4, y + cell_h + 6), label, fill=(30, 30, 30))
        out = os.path.join(out_dir, f"sheet_{s // per_sheet + 1:02d}.jpg")
        sheet.save(out, "JPEG", quality=88)
        sheets.append(out)
    return sheets


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--sheet", default="", help="输出核对拼图的目录（可选）")
    ap.add_argument("--years", default="", help="只处理指定年份，如 2010,2022（调试用）")
    args = ap.parse_args()

    bank = json.load(open(BANK_PATH, encoding="utf-8"))
    bank_by_key = {(q["year"], q["number"]): q for q in bank["questions"]}
    overrides = {}
    if os.path.exists(OVERRIDES_PATH):
        raw = json.load(open(OVERRIDES_PATH, encoding="utf-8"))
        for key, spec in raw.items():
            y, n = key.split("#")
            overrides[(int(y), int(n))] = spec

    years = [int(y) for y in args.years.split(",") if y] or YEARS
    os.makedirs(OUT_DIR, exist_ok=True)

    # 清掉旧产物，避免残留
    for f in os.listdir(OUT_DIR):
        if f.endswith(".webp"):
            os.remove(os.path.join(OUT_DIR, f))

    index, entries = {}, []
    for year in years:
        found = detect_year(year, bank_by_key, overrides, debug=True)
        for num in sorted(found):
            info = found[num]
            qid = year * 100 + num
            rel = f"figures/{year}_{num:02d}.webp"
            out_path = os.path.join(ROOT, "app", "src", "main", "assets", rel)
            w, h = render_webp(os.path.join(SRC_DIR, f"{year}.pdf"), info["page"], info["bbox"], out_path)
            index[str(qid)] = rel
            entries.append((f"{year}#{num}  {w}x{h}  {os.path.getsize(out_path)//1024}KB", out_path))
        print(f"{year}: {len(found)} 张", flush=True)

    with open(INDEX_PATH, "w", encoding="utf-8") as fp:
        json.dump(dict(sorted(index.items())), fp, ensure_ascii=False, indent=1)

    total_kb = sum(os.path.getsize(os.path.join(ROOT, "app", "src", "main", "assets", v)) for v in index.values()) // 1024
    print(f"\n合计 {len(index)} 张图，{total_kb} KB；索引写入 {os.path.relpath(INDEX_PATH, ROOT)}")

    print("\n[代码块/行内/细线等被丢弃的簇统计]")
    from collections import Counter
    print("  ", dict(Counter(k for _, k, _, _ in DEBUG["dropped"])))

    if args.sheet:
        sheets = contact_sheets(entries, args.sheet)
        print("\n[核对拼图]")
        for s in sheets:
            print("  ", s)


if __name__ == "__main__":
    main()
