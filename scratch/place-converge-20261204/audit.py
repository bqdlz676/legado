#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""对收敛入表候选做底本回源复核（只读，不落盘）。

抽样/全量核对：锚点 book:line 指向的底本行里，地名自身窗口内是否真的出现所定上级。
输出：窗口内无上级（疑似假阳性）、上级在抵达/邻接动词之后（需人工复核）两类清单。
"""
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import converge as cv  # noqa: E402

DEST = ("至", "到", "抵", "入", "往", "过", "达")
BORDER = ("接", "邻", "自", "从", "由")


def main() -> int:
    admin_idx, bare_idx, parent_idx = cv.load_indexes()
    _, by_name = cv.load_sources()
    _, _, rows, stats, _ = cv.converge(admin_idx, bare_idx, parent_idx, by_name)

    no_parent, after_verb, ok, no_anchor = [], [], 0, 0
    for rec in rows:
        if not rec["parent"]:
            continue
        anchor = rec["anchor"]
        if not anchor or ":" not in anchor:
            no_anchor += 1
            continue
        book, _, line = anchor.partition(":")
        if not line.isdigit():
            no_anchor += 1
            continue
        p = cv.book_path(book)
        if not p:
            no_anchor += 1
            continue
        lines = cv._book_lines(book)
        ln = int(line)
        if ln < 1 or ln > len(lines):
            no_parent.append((rec["subject"], rec["parent"], anchor, "行号越界"))
            continue
        text = lines[ln - 1]
        i = text.find(rec["subject"])
        win = text[max(0, i - 45): i + len(rec["subject"]) + 45] if i >= 0 else text[:90]
        if rec["parent"] not in win:
            no_parent.append((rec["subject"], rec["parent"], anchor, win[:60]))
            continue
        # 上级位置若紧贴在抵达/邻接动词之后，列出人工复核
        pi = win.find(rec["parent"])
        pre = win[max(0, pi - 1):pi]
        if pre in DEST or pre in BORDER:
            after_verb.append((rec["subject"], rec["parent"], anchor, win[:60]))
        else:
            ok += 1

    print(f"统计：入表 {stats['N1']}；窗口复核通过 {ok}；无锚点/底本缺失 {no_anchor}；"
          f"窗口内未见上级 {len(no_parent)}；动词后上级待复核 {len(after_verb)}")
    print("\n== 窗口内未见上级（疑似假阳性） ==")
    for s, p, a, w in no_parent:
        print(f"  {s} -> {p} | {a} | {w}")
    print("\n== 动词后上级（人工复核） ==")
    for s, p, a, w in after_verb:
        print(f"  {s} -> {p} | {a} | {w}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
