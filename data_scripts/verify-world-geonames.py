#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 世界地名第二层产物校验（只读，不联网、不写盘）。

校验项
  1. ``world_adm1.tsv``：16 列与中国分片表头逐字一致；``source=geonames``、
     ``level=ADM1``；``code`` 前缀国家段与 ``parent_code`` 一致，且 ``parent_code``
     能在 ``countryInfo.txt`` ISO2 清单中反查到国家（行政代码 -> 国家可回源）。
  2. ``world_shards/_index.tsv``：每片对应文件存在；rows/bytes/sha256 与实际文件
     一致；bbox 四个数值可解析；索引片集合与磁盘 ``WW-*.tsv`` 集合一一对应。
  3. 各 ``WW-<CC>.tsv`` 的 P 级行：16 列；coord 为 ``lon,lat`` 且在合法经纬范围内。
  4. ``world_places_merged.tsv``：8 列；coord 可解析（缺坐标条目允许，但须登记）。

用法（仓库根）
  python3 data_scripts/verify-world-geonames.py --check

退出码：0 = 全部通过；1 = 存在校验失败项；2 = 元信息/产物缺失无法校验。
"""

from __future__ import annotations

import argparse
import hashlib
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE_ROOT = ROOT / "data_scripts" / "_cache"
ASSETS = ROOT / "app" / "src" / "main" / "assets"
MODERN_DIR = ASSETS / "map" / "modern"
CN_SHARD_DIR = MODERN_DIR / "shards"
WORLD_SHARD_DIR = MODERN_DIR / "world_shards"

ADM1_OUT = MODERN_DIR / "world_adm1.tsv"
PLACES_OUT = MODERN_DIR / "world_places_merged.tsv"
INDEX_OUT = WORLD_SHARD_DIR / "_index.tsv"

EXPECTED_ADM1_SOURCE = "geonames"
EXPECTED_ADM1_LEVEL = "ADM1"
PLACE_HEADER = ["name", "name_zh", "lon", "lat", "kind", "epoch",
                "source", "confidence"]

failures: list[str] = []
notes: list[str] = []


def err(msg: str) -> None:
    failures.append(msg)


def read_cn_header() -> list[str]:
    cn = sorted(CN_SHARD_DIR.glob("CN-*.tsv"))
    if not cn:
        err("中国分片目录为空，无法对齐 16 列表头")
        return []
    first = cn[0].read_text(encoding="utf-8").splitlines()[0]
    if not first.startswith("#"):
        err(f"中国分片表头缺 # 前缀：{cn[0]}")
        return []
    return first[1:].lstrip().split("\t")


def load_country_iso() -> set[str]:
    cands = sorted(p for p in CACHE_ROOT.glob("geonames-*")
                   if p.is_dir() and re.fullmatch(r"geonames-\d{8}", p.name))
    iso: set[str] = set()
    for stage in reversed(cands):
        ci = stage / "countryInfo.txt"
        if ci.is_file():
            for ln in ci.read_text(encoding="utf-8").splitlines():
                if ln.strip() and not ln.startswith("#"):
                    f = ln.split("\t")
                    if f:
                        iso.add(f[0].strip())
            break
    if not iso:
        err("countryInfo.txt 取不到，无法反查国家码")
    return iso


def parse_coord(s: str) -> tuple[float, float] | None:
    if not s:
        return None
    parts = s.split(",")
    if len(parts) != 2:
        return None
    try:
        lo, la = float(parts[0]), float(parts[1])
    except ValueError:
        return None
    if -180 <= lo <= 180 and -90 <= la <= 90:
        return lo, la
    return None


def check_adm1(header: list[str], iso: set[str]) -> int:
    if not ADM1_OUT.is_file():
        err(f"缺产物：{ADM1_OUT.relative_to(ROOT)}")
        return 0
    lines = ADM1_OUT.read_text(encoding="utf-8").splitlines()
    if not lines:
        err("world_adm1.tsv 为空")
        return 0
    head = lines[0]
    head_cols = head[1:].lstrip().split("\t") if head.startswith("#") else []
    if head_cols != header:
        err("world_adm1.tsv 表头与中国分片 16 列不一致")
    n = 0
    codes: set[str] = set()
    for ln in lines[1:]:
        if not ln.strip():
            continue
        f = ln.split("\t")
        if len(f) != len(header):
            err(f"ADM1 行列数 {len(f)} ≠ 16：{ln[:60]}")
            continue
        row = dict(zip(header, f))
        if row["source"] != EXPECTED_ADM1_SOURCE:
            err(f"ADM1 行 source 非 geonames：{row['code']}")
        if row["level"] != EXPECTED_ADM1_LEVEL:
            err(f"ADM1 行 level 非 ADM1：{row['code']}")
        code, parent = row["code"], row["parent_code"]
        m = re.fullmatch(r"([A-Z]{2})\.(.+)", code)
        if not m:
            err(f"ADM1 code 段格式非法：{code}")
        else:
            if m.group(1) != parent:
                err(f"ADM1 code 国家段 {m.group(1)} 与 parent_code {parent} 不一致")
            if iso and parent not in iso:
                err(f"ADM1 parent_code {parent} 在 countryInfo 反查不到国家")
        if code in codes:
            err(f"ADM1 code 重复：{code}")
        codes.add(code)
        if row["coord"] and parse_coord(row["coord"]) is None:
            err(f"ADM1 行坐标不可解析：{code} {row['coord']}")
        n += 1
    notes.append(f"ADM1 行 {n}")
    return n


def check_shards(header: list[str]) -> None:
    if not INDEX_OUT.is_file():
        err(f"缺索引：{INDEX_OUT.relative_to(ROOT)}")
        return
    idx_lines = INDEX_OUT.read_text(encoding="utf-8").splitlines()
    if not idx_lines or not idx_lines[0].startswith("cc\trows"):
        err("_index.tsv 表头非法")
        return
    indexed: set[str] = set()
    for ln in idx_lines[1:]:
        if not ln.strip():
            continue
        f = ln.split("\t")
        if len(f) != 6:
            err(f"索引行列数 ≠ 6：{ln[:60]}")
            continue
        cc, rows_s, bytes_s, sha, bbox, vol = f
        indexed.add(cc)
        path = WORLD_SHARD_DIR / f"WW-{cc}.tsv"
        if not path.is_file():
            err(f"索引片缺文件：{path.name}")
            continue
        text = path.read_text(encoding="utf-8")
        actual_rows = len(text.splitlines()) - 1
        if actual_rows != int(rows_s):
            err(f"{cc} 索引 rows {rows_s} 与实际 {actual_rows} 不符")
        actual_bytes = path.stat().st_size
        if actual_bytes != int(bytes_s):
            err(f"{cc} 索引 bytes {bytes_s} 与实际 {actual_bytes} 不符")
        actual_sha = hashlib.sha256(text.encode("utf-8")).hexdigest()
        if actual_sha != sha:
            err(f"{cc} 索引 sha256 与实际文件不一致")
        b = bbox.split(",")
        if len(b) != 4 or not all(x.replace(".", "").replace("-", "").isdigit() for x in b):
            err(f"{cc} bbox 不可解析：{bbox}")
        if not vol:
            err(f"{cc} 缺分卷标记")
        # P 级行逐行校验
        for pln in text.splitlines()[1:]:
            if not pln.strip():
                continue
            pf = pln.split("\t")
            if len(pf) != len(header):
                err(f"{cc} 分片行列数 ≠ 16：{pln[:60]}")
                continue
            prow = dict(zip(header, pf))
            if prow["level"] != "P":
                err(f"{cc} 分片出现非 P 级行：{prow['code']}")
            if parse_coord(prow["coord"]) is None:
                err(f"{cc} P 行坐标不可解析：{prow['code']} {prow['coord']}")

    on_disk = {p.stem[3:] for p in WORLD_SHARD_DIR.glob("WW-*.tsv")}
    missing_index = on_disk - indexed
    extra_index = indexed - on_disk
    if missing_index:
        err(f"磁盘分片未入索引：{sorted(missing_index)}")
    if extra_index:
        err(f"索引片磁盘缺失：{sorted(extra_index)}")
    notes.append(f"索引片 {len(indexed)}")


def check_places() -> None:
    if not PLACES_OUT.is_file():
        err(f"缺产物：{PLACES_OUT.relative_to(ROOT)}")
        return
    lines = PLACES_OUT.read_text(encoding="utf-8").splitlines()
    if not lines:
        err("world_places_merged.tsv 为空")
        return
    head = lines[0]
    head_cols = head[1:].lstrip().split("\t") if head.startswith("#") else []
    if head_cols != PLACE_HEADER:
        err("world_places_merged.tsv 表头与约定 8 列不一致")
    n = 0
    no_coord = 0
    for ln in lines[1:]:
        if not ln.strip():
            continue
        f = ln.split("\t")
        if len(f) != len(PLACE_HEADER):
            err(f"地名行列数 ≠ 8：{ln[:60]}")
            continue
        row = dict(zip(PLACE_HEADER, f))
        if not row["name"]:
            err("地名行缺 name")
        if row["lon"] or row["lat"]:
            if parse_coord(f"{row['lon']},{row['lat']}") is None:
                err(f"地名坐标不可解析：{row['name']}")
        else:
            no_coord += 1
        n += 1
    notes.append(f"合并地名 {n}（缺坐标 {no_coord}）")


def main() -> int:
    ap = argparse.ArgumentParser(description="世界地名第二层校验")
    ap.add_argument("--check", action="store_true", help="执行完整性校验")
    args = ap.parse_args()
    if not args.check:
        print("[verify-world] 请带 --check 执行校验")
        return 2

    header = read_cn_header()
    iso = load_country_iso()
    check_adm1(header, iso)
    check_shards(header)
    check_places()

    if failures:
        print(f"[verify-world] FAIL {len(failures)} 项：")
        for msg in failures[:30]:
            print(f"  - {msg}")
        return 1
    print("[verify-world] OK；" + "；".join(notes))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
