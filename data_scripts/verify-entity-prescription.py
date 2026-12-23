#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""方剂表回源校验（纯标准库，只读）。

判据（与 build-prescription.py 口径一致）：
- 八列 ``name indication composition usage book line excerpt confidence``；
- book 必须在册（books/ 下存在同名 txt）；line 为 1..N 行号；
- composition / excerpt 必须是锚定原行逐字子串；indication、usage 非空时同理；
- confidence ∈ {high, medium, low}；name 非空；
- 未解台账：锚点 ``book:line`` 必须可解析到在册原行；reason 具体，禁止「待人工」。
- 目标条数 1500 仅作提示（不足不判失败，与 medicine verify 的 TARGET 口径一致）。
"""
import os
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO, "app", "src", "main", "assets", "books")
ENTITY_DIR = os.path.join(REPO, "app", "src", "main", "assets", "entity")
MAIN_TSV = os.path.join(ENTITY_DIR, "prescription.tsv")
UNRES_TSV = os.path.join(ENTITY_DIR, "prescription_unresolved.tsv")

VALID_CONF = {"high", "medium", "low"}
TARGET = 1500
EXPECTED_COLS = 8


def load_lines(path):
    with open(path, encoding="utf-8") as f:
        return f.read().splitlines()


def main():
    if not os.path.isfile(MAIN_TSV):
        print("PRESCRIPTION: FAIL（主表不存在 %s）" % MAIN_TSV)
        return 2
    raw = load_lines(MAIN_TSV)
    header = [c.strip() for c in raw[0].lstrip("#").rstrip("\n").split("\t")]
    if header != ["name", "indication", "composition", "usage", "book",
                  "line", "excerpt", "confidence"]:
        print("PRESCRIPTION: FAIL（表头漂移：%s）" % header)
        return 2

    books_cache = {}

    def book_lines(book):
        if book not in books_cache:
            p = os.path.join(BOOKS_DIR, book)
            books_cache[book] = load_lines(p) if os.path.isfile(p) else None
        return books_cache[book]

    fails, rows = [], 0
    for i, ln in enumerate(raw[1:], start=2):
        if not ln.strip():
            continue
        cols = ln.split("\t")
        if len(cols) != EXPECTED_COLS:
            fails.append((i, "列数=%d（应 %d）" % (len(cols), EXPECTED_COLS)))
            continue
        name, ind, comp, usage, book, line, excerpt, conf = [c.strip() for c in cols]
        rows += 1
        if not name:
            fails.append((i, "方名空"))
        if conf not in VALID_CONF:
            fails.append((i, "confidence=%s 非法" % conf))
        blines = book_lines(book)
        if blines is None:
            fails.append((i, "书不在册：%s" % book))
            continue
        if not line.isdigit() or not (1 <= int(line) <= len(blines)):
            fails.append((i, "行号越界：%s:%s（共 %d 行）" % (book, line, len(blines))))
            continue
        original = blines[int(line) - 1]
        if comp and comp not in original:
            fails.append((i, "组成非原行子串：%s:%s" % (book, line)))
        if excerpt and excerpt not in original:
            fails.append((i, "摘录非原行子串：%s:%s" % (book, line)))
        if ind and ind not in original:
            fails.append((i, "主治非原行子串：%s:%s" % (book, line)))
        if usage and usage not in original:
            fails.append((i, "用法非原行子串：%s:%s" % (book, line)))

    # 未解台账：锚点可解析、reason 具体。
    u_fails, u_rows = [], 0
    if os.path.isfile(UNRES_TSV):
        uraw = load_lines(UNRES_TSV)
        for i, ln in enumerate(uraw[1:], start=2):
            if not ln.strip():
                continue
            cols = ln.split("\t")
            if len(cols) != 4:
                u_fails.append((i, "未解列数=%d" % len(cols)))
                continue
            name, kind, reason, anchor = [c.strip() for c in cols]
            u_rows += 1
            if not reason or reason in ("待人工", "待定", "TODO", ""):
                u_fails.append((i, "reason 空或占位：%s" % anchor))
            if ":" not in anchor:
                u_fails.append((i, "锚点不可解析：%s" % anchor))
                continue
            book, lno = anchor.rsplit(":", 1)
            blines = book_lines(book)
            if blines is None:
                u_fails.append((i, "未解书不在册：%s" % book))
            elif not lno.isdigit() or not (1 <= int(lno) <= len(blines)):
                u_fails.append((i, "未解锚点越界：%s" % anchor))

    if fails or u_fails:
        print("PRESCRIPTION: FAIL（主表 %d 条 / 回源失败 %d；未解 %d 条 / 锚点失败 %d）"
              % (rows, len(fails), u_rows, len(u_fails)))
        for i, why in fails[:20] + u_fails[:20]:
            print("  行 %d：%s" % (i, why))
        return 1

    note = "" if rows >= TARGET else "（低于目标 %d，仅提示）" % TARGET
    print("PRESCRIPTION: OK（%d 条 / 回源失败 0；未解 %d 条 / 锚点失败 0）%s"
          % (rows, u_rows, note))
    return 0


if __name__ == "__main__":
    sys.exit(main())
