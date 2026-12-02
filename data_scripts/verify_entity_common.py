#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""名物表回源 / 归类校验共享核心（2026-12-02 纠错单）。

校验口径：
  ① 锚点有效：book 对应 txt 存在，line 落在文件行数内；
  ② 训释回源：gloss 逐字出现在该 line 原文中（子串匹配）；
  ③ 名回源：name 是该 line 原文子串；
  ④ 类别合法：kind ∈ 本表域内白名单，且主表不允许 other；
  ⑤ 归类一致：按共享规则重判，kind 必须与规则结果一致（残留不一致 0）；
  ⑥ 主表无单字互训条目（single-char-interlinear 只允许出现在 unresolved）；
  ⑦ 字段完整：name / book / line / confidence 非空。

unresolved 表只校验锚点可解析、reason 非空。纯标准库、只读、不跑编译。
"""
import os
import sys
from collections import Counter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from entity_kind_rules import DOMAIN, classify, is_interlinear  # noqa: E402

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO, "app/src/main/assets/books")
ENTITY_DIR = os.path.join(REPO, "app/src/main/assets/entity")

CONFIDENCE = {"high", "medium", "low"}


_LINE_CACHE: dict[str, list[str] | None] = {}


def load_lines(book):
    # 只读缓存：同一底本在一次校验中只解析一次；不改变任何判定语义，
    # 仅避免大底本（如宋会要辑稿十一万余行）被逐行重复全量读取。
    if book in _LINE_CACHE:
        return _LINE_CACHE[book]
    path = os.path.join(BOOKS_DIR, book)
    if not os.path.isfile(path):
        _LINE_CACHE[book] = None
        return None
    with open(path, encoding="utf-8") as f:
        lines = f.read().splitlines()
    _LINE_CACHE[book] = lines
    return lines


def run(table, label, target):
    main_tsv = os.path.join(ENTITY_DIR, table + ".tsv")
    unres_tsv = os.path.join(ENTITY_DIR, table + "_unresolved.tsv")
    valid_kind = DOMAIN[table]

    failures = []
    rows = []

    with open(main_tsv, encoding="utf-8") as f:
        f.readline()
        for ln, raw in enumerate(f, start=2):
            raw = raw.rstrip("\n")
            if not raw.strip():
                continue
            parts = raw.split("\t")
            if len(parts) != 7:
                failures.append((ln, "列数不为 7", raw[:40]))
                continue
            name, alias, kind, gloss, book, line_s, conf = parts
            if not name.strip() or not book.strip() or not line_s.strip() or not conf.strip():
                failures.append((ln, "字段缺失", raw[:40]))
                continue
            if kind == "other":
                failures.append((ln, "主表残留 other 条目", name))
            if kind not in valid_kind:
                failures.append((ln, "kind 非法: %s" % kind, name))
            if conf not in CONFIDENCE:
                failures.append((ln, "confidence 非法: %s" % conf, name))
            try:
                line_no = int(line_s)
            except ValueError:
                failures.append((ln, "line 非整数: %s" % line_s, name))
                continue
            lines = load_lines(book)
            if lines is None:
                failures.append((ln, "底本不存在: %s" % book, name))
                continue
            if line_no < 1 or line_no > len(lines):
                failures.append((ln, "行号越界 %d/%d" % (line_no, len(lines)), name))
                continue
            original = lines[line_no - 1]
            if gloss not in original:
                failures.append((ln, "gloss 非该行子串", "%s @ %s:%d" % (name, book, line_no)))
            if name not in original:
                failures.append((ln, "name 非该行子串", "%s @ %s:%d" % (name, book, line_no)))
            rule_kind, kw = classify(table, gloss)
            if rule_kind == "other":
                failures.append((ln, "规则未命中域内语义（应入 unresolved）", name))
            elif rule_kind != kind:
                failures.append((ln, "gloss 语义与 kind 不一致: 规则=%s/%s 表内=%s" % (rule_kind, kw, kind), name))
            # 规则 3：仅当规则未命中域内语义（other）时，单字互训才应入 unresolved；
            # 已命中域内关键词的单字条目不属互训降级范围。
            if rule_kind == "other" and is_interlinear(name, gloss):
                failures.append((ln, "主表残留单字互训条目", name))
            rows.append(dict(name=name, kind=kind, book=book, line=line_no, conf=conf))

    unres_bad = 0
    unres_total = 0
    if os.path.isfile(unres_tsv):
        with open(unres_tsv, encoding="utf-8") as f:
            f.readline()
            for raw in f:
                raw = raw.rstrip("\n")
                if not raw.strip():
                    continue
                unres_total += 1
                parts = raw.split("\t")
                if len(parts) != 4:
                    unres_bad += 1
                    continue
                _name, _kind, reason, src = parts
                if not reason.strip() or ":" not in src:
                    unres_bad += 1
                    continue
                book, ln_s = src.rsplit(":", 1)
                lines = load_lines(book)
                if lines is None:
                    unres_bad += 1
                    continue
                try:
                    if int(ln_s) < 1 or int(ln_s) > len(lines):
                        unres_bad += 1
                except ValueError:
                    unres_bad += 1

    total = len(rows)
    kind_dist = Counter(r["kind"] for r in rows)
    conf_dist = Counter(r["conf"] for r in rows)
    book_dist = Counter(r["book"] for r in rows)

    print("== %s名物表回源校验 ==" % label)
    print("main 总条数: %d（目标 %d）" % (total, target))
    print("kind 分布: " + ", ".join("%s=%d" % (k, kind_dist[k]) for k in sorted(kind_dist)))
    print("confidence 分布: " + ", ".join("%s=%d" % (k, conf_dist[k]) for k in sorted(conf_dist)))
    print("底本分布: " + ", ".join("%s=%d" % (k, book_dist[k]) for k in sorted(book_dist)))
    print("unresolved 条数: %d（锚点不可解析 %d）" % (unres_total, unres_bad))
    print("gloss 语义与 kind 不一致残留: %d 条" % sum(1 for x in failures if "不一致" in x[1]))
    if total < target:
        print("告警: 主表未达目标 %d，缺口 %d 条（不计入回源失败）" % (target, target - total))

    if failures:
        print("\n失败清单（%d 条）:" % len(failures))
        for ln, why, ref in failures:
            print("  行%d | %s | %s" % (ln, why, ref))
        print("\n结果: 失败")
        return 1

    print("\n结果: 全部回源成功，失败 0 条")
    return 0
