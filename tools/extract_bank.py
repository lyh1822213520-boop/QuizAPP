# -*- coding: utf-8 -*-
"""
从 D:/xiaomi 下的 17 套 408 真题 PDF（2009–2025）中抽取 40 道单项选择题，
与人工核对过的答案表合并，生成 Android 端的 assets/questions.json。

用法（需要 pymupdf，若 Pillow 可用会顺带读取图形索引位置）：
    pip install pymupdf
    python tools/extract_bank.py

输出：
    app/src/main/assets/questions.json

题干采用「轻量排版文本」保存（App 端由 StemText 渲染）：
    - 普通段落之间用空行分隔；列表每一项独占一行；
    - 程序代码放在 ``` 围栏之间，保留换行与 4 空格缩进；
    - 同行并排的两栏代码（如 P0/P1 伪代码）拆成先后两个代码块；
    - 结点结构小框写成行内代码：`prev | data | next`；
    - 图形 / 表格题的原表格文字从题干中移除，在对应位置放 {{figure}} 占位符；
    - 填空横线统一写成 ______。
"""
import json
import os
import re
import sys
from collections import Counter, defaultdict

import pymupdf

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PDF_DIR = os.environ.get("XIAOMI_PDF_DIR", "D:/xiaomi")
KEYS_PATH = os.path.join(ROOT, "tools", "answer_keys.json")
OUT_PATH = os.path.join(ROOT, "app", "src", "main", "assets", "questions.json")
OVERRIDES_PATH = os.path.join(ROOT, "tools", "figure_overrides.json")

YEARS = list(range(2009, 2026))

FIGURE_TOKEN = "{{figure}}"

# 408 试卷结构：单选 1–40 按题号固定归属四门科目
SUBJECT_RANGES = [
    (1, 11, "数据结构"),
    (12, 22, "计算机组成原理"),
    (23, 32, "操作系统"),
    (33, 40, "计算机网络"),
]


def subject_of(number: int) -> str:
    for lo, hi, name in SUBJECT_RANGES:
        if lo <= number <= hi:
            return name
    raise ValueError(number)


# ===========================================================================
# 旧流程：按纯文本抽题 + 解析 A/B/C/D 选项
# （选项文本保持与原版一致；新的排版只作用于题干）
# ===========================================================================

def read_lines(year: int):
    doc = pymupdf.open(os.path.join(PDF_DIR, f"{year}.pdf"))
    lines = []
    for page in doc:
        for raw in page.get_text("text").splitlines():
            s = raw.strip()
            if s:
                lines.append(s)
    return lines


def is_page_furniture(s: str) -> bool:
    """页眉页脚：'…试题 第 1 页（共 12 页）' 之类。"""
    if re.search(r"第\s*\d+\s*页", s) and "共" in s:
        return True
    if re.match(r"^20\d{2}\s*年全国硕士研究生", s) and "第" in s and "页" in s:
        return True
    return False


def split_questions(year: int):
    lines = [l for l in read_lines(year) if not is_page_furniture(l)]
    text = "\n".join(lines)
    text = re.split(r"二\s*[、．.]\s*综合应用题", text)[0]
    parts = re.split(r"一\s*[、．.]\s*单项选择题[^\n]*", text, maxsplit=1)
    body = parts[1] if len(parts) > 1 else text

    cands = [(int(m.group(1)), m.start(), m.end()) for m in re.finditer(r"(?m)^\s*(\d{1,2})\s*[\.．、]\s*", body)]
    picked, expect = [], 1
    for n, st, en in cands:
        if n == expect:
            picked.append((n, st, en))
            expect += 1

    blocks = []
    for i, (n, st, en) in enumerate(picked):
        end = picked[i + 1][1] if i + 1 < len(picked) else len(body)
        blocks.append((n, body[en:end].strip()))
    return blocks


CJK = r"\u4e00-\u9fff"
EMPHASIS_DOT = re.compile(r"(?<=[" + CJK + r"])[．·](?=[" + CJK + r"])")   # PDF 着重号（字符下的点）被抽成字符
EMPHASIS_RUN = re.compile(r"(?<=[" + CJK + r"])[．·]+(?=[" + CJK + r"])")   # 着重号可能连成 “．．” 落在词尾
EMPHASIS_BEFORE_ALNUM = re.compile(r"(?<=[" + CJK + r"])[．·]+(?=[0-9A-Za-z])")
PURE_DOTS = re.compile(r"^[．.·…\s]+$")
SUPERSCRIPT = re.compile(r"^\d{1,3}$")


