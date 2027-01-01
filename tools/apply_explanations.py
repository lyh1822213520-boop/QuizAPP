#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
把 tools/explanations/*.json 中的参考解析合并进 app/src/main/assets/questions.json。

- 解析文件按年份存放：tools/explanations/2025.json，内容为 {"题号": "解析文本", ...}
- 合并后把题库 version 升到 3（App 端发现版本变化会重新导入 questions 表，保留答题记录）
- 缺解析、多出题号、空解析都会报错，避免只合并了一部分

用法：
    python tools/apply_explanations.py            # 合并并写回 questions.json
    python tools/apply_explanations.py --check    # 只检查是否齐全，不写文件

题库重新抽取后（extract_bank.py 生成的 explanation 为空）再跑一次本脚本即可补回解析；
extract_bank.py 末尾也会自动调用 apply_to_bank()。
"""
import glob
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BANK_PATH = os.path.join(ROOT, "app", "src", "main", "assets", "questions.json")
EXP_DIR = os.path.join(ROOT, "tools", "explanations")

# 合并了解析的题库版本（App 端 BankParser 会读取 explanation 字段）
BANK_VERSION = 3


def load_explanations(exp_dir=EXP_DIR):
    """读取所有年份的解析文件，返回 {(year, number): text}"""
    result = {}
    errors = []
    for path in sorted(glob.glob(os.path.join(exp_dir, "*.json"))):
        year_str = os.path.splitext(os.path.basename(path))[0]
        if not year_str.isdigit():
            errors.append(f"文件名不是年份: {os.path.basename(path)}")
            continue
        year = int(year_str)
        try:
            data = json.load(open(path, encoding="utf-8"))
        except Exception as e:  # noqa: BLE001
            errors.append(f"{year_str}.json 不是合法 JSON: {e}")
            continue
        for key, text in data.items():
            try:
                number = int(key)
            except ValueError:
                errors.append(f"{year_str}.json 题号不是数字: {key!r}")
                continue
            result[(year, number)] = (text or "").strip()
    return result, errors


def apply_to_bank(bank, explanations):
    """
    把 explanations 写入题库字典 bank（原地修改），返回统计信息。
    bank 为 questions.json 解析后的 dict。
    """
    missing = []
    empty = []
    used = set()
    for q in bank["questions"]:
        key = (q["year"], q["number"])
        text = explanations.get(key)
        if text is None:
            missing.append(key)
            q["explanation"] = ""
            continue
        if not text:
            empty.append(key)
        used.add(key)
        q["explanation"] = text

    extra = sorted(set(explanations) - used)
    bank["version"] = max(bank.get("version", 1), BANK_VERSION)
    return {"missing": missing, "empty": empty, "extra": extra}


def main(argv):
    check_only = "--check" in argv
    bank = json.load(open(BANK_PATH, encoding="utf-8"))
    explanations, errors = load_explanations()
    stats = apply_to_bank(bank, explanations)

    total = len(bank["questions"])
    filled = sum(1 for q in bank["questions"] if q.get("explanation"))
    print(f"题库共 {total} 题，有解析 {filled} 题（解析条目 {len(explanations)} 条）")
    if errors:
        print("解析文件错误:")
        for e in errors:
            print("  -", e)
    if stats["missing"]:
        print("缺解析的题:", stats["missing"][:20], "共", len(stats["missing"]))
    if stats["empty"]:
        print("解析为空的题:", stats["empty"][:20], "共", len(stats["empty"]))
    if stats["extra"]:
        print("题库中不存在的题号:", stats["extra"][:20], "共", len(stats["extra"]))

    if errors or stats["missing"] or stats["empty"] or stats["extra"]:
        print("存在不一致，未写入 questions.json")
        return 1
    if check_only:
        print("检查通过（--check 未写入文件）")
        return 0

    with open(BANK_PATH, "w", encoding="utf-8", newline="") as fp:
        json.dump(bank, fp, ensure_ascii=False, separators=(",", ":"))
    print(f"已写回 {BANK_PATH}（version={bank['version']}）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
