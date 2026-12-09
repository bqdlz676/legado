#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D-01 字典未解回源：站内 books 公版字书/训诂语料补成训（2026-12-07 单）。

背景：``_unresolved/dict.tsv`` 5,728 条待考字头，前四轮已挖康熙 v3f / 说文段注 /
慧琳·玄應音義 / 龍龕 / 類篇 / 集韻缓存快照；Unihan 英文释义不计成训，CC-CEDICT 不入包，
ctext 反爬不可达。本轮在仓内 ``app/src/main/assets/books/`` 已核公版字书（玉篇 / 类篇 /
集韵 / 五音集韵 / 康熙本地本等）与散文语料中回查。

dry-run 结论（探针 scratch/dict-backfill/probe{,2,3}.py）：
  - 5,728 条中 96% 为 ExtB/A/C/D/E 生僻字，本地汉宋字书未收；
  - 取到可核成训 2 条（昐、燞）；其余为纯音切 / 互见 / 引书，或字书未收；
  - 散文用例命中 82 条（多为异体 / 讹字 / 诗歌拟声，仅作用例线索，不构成训释，
    本轮不补释义、不入书证层）。

纪律（对齐 fill-dict-gloss5 / backfill-dict-gap-20261206）：
  - 释义必须是底本清洗后的逐字子串；行号界内、引文为该行逐字子串；
  - 纯音切、互见注、案语、引书、传记句不入释义；禁止自造释义、禁止拿注音冒充训释；
  - 已填值走 ``data_overlay.py`` 权威台账（promote c4 → repair 落盘），不手改物理表；
  - 不写 char_means.tsv（manifest 锁定、构建器幂等从快照重建）；不碰 books 正文 /
    data_manifest.json；不联网、纯标准库、不编译、不执行 git 写操作。

用法（仓库根）：
  python3 data_scripts/backfill-dict-books-gloss-20261207.py --plan    # 只读预演
  python3 data_scripts/backfill-dict-books-gloss-20261207.py --apply   # 台账 promote + repair + 重建未解