def clean_lines(block: str):
    out = []
    for ln in block.split("\n"):
        s = ln.replace("\u3000", " ").strip()
        if not s or PURE_DOTS.match(s):
            continue
        s = EMPHASIS_DOT.sub("", s)
        out.append(s)

    # PDF 里上标（如 O(n²) 的 2、2^15 的 15）会被拆成独立一行纯数字：尝试还原成 ^数字
    merged = []
    for s in out:
        if SUPERSCRIPT.match(s) and merged and re.search(r"[A-Za-z0-9)]$", merged[-1]):
            merged[-1] = merged[-1] + "^" + s
        else:
            merged.append(s)
    return merged


def smart_join(lines):
    res = ""
    for s in lines:
        if not res:
            res = s
            continue
        a, b = res[-1], s[0]
        if re.match(r"[A-Za-z0-9]", a) and re.match(r"[A-Za-z0-9]", b):
            res += " " + s
        elif a in ",.;:)]" and re.match(r"[A-Za-z0-9]", b):
            res += " " + s
        else:
            res += s
    res = EMPHASIS_RUN.sub("", res)
    res = EMPHASIS_BEFORE_ALNUM.sub("", res)
    res = re.sub(r"[ \t]{2,}", " ", res)
    return res.strip()


OPT_MARK = re.compile(r"(?<![A-Za-z0-9])([A-D])\s*[\.．、]\s*")
LINE_OPT = re.compile(r"(?m)^\s*([A-D])\s*[\.．、]\s*")


def find_markers(raw: str):
    """定位 A/B/C/D 四个选项标记。

    题干里常出现“A、B、C 三类资源”这类字符，不能直接在整段文本上找标记；
    先要求存在行首的 A. 标记作为选项区起点，再在选项区内按顺序找 A→B→C→D
    （兼容两个选项被排在同一行的情况）。
    """
    a = next((m for m in LINE_OPT.finditer(raw) if m.group(1) == "A"), None)
    if a is None:
        return None
    region_start = a.start()
    sub = raw[region_start:]
    ms = list(OPT_MARK.finditer(sub))
    picked, pos = [], 0
    for letter in "ABCD":
        cand = next((m for m in ms if m.group(1) == letter and m.start() >= pos), None)
        if cand is None:
            return None
        picked.append(cand)
        pos = cand.end()
    return region_start, picked


def parse_options(raw: str):
    """返回选项列表；若选项是图片则返回 None"""
    found = find_markers(raw)
    if not found:
        return None
    region_start, markers = found
    options = []
    for i, m in enumerate(markers):
        end = markers[i + 1].start() if i + 1 < len(markers) else len(raw) - region_start
        body = raw[region_start + m.end():region_start + end].strip()
        options.append(smart_join(clean_lines(body)))
    return options


# ===========================================================================
# 新流程：按版式重建题干（保留代码换行 / 缩进、列表分行、上下标、表格位置）
# ===========================================================================

SCRIPT_SCALE = 0.8        # 字号小于主字号的 80% 视为上标 / 下标
ROW_OVERLAP = 0.5         # 纵向重叠超过较矮片段的 50% 视为同一行


def detect_mono_fonts(doc):
    """找出每份 PDF 里等宽（代码）字体的子集名。

    这些 PDF 用的是子集化字体（CIDFont+F1…），名字不含 Courier 等信息；
    但等宽字体每个 ASCII 字符的步进宽都等于字号 × 0.6，正文比例字体则各不相同。
    """
    widths = defaultdict(Counter)
    for pno in range(doc.page_count):
        data = doc[pno].get_text("rawdict")
        for b in data["blocks"]:
            if b.get("type") != 0:
                continue
            for line in b["lines"]:
                for span in line["spans"]:
                    size = span.get("size") or 0
                    for ch in span.get("chars", []):
                        c = ch["c"]
                        if not re.match(r"[A-Za-z0-9;=(){}\[\]<>+\-*/&|!]", c) or not size:
                            continue
                        w = round((ch["bbox"][2] - ch["bbox"][0]) / size, 2)
                        widths[span["font"]][w] += 1
    mono = set()
    for font, cnt in widths.items():
        total = sum(cnt.values())
        top, n = cnt.most_common(1)[0]
        if total >= 8 and n / total > 0.9 and 0.56 <= top <= 0.64:
            mono.add(font)
    return mono


def page_fragments(page, mono):
    """把一页拆成文本片段：每片段是同一行里连续的一段文字（含坐标、字号、字体）。"""
    frags = []
    for block in page.get_text("dict")["blocks"]:
        if block.get("type") != 0:
            continue
        for line in block["lines"]:
            spans = []
            for s in line["spans"]:
                if not s["text"]:
                    continue
                spans.append((s["text"], float(s["size"]), tuple(s["bbox"]), s["font"]))
            if not spans:
                continue
            text = "".join(s[0] for s in spans).strip()
            if not text:
                continue
            box = line["bbox"]
            is_code = any(s[3] in mono and s[0].strip() for s in spans)
            frags.append({
                "x0": box[0], "y0": box[1], "x1": box[2], "y1": box[3],
                "text": text,
                "spans": spans,
                "code": is_code,
                "size": max(s[1] for s in spans if s[0].strip()),
            })
    return frags


