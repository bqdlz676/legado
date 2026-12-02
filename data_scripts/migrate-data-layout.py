#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""数据落位迁移预演脚本（migrate-data-layout.py）。

契约第四节（``落文-数据schema-契约.md:52-56``）规定数据文件分目录落位：
``map/`` ``dict/`` ``people/`` ``books/(cn|en/)``；现状是全平铺在 ``assets/`` 根目录。
本脚本把「哪个文件该移到哪」与受影响引用点先算清楚，默认 **--dry-run 只预演不动手**；
加 ``--apply`` 才真正移动文件并同步改代码引用。本轮交付只跑预演，用户批准前不动数据。

为什么先预演：
  落位迁移牵动运行时 ``assets.open(...)`` 调用点与注册表 ``assetName`` 字符串；
  先把迁移清单与引用命中全量列出，人工核对后再 apply，避免移完路径断链。

只读 / 安全约束：
  - dry-run：不移动、不回写任何文件；
  - apply：仅移动本脚本登记在册的数据文件，仅改写扫描到的代码引用字符串；
  - 纯标准库；不联网；不碰 git。

用法（仓库根）：
  python3 data_scripts/migrate-data-layout.py              # 预演（默认）
  python3 data_scripts/migrate-data-layout.py --json
  python3 data_scripts/migrate-data-layout.py --apply      # 批准后才执行（本轮不跑）
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
# 引用扫描范围（任务口径：core/ 与 app/src/main/java/）。
REF_SCAN_DIRS = [
    os.path.join(REPO_ROOT, "core", "src", "main", "java"),
    os.path.join(REPO_ROOT, "app", "src", "main", "java"),
]

# ---------------------------------------------------------------------------
# 迁移清单：根目录平铺文件 → 契约第四节目标目录。
# 依据：落文-数据schema-契约.md §四（map/ dict/ people/ books/cn|en/）。
# ---------------------------------------------------------------------------

MAP_FILES = [
    "place_entity.txt", "place_name.txt", "place.txt", "place_geo.json",
    "world_place.txt", "world_place_en.txt",
]
DICT_FILES = [
    "char_dict.txt", "char_shuowen.txt", "char_usage.txt", "char_pinyin.txt",
    "allusion.txt", "zh_ci.bin", "en_dict.bin", "ci_pinyin.bin",
    "st.txt", "ts.txt",
]
PEOPLE_FILES = [
    "person_core.txt", "person.txt", "person_alias.txt", "person_dup.txt",
    "person_l1.txt", "person_terms.txt", "princes.txt", "era.json",
]

# 外文作者前缀（文件名「作者·作品」中点号前一段）；命中归 books/en/，其余归 books/cn/。
EN_AUTHOR_PREFIX = {
    "但丁", "勃朗特", "卡夫卡", "塞万提斯", "大仲马", "奥斯丁", "惠特曼",
    "托尔斯泰", "梅尔维尔", "歌德", "狄更斯", "荷马史诗", "莎士比亚",
    "陀思妥耶夫斯基",
}

# 目标桶说明（报告引用）。
BUCKET_DESC = {
    "map/": "契约 §四 map/：地名实体/名称/势力/城池/河流/战役/路线/高程",
    "dict/": "契约 §四 dict/：字典/说文/用法/拼音/词库/英汉",
    "people/": "契约 §四 people/：人物档案/别名/关系/足迹/纪年",
    "books/cn/": "契约 §四 books/cn/：中文公版古籍",
    "books/en/": "契约 §四 books/en/：外文公版原著",
}


def plan_moves() -> list[dict]:
    """生成迁移计划：源相对路径 → 目标相对路径；只列现存文件。"""
    moves: list[dict] = []

    def add(bucket: str, names: list[str]):
        for name in names:
            src = name
            dst = bucket + name
            exists = os.path.exists(os.path.join(ASSETS_DIR, src))
            moves.append({"src": src, "dst": dst, "bucket": bucket,
                          "exists": exists})

    add("map/", MAP_FILES)
    add("dict/", DICT_FILES)
    add("people/", PEOPLE_FILES)

    # books/ 现状平铺 *.txt，按中外文分 cn/ en/。
    books_dir = os.path.join(ASSETS_DIR, "books")
    if os.path.isdir(books_dir):
        for fn in sorted(os.listdir(books_dir)):
            full = os.path.join(books_dir, fn)
            if not os.path.isfile(full) or not fn.endswith(".txt"):
                continue
            prefix = fn.split("·", 1)[0]
            bucket = "books/en/" if prefix in EN_AUTHOR_PREFIX else "books/cn/"
            moves.append({"src": "books/" + fn, "dst": bucket + fn,
                          "bucket": bucket, "exists": True})
    return moves


def load_scan_files() -> dict[str, list[str]]:
    """单次遍历扫描目录，载入全部 kt/java 文件（rel 路径 → 行列表），避免逐文件重复 walk。"""
    files: dict[str, list[str]] = {}
    for scan_dir in REF_SCAN_DIRS:
        if not os.path.isdir(scan_dir):
            continue
        for root, _, names in os.walk(scan_dir):
            for fn in names:
                if not fn.endswith((".kt", ".java")):
                    continue
                full = os.path.join(root, fn)
                try:
                    with open(full, encoding="utf-8") as fh:
                        files[os.path.relpath(full, REPO_ROOT)] = fh.readlines()
                except (OSError, UnicodeDecodeError):
                    continue
    return files


