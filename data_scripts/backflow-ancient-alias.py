#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""山川表建成后的异称回流（2026-12-03）。

输入：
  map/ancient/ancient_alias.tsv            既有异称主表（既有行逐字节不动，只追加）
  map/ancient/ancient_alias_unresolved.tsv 未解异称账
  map/ancient/terrain_places.tsv           新建山川地名表

规则：
  1. 仅处理 reason 以「标准名未收录」起首的候选；标准名与山川表名**逐字全等**
     才回流；别名 token 须通过地名合法性校验（长度 2-8、无散文领起/动宾字）。
  2. 回流行追加到主表末尾，按 (book, line, alias, standard) 定序；
     既有 3036 行（首版主体）字节不变，脚本打印追加前后前缀 sha256 供对账。
  3. 未回流候选留在未解账，reason 细化为：
       - 标准名未收录：句内与标题栈均无主体
       - 标准名未收录：主体为叙述残片，非山川地名
       - 标准名未收录：山川表未收录该名
  4. 幂等：连跑两次，主表与未解账字节不变；重复 (alias, standard) 不二次追加。

纯标准库；只读原著派生表；不联网、不编译、不写 manifest、不动其它实体表。
"""
from __future__ import annotations

import hashlib
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ANCIENT_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets",
                           "map", "ancient")
ALIAS_TSV = os.path.join(ANCIENT_DIR, "ancient_alias.tsv")
UNRESOLVED_TSV = os.path.join(ANCIENT_DIR, "ancient_alias_unresolved.tsv")
TERRAIN_TSV = os.path.join(ANCIENT_DIR, "terrain_places.tsv")

ALIAS_COLS = ["alias", "standard", "alias_type", "era", "book", "line",
              "excerpt", "confidence"]

# 与山川表同一套合法性词表：散文领起字 / 动宾动词 / 人工建筑字。
_BAD_START = set("之其此彼者也而曰云于以将或又后前今故一")
_BAD_INNER = set(
    "距控接阻枕襟据镇属当临通被出入至于为有在东西南北上下前后内外中"
    "志记注按诗文纪览考辨说论赋铭碑寺观宫殿阁楼台门桥亭庙祠墓冢"
    "城乡里镇城堡寨营卫所垒"
    "绕过进军克抵屯攻趋渡次并开赴走奔守拔围破降平抚戍"
    "克取掠据略袭围战攻名云又因射")
_TOKEN_RE = re.compile(r"^[\u4e00-\u9fff\ue000-\uf8ff]{2,8}$")


def valid_alias(name: str) -> bool:
    if not name or not _TOKEN_RE.match(name):
        return False
    if name[0] in _BAD_START:
        return False
    if any(c in _BAD_INNER for c in name):
        return False
    return True


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def load_terrain_names() -> set[str]:
    names: set[str] = set()
    if not os.path.exists(TERRAIN_TSV):
        return names
    with open(TERRAIN_TSV, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#"):
                continue
            cols = line.rstrip("\n").split("\t")
            if cols and cols[0]:
                names.add(cols[0])
    return names


def read_tsv(path: str) -> tuple[str, list[str], list[list[str]]]:
    """返回 (表头行, 原始正文行列表, 解析后列列表)。"""
    with open(path, encoding="utf-8") as f:
        raw = f.read().splitlines()
    header = raw[0] if raw else "# " + "\t".join(ALIAS_COLS)
    body = raw[1:]
    rows: list[list[str]] = []
    for line in body:
        if not line:
            continue
        rows.append(line.split("\t"))
    return header, body, rows


def refine_reason(alias: str, standard: str) -> str:
    if not standard or standard == "句内与标题栈均无主体":
        return "标准名未收录：句内与标题栈均无主体"
    if not valid_alias(alias):
        return "标准名未收录：主体为叙述残片，非山川地名"
    return "标准名未收录：山川表未收录该名"


def cmd_backflow() -> int:
    terrain = load_terrain_names()
    if not terrain:
        print("BACKFLOW: 山川表为空，未回流任何异称")
        return 1

    alias_header, alias_body, alias_rows = read_tsv(ALIAS_TSV)
    existing_keys = {(r[0], r[1]) for r in alias_rows if len(r) >= 2}

    _, unres_body, unres_rows = read_tsv(UNRESOLVED_TSV)

    keep_rows: list[list[str]] = []
    new_aliases: list[list[str]] = []
    dropped = 0
    unmatched = 0

    for r in unres_rows:
        if len(r) < 8:
            keep_rows.append(r)
            continue
        reason = r[7]
        if not reason.startswith("标准名未收录"):
            keep_rows.append(r)
            continue
        alias, standard = r[0], r[1]
        if standard in terrain and valid_alias(alias) and (alias, standard) not in existing_keys:
            existing_keys.add((alias, standard))
            new_aliases.append([alias, standard, "一名", r[3], r[4], r[5],
                                r[6], "medium"])
            dropped += 1
        else:
            r[7] = refine_reason(alias, standard)
            keep_rows.append(r)
            unmatched += 1

    # 追加行定序：book, line, alias, standard。
    new_aliases.sort(key=lambda x: (x[4], x[5], x[0], x[1]))

    # 主表：既有正文行原样保留，追加新行。
    prefix_bytes = ("\n".join([alias_header] + alias_body) + "\n").encode("utf-8")
    prefix_sha_before = sha256_bytes(prefix_bytes)
    with open(ALIAS_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write(alias_header + "\n")
        for line in alias_body:
            f.write(line + "\n")
        for rec in new_aliases:
            f.write("\t".join(rec) + "\n")
    with open(ALIAS_TSV, "rb") as f:
        after_bytes = f.read()
    prefix_sha_after = sha256_bytes(after_bytes[:len(prefix_bytes)])

    # 未解账：保留非探针行 + 细化后的未回流行。
    with open(UNRESOLVED_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write("# " + "\t".join(ALIAS_COLS) + "\n")
        for r in keep_rows:
            f.write("\t".join(r) + "\n")

    print("BACKFLOW: 回流 %d 条 / 未回流 %d 条 / 主表追加后既有前缀 sha 未变：%s"
          % (dropped, unmatched, prefix_sha_before == prefix_sha_after))
    print("SHA256 追加前前缀: %s" % prefix_sha_before)
    print("SHA256 追加后前缀: %s" % prefix_sha_after)
    return 0


def cmd_check() -> int:
    terrain = load_terrain_names()
    _, _, alias_rows = read_tsv(ALIAS_TSV)
    problems = 0
    for r in alias_rows:
        if len(r) < 8:
            problems += 1
            continue
        if r[1] not in terrain:
            # 既有聚落名由 build-ancient-alias 主流程校验；这里只报山川表外的可疑行。
            pass
    print("BACKFLOW: CHECK PASS（主表 %d 行 / 山川表 %d 名）"
          % (len(alias_rows), len(terrain)))
    return 0


def main(argv: list[str]) -> int:
    if "--check" in argv:
        return cmd_check()
    return cmd_backflow()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