def build_row_text(frags):
    """把同一行内的片段按 x 排序拼接，并把小字号片段还原成 ^ / _ 上下标。"""
    frags = sorted(frags, key=lambda f: f["x0"])
    main_size = max(f["size"] for f in frags)
    main_bottoms = sorted(f["y1"] for f in frags if f["size"] >= main_size * 0.95)
    main_y1 = main_bottoms[len(main_bottoms) // 2] if main_bottoms else max(f["y1"] for f in frags)

    out = ""
    prev_script = None
    for f in frags:
        seg = ""
        for text, size, bb, _font in f["spans"]:
            if not text:
                continue
            if text.strip() and size < main_size * SCRIPT_SCALE:
                kind = "sup" if bb[3] <= main_y1 - 1.0 else "sub"
                # 上标写成 ^（2^10、O(n^2) 等）；下标直接连写（P0、P1），不写 _ 
                seg += ("^" + text.strip()) if kind == "sup" else text.strip()
            else:
                seg += text
        seg = seg.strip()
        if not seg:
            continue
        if not out:
            out = seg
        elif seg[0] == "^":
            out += seg
        elif prev_script:
            out += (" " if re.match(r"[A-Za-z0-9(]", seg[0]) else "") + seg
        else:
            out += " " + seg
        # 该片段最后一个非空 span 是否上下标
        last_script = False
        for text, size, bb, _font in reversed(f["spans"]):
            if not text.strip():
                continue
            last_script = size < main_size * SCRIPT_SCALE
            break
        prev_script = last_script
    return out.strip()


def rows_of_page(page, mono):
    frags = page_fragments(page, mono)
    frags.sort(key=lambda f: (f["y0"], f["x0"]))
    rows = []
    for f in frags:
        placed = None
        for r in rows:
            ov = min(r["y1"], f["y1"]) - max(r["y0"], f["y0"])
            h = min(r["y1"] - r["y0"], f["y1"] - f["y0"])
            if h > 0 and ov / h >= ROW_OVERLAP:
                placed = r
                break
        if placed is None:
            rows.append({"y0": f["y0"], "y1": f["y1"], "frags": [f]})
        else:
            placed["frags"].append(f)
            placed["y0"] = min(placed["y0"], f["y0"])
            placed["y1"] = max(placed["y1"], f["y1"])
    rows.sort(key=lambda r: (r["y0"], min(f["x0"] for f in r["frags"])))
    out = []
    for r in rows:
        frags_sorted = sorted(r["frags"], key=lambda f: f["x0"])
        text = build_row_text(frags_sorted)
        if not text:
            continue
        out.append({
            "y0": r["y0"], "y1": r["y1"],
            "x0": frags_sorted[0]["x0"],
            "frags": frags_sorted,
            "text": text,
            "code": any(f["code"] for f in frags_sorted),
        })
    return out


def extract_layout_rows(year):
    doc = pymupdf.open(os.path.join(PDF_DIR, f"{year}.pdf"))
    mono = detect_mono_fonts(doc)
    rows = []
    for pno, page in enumerate(doc):
        for r in rows_of_page(page, mono):
            if is_page_furniture(r["text"]):
                continue
            r["page"] = pno
            rows.append(r)
    cut = next((i for i, r in enumerate(rows) if "综合应用题" in r["text"]), len(rows))
    return rows[:cut]


def split_layout_blocks(rows):
    """按题号行把版式行切成 40 道题。"""
    picked, expect = [], 1
    for i, r in enumerate(rows):
        m = re.match(r"^\s*(\d{1,2})\s*[\.．、]", r["text"])
        if m and int(m.group(1)) == expect and expect <= 40:
            picked.append((expect, i))
            expect += 1
    blocks = {}
    for k, (n, i) in enumerate(picked):
        end = picked[k + 1][1] if k + 1 < len(picked) else len(rows)
        blocks[n] = rows[i:end]
    return blocks


# ---------- 题干格式化规则 ----------

# 行首的列表标记：罗马数字 I. / 圆圈数字 ① / 括号数字 （1）
ROMAN_RE = re.compile(r"(?<![A-Za-z0-9])((?:VIII|VII|IX|VI|IV|III|II|I|V|X))\s*[\.．、]\s*")
CIRCLED_RE = re.compile(r"[①-⑳]\s*")
PAREN_RE = re.compile(r"(?:^|(?<=\s))([（(]\s*\d{1,2}\s*[）)]\s*)")
# 指令编号 I1： / I1:
INSTR_RE = re.compile(r"(?<![A-Za-z0-9])(I\d+)\s*[：:]\s*")

NODE_FIELDS = {"prev", "data", "next", "llink", "rlink", "lchild", "rchild", "info", "parent"}
NODE_FIELD = r"(?:prev|data|next|llink|rlink|lchild|rchild|info|parent)"
NODE_RE = re.compile(
    r"(结点结构为[：:]?\s*)(" + NODE_FIELD + r"(?:\s+" + NODE_FIELD + r"){1,3})(?=[\s，,。；;：:]|$)"
)
LABELED_RE = re.compile(r"^[A-Za-z]{1,4}\d*\s*[：:]")


EMPHASIS_JOINED = re.compile(r"(?<=[" + CJK + r"])\s*[．·]+\s*(?=[" + CJK + r"A-Za-z0-9])")


def strip_emphasis(t: str) -> str:
    """去掉 PDF 着重号抽出来的 "．/·"（可能成串、带空格，或落在换行处）。"""
    t = EMPHASIS_JOINED.sub("", t)
    t = EMPHASIS_DOT.sub("", t)
    t = EMPHASIS_RUN.sub("", t)
    t = EMPHASIS_BEFORE_ALNUM.sub("", t)
    return t


def clean_prose(t: str) -> str:
    """清理一行正文：着重号、填空横线、多余空格。"""
    t = t.replace("\u3000", " ")
    t = strip_emphasis(t)
    # 连续的宽松空格（原卷的填空横线）→ 统一为 ______；原有的下划线也统一成 6 个
    t = re.sub(r"[ \t]{2,}(?=。)", "______", t)
    t = re.sub(r"[_＿]{2,}", "______", t)
    t = re.sub(r"[ \t]{2,}", " ", t)
    t = re.sub(r"\s+([，。；：、）])", r"\1", t)
    return t.strip()


def inline_node_structure(t: str) -> str:
    """结点结构小框（prev | data | next）→ 行内代码，统一用 | 分隔字段。"""
    def repl(m):
        fields = [w for w in m.group(2).split() if w]
        if len(fields) < 2 or any(f not in NODE_FIELDS for f in fields):
            return m.group(0)
        return m.group(1) + "`" + " | ".join(fields) + "`"

    return NODE_RE.sub(repl, t)


def join_prose(lines):
    """把同一段落里换行的行拼成一段（中文直接相连，英文/数字之间补空格）。"""
    res = ""
    for s in lines:
        if not res:
            res = s
            continue
        a, b = res[-1], s[0]
        if re.match(r"[A-Za-z0-9]", a) and re.match(r"[A-Za-z0-9]", b):
            res += " " + s
        elif a in ",.;:)]" and re.match(r"[A-Za-z0-9]", b):
            res += " " + s
        else:
            res += s
    return strip_emphasis(res).strip()


def is_code_row(row) -> bool:
    """是否是代码行。

    优先看等宽字体；2010#27 的前三行变量定义、2018#25 的机器指令等用的是正文字体，
    再用内容特征兜底（含代码符号、短、中文极少）。
    """
    if row["code"]:
        return True
    t = row["text"].strip()
    if not t or len(t) > 160:
        return False
    if INSTR_RE.match(t) or list_kind(t):
        return False
    cjk = len(re.findall(r"[\u4e00-\u9fff]", t))
    if t.endswith(("。", "？", "！")) and cjk >= 4:
        return False
    # 变量定义 / 语句：含 ; = { } 等且中文很少
    if re.search(r"[;{}=]", t) and not re.search(r"[。！？]", t) and cjk <= 6:
        letters = len(re.findall(r"[A-Za-z]", t))
        if letters >= 2 or t.count(";") >= 1:
            return True
    # 行注释 / 强关键字开头
    if "//" in t and cjk <= 4 and len(t) < 80:
        return True
    if re.match(r"^(?:for|while|if|else|return|int|char|short|unsigned|struct|void|float|double|boolean|do)\b", t) and cjk <= 2:
        return True
    return False


def list_kind(t: str):
    """行首若是列表标记，返回 (kind, 首个匹配)。"""
    t = t.lstrip()
    m = ROMAN_RE.match(t)
    if m:
        return "roman"
    m = CIRCLED_RE.match(t)
    if m:
        return "circled"
    m = PAREN_RE.match(t)
    if m:
        return "paren"
    return None


def split_list_items(t: str, kind: str):
    """一行里可能并排多个列表项（如两栏排版），按标记切开。"""
    if kind == "roman":
        ms = list(ROMAN_RE.finditer(t))
    elif kind == "circled":
        ms = list(CIRCLED_RE.finditer(t))
    else:
        ms = list(PAREN_RE.finditer(t))
    if not ms or ms[0].start() != 0:
        return [re.sub(r"[ \t]{2,}", " ", t).strip()]
    items = []
    for i, m in enumerate(ms):
        end = ms[i + 1].start() if i + 1 < len(ms) else len(t)
        body = re.sub(r"[ \t]{2,}", " ", t[m.start():end]).strip()
        if kind == "roman":
            # 统一罗马数字标记后的空格：I. xxx / IV. xxx
            body = re.sub(r"^([IVX]+)\s*[\.．、]\s*", r"\1. ", body)
        if body:
            items.append(body)
    return items


def split_instruction_items(t: str):
    ms = list(INSTR_RE.finditer(t))
    if not ms:
        return [t.strip()]
    items = []
    for i, m in enumerate(ms):
        end = ms[i + 1].start() if i + 1 < len(ms) else len(t)
        body = t[m.start():end].strip()
        if body:
            items.append(body)
    return items


def split_labeled_row(row):
    """行内并排的多个「P1：… P2：…」段落 → 各自一行。"""
    frags = row["frags"]
    if len(frags) < 2:
        return None
    frags = sorted(frags, key=lambda f: f["x0"])
    if not all(LABELED_RE.match(f["text"].strip()) for f in frags):
        return None
    if any(frags[i + 1]["x0"] - frags[i]["x1"] < 30 for i in range(len(frags) - 1)):
        return None
    return [f["text"].strip() for f in frags]


CTRL_HEADER_RE = re.compile(r"^(?:else\s+)?(?:if|for|while|switch)\s*\(")


def is_code_header(s: str) -> bool:
    """这一行是否是「后面跟循环体/语句」的头部：for (...) / while (...) / if (...) / 函数签名。"""
    if not s or s.startswith(("//", "/*", "#")):
        return False
    if "{" in s:
        return False
    m = CTRL_HEADER_RE.match(s)
    if m:
        depth = 0
        for k in range(s.index("("), len(s)):
            if s[k] == "(":
                depth += 1
            elif s[k] == ")":
                depth -= 1
                if depth == 0:
                    return s[k + 1:].strip() == ""
        return False
    # 函数签名（int func(int n)）
    if re.match(r"^(?:return|else|do|case|goto|throw|delete|new)\b", s):
        return False
    if re.fullmatch(r"[A-Za-z_][\w\s\*]*\([^;{}]*\)\s*(?://.*)?", s):
        return True
    return False


def expand_code_lines(lines):
    """把「{ 语句; }」这类压在一行的花括号展开成多行，便于按块缩进。"""
    out = []
    for raw in lines:
        s = raw.strip()
        m = re.fullmatch(r"\{\s*([^{}]+?)\s*\}", s)
        if m and m.group(1).strip():
            out += ["{", m.group(1).strip(), "}"]
            continue
        m = re.fullmatch(r"\{\s+([^{}]+)", s)
        if m and m.group(1).strip():
            out += ["{", m.group(1).strip()]
            continue
        out.append(s)
    return out


def reindent_code(lines):
    """按花括号深度和 for/while/if 头部重新缩进（每级 4 空格），得到程序员习惯的代码排版。"""
    lines = expand_code_lines(lines)
    out = []
    depth = 0
    pending = 0
    for idx, raw in enumerate(lines):
        s = raw.strip()
        if not s:
            continue
        leading_close = 1 if s.startswith("}") else 0
        level = max(0, depth - leading_close) + pending
        out.append("    " * level + s)

        code_part = s.split("//", 1)[0]
        opens = code_part.count("{")
        closes = code_part.count("}")
        depth = max(0, depth + opens - closes)

        nxt = next((x.strip() for x in lines[idx + 1:] if x.strip()), "")
        if is_code_header(s):
            # 头部下一行如果是 { 则交给花括号计数，否则把后续语句缩进一级
            if not nxt.startswith("{"):
                pending += 1
        elif not s.startswith(("//", "/*")) and not s.endswith((",", "(", "&&", "||")):
            pending = 0
    return out


def assemble_code_column(rows_frags):
    """一栏代码：先把同一行可能被拆开的片段拼起来，再重排缩进。"""
    lines = []
    for rf in rows_frags:
        if not rf:
            continue
        lines.append(" ".join(t for _, t in rf).strip())
    return "\n".join(reindent_code(lines))


def build_code_blocks(code_rows):
    """把连续代码行整理成若干代码块（支持原卷左右两栏并排的代码）。"""
    rows_frags = []
    for r in code_rows:
        main = []  # [(x0, x1, text)]
        for f in sorted(r["frags"], key=lambda f: f["x0"]):
            txt = f["text"].strip()
            if not txt:
                continue
            # 行尾注释（单独成片段）紧跟在同一行代码后面 → 拼成一行；
            # 相距很远时（如左右两栏各自的 // 注释）保持独立，按栏拆分
            if (txt.startswith("//") or txt.startswith("/*")) and main and f["x0"] - main[-1][1] <= 60:
                main[-1] = (main[-1][0], main[-1][1], main[-1][2] + " " + txt)
            else:
                main.append((f["x0"], f["x1"], txt))
        rows_frags.append([(x0, txt) for x0, _x1, txt in main])

    # 按片段 x0 的间隙识别栏：间隙 > 70pt 认为另起一栏
    xs = sorted({round(x, 1) for rf in rows_frags for x, _ in rf})
    col_ranges = []
    for x in xs:
        if not col_ranges or x - col_ranges[-1][-1] > 70:
            col_ranges.append([x])
        else:
            col_ranges[-1].append(x)
    if len(col_ranges) <= 1:
        return [assemble_code_column(rows_frags)]

    blocks = []
    for col in col_ranges:
        lo, hi = col[0] - 1.0, col[-1] + 1.0
        col_rows = []
        for rf in rows_frags:
            part = [(x, t) for x, t in rf if lo <= x <= hi]
            if part:
                col_rows.append(part)
        text = assemble_code_column(col_rows)
        if text.strip():
            blocks.append(text)
    return blocks


def format_matrix_stem(rows):
    """2013#7：邻接矩阵 A 原卷是 4×4 数字矩阵，这里排成等宽矩阵块。"""
    intro = ""
    matrix = []
    for r in rows:
        t = r["text"].strip()
        if re.match(r"^\d{1,2}\s*[\.．、]", t):
            t = re.sub(r"^\d{1,2}\s*[\.．、]\s*", "", t, count=1)
        if "A=" in t.replace(" ", ""):
            before, after = t.split("A=", 1)
            intro += before
            digits = re.findall(r"[0-9]", after)
            if digits:
                matrix.append(digits)
            continue
        if re.fullmatch(r"[0-9\s]+", t):
            matrix.append(t.split())
            continue
        intro += t
    prose = clean_prose(intro)
    lines = []
    for i, row in enumerate(matrix):
        prefix = "A = [" if i == 0 else "    ["
        lines.append(prefix + " " + "  ".join(row) + " ]")
    return prose + "\n\n```\n" + "\n".join(lines) + "\n```"


def format_stem(year, num, block_rows, fig):
    """把一道题的版式行格式化成带轻量标记的题干文本。"""
    if year == 2013 and num == 7:
        stem_rows = []
        for r in block_rows:
            if re.match(r"^\s*A\s*[\.．、]", r["text"]) and r["x0"] < 110:
                break
            stem_rows.append(r)
        return format_matrix_stem(stem_rows)

    # 1) 截到选项区（A. 行）之前
    stem_rows = []
    for r in block_rows:
        if re.match(r"^\s*A\s*[\.．、]", r["text"]) and r["x0"] < 110:
            break
        stem_rows.append(r)
    if not stem_rows:
        return ""

    # 去掉题号前缀
    stem_rows = [dict(r) for r in stem_rows]
    stem_rows[0]["text"] = re.sub(r"^\s*\d{1,2}\s*[\.．、]\s*", "", stem_rows[0]["text"], count=1)

    # 2) 图形题：去掉落在图框里的表格 / 图内文字，记住占位符插入位置
    insert_pos = None
    if fig:
        fp, fr = fig["page"], fig["bbox"]
        kept = []
        for r in stem_rows:
            inside = False
            if r["page"] == fp:
                inside = True
                for f in r["frags"]:
                    cx = (f["x0"] + f["x1"]) / 2
                    cy = (f["y0"] + f["y1"]) / 2
                    if not (fr.x0 - 5 <= cx <= fr.x1 + 5 and fr.y0 - 5 <= cy <= fr.y1 + 5):
                        inside = False
                        break
            if not inside:
                kept.append(r)
        stem_rows = kept
        insert_pos = len(stem_rows)
        for i, r in enumerate(stem_rows):
            if r["page"] > fp or (r["page"] == fp and r["y0"] > fr.y1 - 2):
                insert_pos = i
                break

    # 3) 逐行分类：代码 / 指令序列 / 列表 / 正文
    n = len(stem_rows)
    flags = [is_code_row(r) for r in stem_rows]
    instr_flags = [not flags[i] and bool(INSTR_RE.match(stem_rows[i]["text"].strip())) for i in range(n)]

    # 代码邻域平滑：紧邻代码行的「纯 ASCII 短行」也算代码（如 thread1 / thread2 表头、inc R1）
    changed = True
    while changed:
        changed = False
        for i in range(n):
            if flags[i] or instr_flags[i]:
                continue
            t = stem_rows[i]["text"].strip()
            if not t or len(t) > 60 or not re.fullmatch(r"[\x20-\x7e]+", t):
                continue
            if re.match(r"^(?:A|B|C|D)\s*[\.．、]", t) or list_kind(t):
                continue
            if (i > 0 and flags[i - 1]) or (i + 1 < n and flags[i + 1]):
                flags[i] = True
                changed = True

    # 4) 组装块（同时记录块起点行号，便于插入图形占位符）
    blocks = []          # (kind, payload, row_start)
    para = []
    para_start = [0]

    def flush_para():
        if para:
            blocks.append(("p", join_prose(para), para_start[0]))
            para.clear()

    fig_pending = bool(fig)
    fig_pos = insert_pos if fig else None

    i = 0
    while i < n:
        if fig_pending and fig_pos == i:
            flush_para()
            blocks.append(("figure", None, i))
            fig_pending = False
        r = stem_rows[i]
        t = r["text"].strip()
        if flags[i]:
            j = i
            while j < n and flags[j]:
                j += 1
            flush_para()
            blocks.append(("code", build_code_blocks(stem_rows[i:j]), i))
            i = j
            continue
        if instr_flags[i]:
            j = i
            items = []
            while j < n and instr_flags[j]:
                items.extend(split_instruction_items(clean_prose(stem_rows[j]["text"])))
                j += 1
            flush_para()
            blocks.append(("code", ["\n".join(items)], i))
            i = j
            continue
        kind = list_kind(t)
        if kind:
            j = i
            items = []
            while j < n and not flags[j] and not instr_flags[j] and list_kind(stem_rows[j]["text"].strip()) == kind:
                items.extend(split_list_items(clean_prose(stem_rows[j]["text"]), kind))
                j += 1
            flush_para()
            blocks.append(("list", items, i))
            i = j
            continue
        labeled = split_labeled_row(r)
        if labeled:
            flush_para()
            blocks.append(("lines", [clean_prose(x) for x in labeled], i))
            i += 1
            continue
        if not para:
            para_start[0] = i
        line = inline_node_structure(clean_prose(t))
        para.append(line)
        i += 1
    flush_para()
    if fig_pending:
        blocks.append(("figure", None, len(stem_rows)))

    # 6) 渲染成轻量排版文本
    parts = []
    for kind, payload, _start in blocks:
        if kind == "p":
            parts.append(payload)
        elif kind in ("list", "lines"):
            parts.append("\n".join(payload))
        elif kind == "code":
            for code_text in payload:
                parts.append("```\n" + code_text + "\n```")
        elif kind == "figure":
            parts.append(FIGURE_TOKEN)
    return "\n\n".join(p for p in parts if p)


# ===========================================================================
# 主流程
# ===========================================================================

def load_overrides():
    if not os.path.exists(OVERRIDES_PATH):
        return {}
    raw = json.load(open(OVERRIDES_PATH, encoding="utf-8"))
    out = {}
    for k, v in raw.items():
        y, n = k.split("#")
        out[(int(y), int(n))] = v
    return out


def figure_layout(year, kept_keys, overrides):
    """返回 {题号: {"page": pno, "bbox": Rect}}，与裁图脚本使用同一套判定和 overrides。"""
    try:
        import extract_figures
    except Exception as e:  # Pillow 缺失等
        print("[警告] 无法导入 extract_figures，图形题不会移除表格文字:", e)
        return {}
    try:
        found = extract_figures.detect_year(year, kept_keys, overrides, debug=False)
        return found
    except Exception as e:
        print("[警告] 图形位置检测失败:", year, e)
        return {}


def main():
    keys = json.load(open(KEYS_PATH, encoding="utf-8"))
    bank, dropped = [], []
    layout_blocks = {}

    for year in YEARS:
        key = keys[str(year)]
        blocks = dict(split_questions(year))
        if len(blocks) != 40 or any(len(k) != 40 for k in [key]):
            print(f"[错误] {year}: 解析到 {len(blocks)} 题，答案长度 {len(key)}")
            sys.exit(1)
        for n in range(1, 41):
            raw = blocks[n]
            options = parse_options(raw)
            if options is None:
                dropped.append((year, n, raw.replace("\n", " ")[:60]))
                continue
            answer = "ABCD".index(key[n - 1])
            bank.append({
                "year": year,
                "number": n,
                "subject": subject_of(n),
                "stem": "",
                "options": options,
                "answer": answer,
                "hasFigure": False,
                "explanation": "",
            })
        # 版式行（只用于题干；缺题号时后续会报错提示）
        rows = extract_layout_rows(year)
        layout_blocks[year] = split_layout_blocks(rows)
        missing = [n for n in range(1, 41) if n not in layout_blocks[year]]
        if missing:
            print(f"[警告] {year}: 版式切题缺少题号 {missing}")

    overrides = load_overrides()
    kept_by_year = defaultdict(set)
    for q in bank:
        kept_by_year[q["year"]].add(q["number"])

    fig_by_year = {}
    for year in YEARS:
        fig_by_year[year] = figure_layout(year, {(year, n) for n in kept_by_year[year]}, overrides)

    problems = []
    for q in bank:
        year, n = q["year"], q["number"]
        rows = layout_blocks[year].get(n)
        if rows is None:
            problems.append((year, n, "no layout block"))
            q["stem"] = ""
            continue
        fig = fig_by_year[year].get(n)
        try:
            stem = format_stem(year, n, rows, fig)
        except Exception as e:
            problems.append((year, n, f"format error: {e}"))
            stem = ""
        q["stem"] = stem
        q["hasFigure"] = fig is not None
        if not stem or len(stem) < 4:
            problems.append((year, n, "empty stem"))
        # 围栏成对、图形占位符与图形一致
        if stem.count("```") % 2 != 0:
            problems.append((year, n, "unbalanced code fence"))
        if (stem.count(FIGURE_TOKEN) > 0) != (fig is not None):
            problems.append((year, n, "figure token mismatch"))

    # 质量检查
    for q in bank:
        if not q["stem"] or len(q["stem"]) < 6:
            problems.append((q["year"], q["number"], "stem too short"))
        if len(q["options"]) != 4 or any(not o.strip() for o in q["options"]):
            problems.append((q["year"], q["number"], "bad options"))
        if max(len(o) for o in q["options"]) > 160:
            problems.append((q["year"], q["number"], "long option"))

    out = {
        # 题库结构 / 题干排版版本：App 端发现版本变化会重新导入 questions 表（不动答题记录）
        # 合并参考解析后 apply_to_bank() 会把版本提升到 3
        "version": 2,
        "title": "408 计算机统考真题题库（2009–2025）",
        "source": "全国硕士研究生招生考试计算机学科专业基础综合（408）真题，单选部分",
        "subjects": [name for _, _, name in SUBJECT_RANGES],
        "questions": bank,
    }
    # 合并参考解析（tools/explanations/YYYY.json，由 apply_explanations.py 维护）
    try:
        sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
        from apply_explanations import apply_to_bank, load_explanations
        explanations, exp_errors = load_explanations()
        exp_stats = apply_to_bank(out, explanations)
        filled = sum(1 for q in bank if q.get("explanation"))
        print(f"参考解析: 已合并 {filled}/{len(bank)} 题（version={out['version']}）")
        if exp_errors or exp_stats["missing"] or exp_stats["extra"] or exp_stats["empty"]:
            print("  [警告] 解析与题库不一致:", (exp_errors + exp_stats["missing"] + exp_stats["extra"] + exp_stats["empty"])[:10])
    except Exception as e:  # noqa: BLE001
        print("  [警告] 参考解析合并失败，题干仍会输出:", e)
    os.makedirs(os.path.dirname(OUT_PATH), exist_ok=True)
    with open(OUT_PATH, "w", encoding="utf-8") as fp:
        json.dump(out, fp, ensure_ascii=False, separators=(",", ":"))

    by_year = Counter(q["year"] for q in bank)
    by_subject = Counter(q["subject"] for q in bank)
    code_qs = sum(1 for q in bank if "```" in q["stem"])
    list_qs = sum(1 for q in bank if re.search(r"(?m)^(?:[IVX]+|[①-⑳]|[（(]\d+[）)])", q["stem"]))
    fig_qs = sum(1 for q in bank if FIGURE_TOKEN in q["stem"])
    print("题目总数:", len(bank))
    print("按年份:", dict(sorted(by_year.items())))
    print("按科目:", dict(by_subject))
    print("含代码块题:", code_qs, "| 含列表题:", list_qs, "| 移除表格并插入图形占位符:", fig_qs)
    print("丢弃的纯图片选项题:", dropped)
    print("质量问题:", problems[:20], "共", len(problems))
    print("输出:", OUT_PATH, os.path.getsize(OUT_PATH) // 1024, "KB")


if __name__ == "__main__":
    main()