"""
from __future__ import annotations

import argparse
import collections
import datetime
import io
import json
import os
import shutil
import subprocess
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
BOOKS_DIR = os.path.join(ASSETS, "books")
DICT_PATH = os.path.join(ASSETS, "char_dict.txt")
UNRES_TSV = os.path.join(ASSETS, "_unresolved", "dict.tsv")
OVERLAY = os.path.join(REPO_ROOT, "data_scripts", "data_overlay.py")
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache")
BACKUP_DIR = os.path.join(REPO_ROOT, "data_scripts", "_backup")
REPORT = os.path.join(CACHE_DIR, "dict-books-gloss-20261207.json")

COL_CHAR, COL_PY, COL_RAD, COL_STROKES, COL_GLOSS, COL_SRC, COL_CONF = range(7)
PHYSICAL_COLS = 7

# 已人工复核 + 门禁通过的成训锚点。
# gloss 为底本训释句逐字子串；quote 为锚点行逐字子串；cross 为旁证（同训多源）。
ANCHORS = [
    {
        "ch": "昐", "gloss": "日光", "book": "重修玉篇", "chap": "日部",
        "line": 1099, "quote": "日光", "source": "books-重修玉篇:1099",
        "conf": "high", "note": "玉篇日光；类篇/集韵/五音集韵/康熙本地本四源旁证",
        "cross": [
            {"book": "类篇", "line": 916, "quote": "日光也"},
            {"book": "集韵", "line": 50, "quote": "日光"},
            {"book": "五音集韵", "line": 62, "quote": "日光"},
            {"book": "康熙字典", "line": 93473, "quote": "日光"},
        ],
    },
    {
        "ch": "燞", "gloss": "饮酒尽也", "book": "集韵", "chap": "入声·啸韵",
        "line": 317, "quote": "饮酒尽也", "source": "books-集韵:317",
        "conf": "medium", "note": "釂之或作体；集韵单源，说文饮酒尽也",
        "cross": [],
    },
]

TRIED_TAIL = (
    "康熙字典v3f:条目未收或仅存音切/案语;說文解字注:未收;宋本玉篇(CC BY-NC-SA仅核对):未收;"
    "廣韻:LFS占位/仅韵图字头;Unihan kDefinition:未收英文释义;"
    "類篇/集韻/龍龕手鑑/慧琳一切經音義/玄應一切經音義:条目未收或仅存音切/互见/案语,无成训;"
    "books本地公版字书(玉篇/类篇/集韵/五音集韵/康熙本地本):20261207复核"
)
NEXT_SOURCES = (
    "希麟《續一切經音義》Kanripo KR6s0014;可洪《新集藏經音義隨函錄》Kanripo KR6s0015;"
    "五音篇海/歷代鐘鼎字源;教育部重編國語辭典修訂本(CC BY-ND仅核对不入包);"
    "漢語大字典(在保护期,仅人工查检不入包)"
)
RETRY_POLICY = ("weekly: 先按部首+笔画在備考字书/篇海复核;联网补拉 PD 续音义与随函錄;"
                "仍缺保留待考并标注 Unicode 扩展区未收字;全程禁止自造释义")


def zone_of(ch: str) -> str:
    o = ord(ch)
    if 0x3400 <= o <= 0x4DBF: return "ExtA"
    if 0x20000 <= o <= 0x2A6DF: return "ExtB"
    if 0x2A700 <= o <= 0x2B73F: return "ExtC"
    if 0x2B740 <= o <= 0x2B81F: return "ExtD"
    if 0x2B820 <= o <= 0x2CEAF: return "ExtE"
    if 0xF900 <= o <= 0xFAFF: return "Compat"
    if 0x4E00 <= o <= 0x9FFF: return "CJK"
    return "other"


def read_rows() -> list[list[str]]:
    rows = []
    with open(DICT_PATH, encoding="utf-8") as fh:
        for line in fh:
            rows.append(line.rstrip("\n").split("\t"))
    return rows


def _book_lines(book: str) -> list[str] | None:
    path = os.path.join(BOOKS_DIR, book + ".txt")
    if not os.path.exists(path):
        return None
    return open(path, encoding="utf-8").read().splitlines()


def gate(a: dict, phys: dict[str, list[str]]) -> tuple[bool, str]:
    """锚点门禁：物理行待考 + 书文件存在 + 行号界内 + 引文逐字子串 + 旁证同过。"""
    row = phys.get(a["ch"])
    if row is None:
        return False, "物理表无此字头"
    if len(row) != PHYSICAL_COLS or row[COL_GLOSS].strip() != "待考":
        return False, "物理行非待考（已回填或列数不符）"
    lines = _book_lines(a["book"])
    if lines is None:
        return False, f"本地字书缺失 {a['book']}"
    if not (1 <= a["line"] <= len(lines)):
        return False, f"行号越界 {a['line']}（共 {len(lines)} 行）"
    if a["quote"] not in lines[a["line"] - 1]:
        return False, "主锚引文非该行逐字子串"
    for x in a["cross"]:
        cl = _book_lines(x["book"])
        if cl is None or not (1 <= x["line"] <= len(cl)) or x["quote"] not in cl[x["line"] - 1]:
            return False, f"旁证未过 {x['book']} L{x['line']}"
    return True, "OK"


def build_unresolved(remaining: list[str]) -> list[dict]:
    out = []
    for head in remaining:
        out.append({
            "id": head, "domain": "dict", "subject": head, "missingFields": "释义",
            "triedSources": TRIED_TAIL, "nextSources": NEXT_SOURCES,
            "retryPolicy": RETRY_POLICY, "attempts": "1", "lastAttemptUtc": "",
            "status": "NEW",
            "note": f"扩展区 {zone_of(head)}；公版字书与佛经音义未收成训，待下一轮 PD 字书补拉复核",
        })
    return out


def write_unresolved(rows: list[dict]) -> None:
    cols = ["id", "domain", "subject", "missingFields", "triedSources", "nextSources",
            "retryPolicy", "attempts", "lastAttemptUtc", "status", "note"]
    tmp = UNRES_TSV + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        fh.write("# dict 域未解台账（D-01 backfill-dict-books-gloss-20261207.py 重建；统一 schema 见 README.md）\n")
        fh.write("\t".join(cols) + "\n")
        for row in rows:
            fh.write("\t".join(row.get(c, "") for c in cols) + "\n")
    os.replace(tmp, UNRES_TSV)


def promote(ch: str, field: str, value: str, source: str) -> None:
    subprocess.run(
        [sys.executable, OVERLAY, "--promote", "dict", ch, field, value, "--source", source],
        check=True, capture_output=True, text=True,
    )


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--plan", action="store_true")
    ap.add_argument("--apply", action="store_true")
    args = ap.parse_args()

    rows = read_rows()
    phys = {r[COL_CHAR]: r for r in rows if r}
    pending = [r[COL_CHAR] for r in rows
               if len(r) == PHYSICAL_COLS and r[COL_GLOSS].strip() == "待考"]
    by_zone = collections.Counter(zone_of(c) for c in pending)

    fills, failed = [], []
    for a in ANCHORS:
        ok, why = gate(a, phys)
        if ok:
            fills.append(a)
        else:
            failed.append({"ch": a["ch"], "why": why})

    print(f"物理待考 {len(pending)}；分区 {dict(by_zone)}")
    print(f"可回填成训 {len(fills)}；门禁未过 {len(failed)}")
    for a in fills:
        print(f"  ✓ {a['ch']} ← {a['gloss']}〔{a['book']} L{a['line']}〕{a['note']}")
    for f in failed:
        print(f"  ✗ {f['ch']} {f['why']}")

    report = {
        "round": "D-01 backfill-dict-books-gloss-20261207",
        "pending_before": len(pending),
        "zone_pending": dict(by_zone),
        "fills": [{k: a[k] for k in ("ch", "gloss", "book", "chap", "line", "quote",
                                     "source", "conf", "note", "cross")} for a in fills],
        "gate_failed": failed,
        "usage_only_prose": "82 条散文用例命中（异体/讹字/诗歌拟声为主），不构成训释，未补释义、未入书证层",
        "generated_at": datetime.datetime.now().astimezone().isoformat(timespec="seconds"),
    }

    os.makedirs(CACHE_DIR, exist_ok=True)
    with open(REPORT, "w", encoding="utf-8") as fh:
        json.dump(report, fh, ensure_ascii=False, indent=2)

    if not args.apply:
        print("（--plan 预演，未写盘；报告草稿：%s）" % os.path.relpath(REPORT, REPO_ROOT))
        return 0

    if failed:
        print("存在门禁未过锚点，拒绝落盘。", file=sys.stderr)
        return 1

    os.makedirs(BACKUP_DIR, exist_ok=True)
    stamp = datetime.datetime.now().strftime("%Y%m%d%H%M%S")
    backup = os.path.join(BACKUP_DIR, f"char_dict.{stamp}-books-gloss")
    shutil.copy2(DICT_PATH, backup)

    for a in fills:
        promote(a["ch"], "c4", a["gloss"], a["source"])

    subprocess.run([sys.executable, OVERLAY, "--repair", "--domain", "dict"],
                   check=True, capture_output=True, text=True)
    proc = subprocess.run([sys.executable, OVERLAY, "--check", "--domain", "dict"],
                          capture_output=True, text=True)
    print(proc.stdout.strip())

    # 重建未解台账：以物理表剩余待考为准（顺带清掉历轮已回填的陈旧台账行）。
    rows2 = read_rows()
    remaining = [r[COL_CHAR] for r in rows2
                 if len(r) == PHYSICAL_COLS and r[COL_GLOSS].strip() == "待考"]
    write_unresolved(build_unresolved(remaining))

    report["pending_after"] = len(remaining)
    report["backup"] = backup
    with open(REPORT, "w", encoding="utf-8") as fh:
        json.dump(report, fh, ensure_ascii=False, indent=2)

    print(f"回填 {len(fills)}；未解 {len(remaining)}；备份：{os.path.relpath(backup, REPO_ROOT)}")
    return 0 if proc.returncode == 0 else proc.returncode


if __name__ == "__main__":
    raise SystemExit(main())
