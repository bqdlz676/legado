#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 世界地名 / 古都表共享离线索引（纯标准库、只读、幂等）。

为什么独立成模块
  ``build-world-layer2.py``（现代地名合并）与 ``build-world-capitals.py``（世界古都表）
  都需要同一套离线地理回源能力：在盘 geonames 快照 zip、``world_shards/`` 分片、
  ``world_adm1.tsv`` 行政中心三张底表建坐标索引；``world_place.txt`` 旧地名坐标池；
  ``world_place_en.txt`` 英中对译；以及在已入库古籍里按 token 回查行号（古籍锚点）。
  两份生成器各自维护一份会漂移，统一收口在这里，避免同名不同坐标。

口径纪律
  - 只读离线快照与既有资产；不联网、不写盘、不跑编译。
  - 坐标一律 WGS-84；对外输出统一 5 位小数（``fmt5``）。
  - 索引键做小写 + 去空白归一；不做音译归一，防止错并。
"""

from __future__ import annotations

import re
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE_ROOT = ROOT / "data_scripts" / "_cache"
ASSETS = ROOT / "app" / "src" / "main" / "assets"
MODERN_DIR = ASSETS / "map" / "modern"
ANCIENT_DIR = ASSETS / "map" / "ancient"
BOOKS_DIR = ASSETS / "books"
WORLD_SHARD_DIR = MODERN_DIR / "world_shards"
PLACE_TXT = ASSETS / "world_place.txt"
PLACE_EN_TXT = ASSETS / "world_place_en.txt"

# 坐标来源分级（报告与表内取值逐字一致，勿改枚举字面量）
SRC_GEONAMES = "geonames"        # 离线 geonames 快照 / 分片 / ADM1 底表坐标
SRC_CLASSIC = "古籍锚点"        # 中文古籍有行号锚点，今址据锚点推定
SRC_COMMON = "common-knowledge" # 既无离线底表命中、古籍亦无锚点，记常识档降置信


def latest_stage() -> Path:
    """只认 ``geonames-YYYYMMDD`` 纯日期阶段；``geonames-cn-*`` 是中国侧快照，不混入。"""
    cands = sorted(p for p in CACHE_ROOT.glob("geonames-*")
                   if p.is_dir() and re.fullmatch(r"geonames-\d{8}", p.name))
    if not cands:
        raise SystemExit("[world-common] 未找到 geonames-YYYYMMDD 离线快照")
    return cands[-1]


def norm_key(name: str) -> str:
    """索引键：小写、去括号注记与空白；不做音译归一。"""
    return re.sub(r"[（(].*?[)）]", "", name).strip().lower()


def fmt5(x: float) -> str:
    """坐标对外格式：5 位小数，去尾零但保留小数点口径（与世界侧势力表一致）。"""
    return "%.5f" % x


def _valid_coord(lat: str, lng: str) -> tuple[float, float] | None:
    try:
        la, lo = float(lat), float(lng)
    except ValueError:
        return None
    if -90 <= la <= 90 and -180 <= lo <= 180:
        return la, lo
    return None


def _read_zip_rows(zip_path: Path) -> list[list[str]]:
    try:
        with zipfile.ZipFile(zip_path) as zf:
            members = [n for n in zf.namelist()
                       if n.lower().endswith(".txt")
                       and not n.lower().startswith("readme")]
            if not members:
                return []
            text = zf.read(members[0]).decode("utf-8", errors="replace")
    except (zipfile.BadZipFile, OSError, KeyError):
        return []
    return [ln.split("\t") for ln in text.splitlines() if ln.strip()]


def offline_geo_index() -> dict[str, list[tuple[float, float, str]]]:
    """在盘离线底表坐标索引：``键(小写名) -> [(lon, lat, 来源)]``。

    三张底表优先级：快照 zip 全量行 > ``world_shards/WW-*.tsv`` 分片 >
    ``world_adm1.tsv`` 行政中心。同名多点位全部保留，由调用方按等级取首个。
    """
    index: dict[str, list[tuple[float, float, str]]] = {}

    def add(name: str, lon: float, lat: float, source: str) -> None:
        k = norm_key(name)
        if k:
            index.setdefault(k, []).append((lon, lat, source))

    # ① 离线 geonames 快照 zip（P/A 两级都收，供古都表回源）。
    stage = latest_stage()
    for zp in sorted(stage.glob("*.zip")):
        if not re.fullmatch(r"[A-Z]{2}.zip", zp.name):
            continue
        for f in _read_zip_rows(zp):
            if len(f) < 19:
                continue
            c = _valid_coord(f[4], f[5])
            if c is None:
                continue
            la, lo = c
            add(f[1], lo, la, SRC_GEONAMES)
            # alternatenames（列 3）按逗号切分，补别名索引。
            for alt in f[3].split(","):
                alt = alt.strip()
                if alt:
                    add(alt, lo, la, SRC_GEONAMES)

    # ② 既有世界分片（只读；分片已丢人口/等级，只取坐标与名）。
    for sp in sorted(WORLD_SHARD_DIR.glob("WW-*.tsv")):
        lines = sp.read_text(encoding="utf-8").splitlines()
        if not lines or not lines[0].startswith("#"):
            continue
        for ln in lines[1:]:
            f = ln.split("\t")
            if len(f) < 4:
                continue
            coord = f[3].split(",")
            if len(coord) != 2:
                continue
            c = _valid_coord(coord[1], coord[0])
            if c is None:
                continue
            la, lo = c
            add(f[1], lo, la, SRC_GEONAMES)

    # ③ world_adm1.tsv 带坐标的行政中心。
    adm1 = MODERN_DIR / "world_adm1.tsv"
    if adm1.is_file():
        for ln in adm1.read_text(encoding="utf-8").splitlines()[1:]:
            f = ln.split("\t")
            if len(f) < 4 or not f[3]:
                continue
            coord = f[3].split(",")
            if len(coord) != 2:
                continue
            c = _valid_coord(coord[1], coord[0])
            if c is None:
                continue
            la, lo = c
            add(f[1], lo, la, SRC_GEONAMES)

    return index


def load_world_place_txt() -> dict[str, tuple[float, float, str]]:
    """``world_place.txt`` 旧地名坐标池：中文名 -> (lat, lon, 说明)。"""
    pool: dict[str, tuple[float, float, str]] = {}
    if not PLACE_TXT.is_file():
        return pool
    for ln in PLACE_TXT.read_text(encoding="utf-8").splitlines():
        if not ln.strip() or ln.startswith("#"):
            continue
        f = ln.split("\t")
        if len(f) < 5:
            continue
        c = _valid_coord(f[1], f[2])
        if c is None:
            continue
        la, lo = c
        pool[norm_key(f[0])] = (la, lo, f[4])
    return pool


def load_en_gloss() -> dict[str, str]:
    """英中对译表：英文小写 -> 中文。"""
    gloss: dict[str, str] = {}
    if not PLACE_EN_TXT.is_file():
        return gloss
    for ln in PLACE_EN_TXT.read_text(encoding="utf-8").splitlines():
        if not ln.strip() or ln.startswith("#") or "\t" not in ln:
            continue
        en, zh = ln.split("\t")[:2]
        if en.strip() and zh.strip():
            gloss[norm_key(en)] = zh.strip()
    return gloss


def find_book_line(book: str, token: str) -> int:
    """在已入库古籍里回查 token 首次出现的 1-based 行号；查不到返回 0。

    锚点纪律：行号由生成时对磁盘文件实扫得到，不手抄；token 不在书内则该锚点作废。
    """
    if not book or not token:
        return 0
    path = BOOKS_DIR / book
    if not path.is_file():
        return 0
    for i, ln in enumerate(path.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
        if token in ln:
            return i
    return 0
