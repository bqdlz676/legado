#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D-01b 变体映射层构建器（build-char-variants.py）。

产出 `data_scripts/_cache/char-variants.tsv`：
    列：canonical  变体  关系  来源
    关系：traditional / simplified / semantic / opencc-st / opencc-ts
    来源：unihan:kTraditionalVariant / unihan:kSimplifiedVariant /
          unihan:kSemanticVariant / opencc:STCharacters / opencc:TSCharacters

数据源（均为公版/宽松许可，可随仓库分发）：
  - Unihan_Variants.txt（Unicode License，快照于 _cache/unihan-<日期>/，
    原件在 sources/Unihan.zip）：kSimplifiedVariant / kTraditionalVariant /
    kSemanticVariant，权威繁简与异体映射。
  - assets/st.txt、ts.txt（OpenCC，Apache-2.0）：仅取字表做交叉核对，
    与 Unihan 互为冗余，不引入外部词级规则。

设计说明：
  - 映射按「无向等价对」落表；等价闭包由消费方（fill-dict-gloss2.py）用并查集合成。
  - kSemanticVariant 带 <tag> 后缀的标注一律剥除，只留码位。
  - 纯标准库、确定性、幂等；不联网、不编译、不做 git 写。

用法（仓库根）：
  python3 data_scripts/build-char-variants.py
"""
from __future__ import annotations

import os
import re
import sys
import zipfile
from pathlib import Path

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache")
UNIHAN_PREFIX = "unihan"
ZIP_FILE = os.path.join(REPO_ROOT, "data_scripts", "sources", "Unihan.zip")
OUT_TSV = os.path.join(CACHE_DIR, "char-variants.tsv")
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")


def _find_snapshot(prefix: str) -> Path | None:
    """glob ``_cache/<prefix>-*`` 取字典序最新快照目录（后缀即落库日期）。

    无目录返回 None，兜底口径由调用方裁定；反例：glob 命中的非目录条目一律剔除。
    """
    cands = sorted(
        p for p in Path(CACHE_DIR).glob(f"{prefix}-*") if p.is_dir()
    )
    return cands[-1] if cands else None

# Unihan 属性 → 关系标签 / 来源串。
UNIHAN_REL = {
    "kTraditionalVariant": ("traditional", "unihan:kTraditionalVariant"),
    "kSimplifiedVariant": ("simplified", "unihan:kSimplifiedVariant"),
    "kSemanticVariant": ("semantic", "unihan:kSemanticVariant"),
}

CODE_RE = re.compile(r"U\+([0-9A-Fa-f]+)")
TAG_RE = re.compile(r"<[^>]*")


def _codepoint(token: str) -> str | None:
    """从 token 取字符；非码位返回 None。"""
    m = CODE_RE.search(token)
    if not m:
        return None
    return chr(int(m.group(1), 16))


def parse_unihan() -> list[tuple[str, str, str, str]]:
    """解析 Unihan_Variants.txt；优先最新快照，缺件回退 zip 原件。

    快照目录在函数内懒解析（导入期不 glob）；快照与 zip 双缺时退出码 2，
    不返回空表兜底。
    """
    rows: list[tuple[str, str, str, str]] = []
    snap = _find_snapshot(UNIHAN_PREFIX)
    snap_file = str(snap / "Unihan_Variants.txt") if snap else ""
    text = ""
    if snap_file and os.path.exists(snap_file):
        text = open(snap_file, encoding="utf-8").read()
    elif os.path.exists(ZIP_FILE):
        with zipfile.ZipFile(ZIP_FILE) as zf:
            text = zf.read("Unihan_Variants.txt").decode("utf-8")
    else:
        print("CHAR-VARIANTS: FAIL unihan-* 快照与 sources/Unihan.zip 双缺；"
              "请先回源落快照或放回 zip 原件，禁止空快照兜底", file=sys.stderr)
        sys.exit(2)

    for line in text.splitlines():
        if not line or line.startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) < 3:
            continue
        src, prop, val = parts[0].strip(), parts[1].strip(), parts[2]
        if prop not in UNIHAN_REL:
            continue
        rel, source = UNIHAN_REL[prop]
        head = _codepoint(src)
        if not head:
            continue
        for token in val.split():
            token = TAG_RE.sub("", token)
            variant = _codepoint(token)
            if variant and variant != head:
                rows.append((head, variant, rel, source))
    return rows


def parse_opencc(fname: str, rel: str, source: str) -> list[tuple[str, str, str, str]]:
    """OpenCC 字表：key → values（空格分隔）。"""
    rows: list[tuple[str, str, str, str]] = []
    path = os.path.join(ASSETS, fname)
    if not os.path.exists(path):
        return rows
    for line in open(path, encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        cells = line.split()
        if len(cells) < 2:
            continue
        head, values = cells[0], cells[1:]
        for variant in values:
            if variant != head:
                rows.append((head, variant, rel, source))
    return rows


def main() -> int:
    rows: list[tuple[str, str, str, str]] = []
    rows += parse_unihan()
    rows += parse_opencc("st.txt", "opencc-st", "opencc:STCharacters")
    rows += parse_opencc("ts.txt", "opencc-ts", "opencc:TSCharacters")

    # 去重并按 canonical/variant/relation 排序，保证重跑字节一致。
    dedup = sorted(set(rows))

    os.makedirs(CACHE_DIR, exist_ok=True)
    header = (
        "# char-variants.tsv — D-01b 繁简/异体等价映射层（build-char-variants.py 生成）\n"
        "# 列：canonical\t变体\t关系\t来源\n"
        "# 关系：traditional=简→繁；simplified=繁→简；semantic=近义异体；"
        "opencc-st/ts=OpenCC 交叉核对\n"
    )
    with open(OUT_TSV, "w", encoding="utf-8", newline="\n") as fh:
        fh.write(header)
        for canon, variant, rel, source in dedup:
            fh.write(f"{canon}\t{variant}\t{rel}\t{source}\n")

    # 汇总只打计数，不打字形。
    by_source: dict[str, int] = {}
    for _, _, _, source in dedup:
        by_source[source] = by_source.get(source, 0) + 1
    heads = {r[0] for r in dedup}
    print(f"变体映射条目：{len(dedup)}（覆盖字头 {len(heads)}）")
    for source, n in sorted(by_source.items()):
        print(f"  {source}: {n}")
    print(f"产出：{os.path.relpath(OUT_TSV, REPO_ROOT)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