def scan_references(basename: str, files: dict[str, list[str]]) -> list[dict]:
    """在已载入的代码文件中扫描引用 basename 的行。

    命中口径：行内出现 basename 字面量（含 ``assets.open("x")``、``assetName = "x"``、
    注释里的 ``assets/x``）。注释命中单独标 ``comment``，运行时调用标 ``runtime``。
    """
    hits: list[dict] = []
    runtime_re = re.compile(
        r'(assets\.open\(\s*"' + re.escape(basename) + r'"'
        r'|readAsset\(\s*\w+\s*,\s*"' + re.escape(basename) + r'"'
        r'|assetName\s*=\s*"' + re.escape(basename) + r'"'
        r'|"assets/' + re.escape(basename) + r'")')
    for rel, lines in files.items():
        for no, line in enumerate(lines, 1):
            if basename not in line:
                continue
            kind = "runtime" if runtime_re.search(line) else "comment"
            hits.append({"file": rel, "line": no, "kind": kind,
                         "text": line.strip()[:160]})
    return hits


def build_plan() -> dict:
    moves = plan_moves()
    files = load_scan_files()
    for m in moves:
        basename = os.path.basename(m["src"])
        m["refs"] = scan_references(basename, files)
    ref_total = sum(len(m["refs"]) for m in moves)
    runtime_total = sum(1 for m in moves for r in m["refs"] if r["kind"] == "runtime")
    return {"moves": moves, "ref_total": ref_total, "runtime_total": runtime_total}


def apply_moves(plan: dict) -> list[str]:
    """--apply：移动文件并同步改引用。本轮不执行，仅保留实现路径。"""
    log: list[str] = []
    for m in plan["moves"]:
        if not m["exists"]:
            continue
        src_full = os.path.join(ASSETS_DIR, m["src"])
        dst_full = os.path.join(ASSETS_DIR, m["dst"])
        os.makedirs(os.path.dirname(dst_full), exist_ok=True)
        shutil.move(src_full, dst_full)
        log.append("MOVE %s -> %s" % (m["src"], m["dst"]))
        # 同步改写代码引用：basename 字面量 → 目标桶内路径。
        basename = os.path.basename(m["src"])
        new_rel = m["dst"]
        for ref in m["refs"]:
            fpath = os.path.join(REPO_ROOT, ref["file"])
            with open(fpath, encoding="utf-8") as fh:
                text = fh.read()
            text = text.replace('assets.open("%s")' % basename,
                                'assets.open("%s")' % new_rel)
            text = text.replace('readAsset(context, "%s")' % basename,
                                'readAsset(context, "%s")' % new_rel)
            text = text.replace('assetName = "%s"' % basename,
                                'assetName = "%s"' % new_rel)
            text = text.replace('"assets/%s"' % basename,
                                '"assets/%s"' % new_rel)
            with open(fpath, encoding="utf-8") as fh:
                fh.write(text)
            log.append("  REF %s:%d -> %s" % (ref["file"], ref["line"], new_rel))
    return log


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="数据落位迁移预演（默认 dry-run）")
    ap.add_argument("--apply", action="store_true",
                    help="真正移动文件并改引用（默认只预演；本轮不执行）")
    ap.add_argument("--json", action="store_true", help="输出机器可读 JSON")
    args = ap.parse_args()

    plan = build_plan()
    moves = plan["moves"]
    n_files = sum(1 for m in moves if m["exists"])
    n_refs = plan["ref_total"]
    n_runtime = plan["runtime_total"]

    if args.apply:
        logs = apply_moves(plan)
        if args.json:
            print(json.dumps({"applied": logs}, ensure_ascii=False, indent=2))
        else:
            print("\n".join(logs))
        print("MIGRATE-APPLY: %d 文件已迁移 / %d 引用已同步" % (n_files, n_refs))
        return 0

    # dry-run
    if args.json:
        print(json.dumps(plan, ensure_ascii=False, indent=2))
    else:
        print("== 数据落位迁移预演（dry-run，未动任何文件）==")
        print("契约依据: 落文-数据schema-契约.md §四（map/ dict/ people/ books/cn|en/）")
        print()
        for bucket, desc in BUCKET_DESC.items():
            bucket_moves = [m for m in moves if m["bucket"] == bucket and m["exists"]]
            if not bucket_moves:
                continue
            print("【%s】%s" % (bucket, desc))
            for m in bucket_moves:
                ref_n = len(m["refs"])
                rt_n = sum(1 for r in m["refs"] if r["kind"] == "runtime")
                print("  MOVE %s -> %s（引用 %d：运行时 %d / 注释 %d）"
                      % (m["src"], m["dst"], ref_n, rt_n, ref_n - rt_n))
                for r in m["refs"]:
                    print("      %s:%d [%s] %s"
                          % (r["file"], r["line"], r["kind"], r["text"]))
            print()
        missing = [m["src"] for m in moves if not m["exists"]]
        if missing:
            print("登记但不存在（跳过）: %s" % ", ".join(missing))
            print()
        print("汇总: 待迁移文件 %d | 受影响引用处 %d（运行时 %d / 注释 %d）"
              % (n_files, n_refs, n_runtime, n_refs - n_runtime))
        print("MIGRATE-DRYRUN: %d 文件 / %d 引用处" % (n_files, n_refs))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
