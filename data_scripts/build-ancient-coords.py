#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""古地名坐标落位生成器（map/ancient/ 数据底座，2026-12-03）。

职责：把 ``ancient_places.tsv``（州县）与 ``terrain_places.tsv``（山川）里的
古地名，落到本地离线底图的经纬度上；落不上的进 ``ancient_coords_unresolved.tsv``，
reason 具体到失败类别。

匹配优先级（任务书 B，严禁凭空给坐标）：
  1. high   同名：去「县/州/府/郡/道/路」后缀、大小写/空白归一后，对上本地底表
            （modern 各表 + world_shards + 可选 _cache 坐标快照）。method=modern-county-seat。
  2. medium 别名：对 ``ancient_alias.tsv``，别名归到今地名后再上一步解析。method=modern-alias。
  3. medium 上级质心：主体的上级政区（州县/府县）能落到今地，主体记在上级治所。
            method=centroid-of-region。
  4. low    最近邻：上级治所已知，30 km 内最近的现代居民点；超 30 km 不收。
            method=shard-nearest。
  5. manual-anchor：``campaigns/center_evidence.tsv`` 既有考证锚点直接沿用。

口径纪律：
  - 纯标准库；单进程串行；不联网、不编译、不写 manifest、不改既有 tsv/json。
  - 坐标 WGS-84，对外 5 位小数；输出排序确定、无时间戳，连跑两次字节不变（幂等）。
  - 只读本地资产：assets/map 下各表 + 可选 ``_cache/coords-*/places.csv``；
    快照缺失时对应来源留空，不报错。
  - 不做字符级异体/繁简强行归一：本地无 OpenCC，unihan 变体对方向不可靠，
    硬归一会把常用字并到生僻码位，宁可不并（同名只靠后缀与写法归一）。

用法（仓库根）：
  python3 data_scripts/build-ancient-coords.py            # 落盘两张表
  python3 data_scripts/build-ancient-coords.py --check    # 只读校验，不重写产物
  python3 data_scripts/build-ancient-coords.py --stats    # 打印分 kind/method 计数
"""
from __future__ import annotations

import csv
import glob
import hashlib
import math
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
ANCIENT_DIR = os.path.join(ASSETS, "map", "ancient")
MODERN_DIR = os.path.join(ASSETS, "map", "modern")
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache")

PLACES_TSV = os.path.join(ANCIENT_DIR, "ancient_places.tsv")
TERRAIN_TSV = os.path.join(ANCIENT_DIR, "terrain_places.tsv")
ALIAS_TSV = os.path.join(ANCIENT_DIR, "ancient_alias.tsv")
EVIDENCE_TSV = os.path.join(ASSETS, "map", "campaigns", "center_evidence.tsv")
CAPITALS_TSV = os.path.join(ANCIENT_DIR, "world_capitals.tsv")

COORDS_TSV = os.path.join(ANCIENT_DIR, "ancient_coords.tsv")
UNRES_TSV = os.path.join(ANCIENT_DIR, "ancient_coords_unresolved.tsv")

# 输出列契约（任务书 A）：name kind lon lat method anchor confidence。
COORD_COLS = ["name", "kind", "lon", "lat", "method", "anchor", "confidence"]
UNRES_COLS = ["name", "kind", "book", "line", "reason", "anchor"]

METHODS = {"modern-county-seat", "modern-alias", "centroid-of-region",
           "shard-nearest", "manual-anchor"}
CONFIDENCE = {"high", "medium", "low"}

# 政区后缀（同名归一去后缀，任务书 B 枚举）。
_SUFFIX = ("县", "州", "府", "郡", "道", "路")
_PUA = re.compile(r"[\ue000-\uf8ff]")
_PAREN = re.compile(r"[（(].*?[)）]")
_WS = re.compile(r"\s+")

# 抽取噪声残片：庙/墓/故城/在县/至此县等，不是可落位政区。
_JUNK = re.compile(r"在县|庙|墓|故城|在城|至此|在今|理所|界$|故府|旧县"
                   r"|管县|领县|府名|县名|州名|禹贡")

# 州县类型 → 本表 kind 枚举。
_KIND_MAP = {"县": "county", "州": "state", "府": "prefecture",
             "军": "prefecture", "监": "prefecture", "郡": "prefecture"}

# 现代底表来源锚标签（报告与表内逐字一致，勿改字面量）。
_SRC_CN_SNAP = "geonames-cn 快照"
_SRC_GNS_SNAP = "nga-gns 快照"
_SRC_MERGED = "world_places_merged"
_SRC_ADM1 = "world_adm1"
_SRC_ADM = "world_adm"
_SRC_WW = "world_shards"
_SRC_CN_SHARD = "modern/shards CN"
_SRC_WP = "world_place.txt"
_SRC_CAP = "world_capitals"

# 同名候选的行政等级排序：省 > 市 > 县 > 等级未标注(带省籍) > 街道 > 村。
_LEVEL_RANK = {"province": 0, "city": 1, "county": 2, "": 3, "street": 4,
               "village": 5}

# 可作 high 落位的行政等级；村/街级同名候选不撑 high（同名村落跨省太多）。
_ADMIN_LEVELS = {"province", "city", "county"}


# ---------------------------------------------------------------------------
# 归一化
# ---------------------------------------------------------------------------

def normalize(name: str) -> str:
    """索引键：去私用区缺字、去括号注记、去空白、小写。不做字符级变体归一。"""
    s = _PUA.sub("", name or "")
    s = _PAREN.sub("", s)
    return _WS.sub("", s).strip().lower()


def stem(name: str) -> str:
    """去政区后缀；短于后缀长度时原样返回。"""
    for suf in _SUFFIX:
        if name.endswith(suf) and len(name) > len(suf):
            return name[: -len(suf)]
    return name


def fmt5(x: float) -> str:
    return "%.5f" % x


# ---------------------------------------------------------------------------
# 索引装载
# ---------------------------------------------------------------------------

class GeoIndex:
    """本地底图坐标索引：键（归一化名）→ 候选列表；另建度格网供最近邻。"""

    def __init__(self) -> None:
        self.by_name: dict[str, list[tuple]] = {}
        self.by_stem: dict[str, list[tuple]] = {}
        self.grid: dict[tuple[int, int], list[tuple]] = {}

    def add(self, name: str, lon: float, lat: float, source: str,
            level: str = "", prov: str = "") -> None:
        k = _WS.sub("", (name or "")).strip().lower()
        if not k or not (-90 <= lat <= 90 and -180 <= lon <= 180):
            return
        cand = (lon, lat, source, level, prov, name)
        self.by_name.setdefault(k, []).append(cand)
        k2 = stem(k)
        if k2 != k:
            self.by_stem.setdefault(k2, []).append(cand)
        self.grid.setdefault((math.floor(lon), math.floor(lat)), []).append(cand)

    @staticmethod
    def _choose(cands: list[tuple]) -> tuple | None:
        if not cands:
            return None
        # 确定性挑选：等级优先，其次来源顺序、原始名；不依赖插入顺序之外的随机性。
        ordered = sorted(
            cands,
            key=lambda c: (_LEVEL_RANK.get(c[3], 5), c[2], c[5], c[0], c[1]))
        return ordered[0]

    def lookup(self, name: str) -> tuple | None:
        k = normalize(name)
        if not k:
            return None
        if k in self.by_name:
            return self._choose(self.by_name[k])
        k2 = stem(k)
        if k2 in self.by_name:
            return self._choose(self.by_name[k2])
        if k2 in self.by_stem:
            return self._choose(self.by_stem[k2])
        return None

    def ambiguous_provinces(self, name: str) -> bool:
        """村街级同名候选跨省（≥2 省）时不冒然 high 落位；已有行政候选则不算歧义。"""
        k = normalize(name)
        if not k:
            return False
        cands = self.by_name.get(k, [])
        admin = [c for c in cands
                 if c[3] in _ADMIN_LEVELS or (c[3] == "" and c[4])]
        if admin:
            return False
        provs = {c[4] for c in cands if c[4]}
        return len(provs) >= 2

    def nearest(self, lon: float, lat: float, max_km: float = 30.0) -> tuple:
        """度格网 3×3 邻域内最近点；超 max_km 返回 (None, None)。单进程无全表 O(n²)。"""
        best: tuple | None = None
        best_d = max_km
        ilon, ilat = math.floor(lon), math.floor(lat)
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                for cand in self.grid.get((ilon + dx, ilat + dy), []):
                    d = haversine(lon, lat, cand[0], cand[1])
                    if d <= best_d:
                        best, best_d = cand, d
        return best, best_d


def haversine(lon1: float, lat1: float, lon2: float, lat2: float) -> float:
    """球面距离（公里）；同点返回 0。"""
    r = 6371.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dphi = math.radians(lat2 - lat1)
    dlmb = math.radians(lon2 - lon1)
    a = math.sin(dphi / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dlmb / 2) ** 2
    return 2 * r * math.asin(math.sqrt(a))


def _read_tsv(path: str) -> list[dict[str, str]]:
    rows: list[dict[str, str]] = []
    if not os.path.exists(path):
        return rows
    with open(path, encoding="utf-8") as fh:
        header = [h.lstrip("# ").strip() for h in fh.readline().rstrip("\n").split("\t")]
        for line in fh:
            if not line.strip():
                continue
            cols = line.rstrip("\n").split("\t")
            rows.append(dict(zip(header, cols)))
    return rows


def load_index() -> GeoIndex:
    idx = GeoIndex()

    # ① 可选离线坐标快照（geonames-cn / nga-gns；缺目录不报错）。
    for snap in sorted(glob.glob(os.path.join(CACHE_DIR, "coords-*", "places.csv"))):
        try:
            with open(snap, encoding="utf-8") as fh:
                for row in csv.DictReader(fh):
                    try:
                        lat, lon = float(row.get("lat", "")), float(row.get("lng", ""))
                    except ValueError:
                        continue
                    src = row.get("source", "") or "coords-snapshot"
                    idx.add(row.get("name", ""), lon, lat, src,
                            row.get("level", ""), row.get("provinceName", ""))
        except OSError:
            continue

    # ② modern/shards CN 省/市/县三级（村街级体量过大，不进同名索引；最近邻用快照池）。
    for path in sorted(glob.glob(os.path.join(MODERN_DIR, "shards", "CN-*.tsv"))):
        with open(path, encoding="utf-8") as fh:
            fh.readline()
            for line in fh:
                if not line.strip():
                    continue
                c = line.rstrip("\n").split("\t")
                if len(c) < 4 or "," not in c[3]:
                    continue
                try:
                    lo, la = (float(x) for x in c[3].split(","))
                except ValueError:
                    continue
                level = c[10] if len(c) > 10 else ""
                if level in ("province", "city", "county"):
                    idx.add(c[1], lo, la, _SRC_CN_SHARD, level)

    # ③ world_shards 世界分片（12 片离线 geonames 点）。
    for path in sorted(glob.glob(os.path.join(MODERN_DIR, "world_shards", "WW-*.tsv"))):
        with open(path, encoding="utf-8") as fh:
            fh.readline()
            for line in fh:
                if not line.strip():
                    continue
                c = line.rstrip("\n").split("\t")
                if len(c) < 4 or "," not in c[3]:
                    continue
                try:
                    lo, la = (float(x) for x in c[3].split(","))
                except ValueError:
                    continue
                idx.add(c[1], lo, la, _SRC_WW)

    # ④ world_adm1 行政中心。
    for row in _read_tsv(os.path.join(MODERN_DIR, "world_adm1.tsv")):
        coord = row.get("coord", "")
        if "," not in coord:
            continue
        try:
            lo, la = (float(x) for x in coord.split(","))
        except ValueError:
            continue
        idx.add(row.get("name", ""), lo, la, _SRC_ADM1)

    # ⑤ world_adm 二级行政单元。
    for row in _read_tsv(os.path.join(MODERN_DIR, "world_adm.tsv")):
        try:
            la, lo = float(row.get("lat", "")), float(row.get("lng", ""))
        except ValueError:
            continue
        idx.add(row.get("name", ""), lo, la, _SRC_ADM)

    # ⑥ world_places_merged 合并居民点。
    for row in _read_tsv(os.path.join(MODERN_DIR, "world_places_merged.tsv")):
        try:
            lo, la = float(row.get("lon", "")), float(row.get("lat", ""))
        except ValueError:
            continue
        idx.add(row.get("name_zh", "") or row.get("name", ""), lo, la, _SRC_MERGED)

    # ⑦ 旧地名坐标池 world_place.txt（地名 纬度 经度 区域 说明）。
    wp = os.path.join(ASSETS, "world_place.txt")
    for row in _read_tsv(wp):
        try:
            la, lo = float(row.get("纬度", "")), float(row.get("经度", ""))
        except ValueError:
            continue
        idx.add(row.get("地名", ""), lo, la, _SRC_WP)

    # ⑧ 世界古都表 world_capitals（坐标列 lon,lat）。
    for row in _read_tsv(CAPITALS_TSV):
        coord = row.get("坐标", "")
        if "," not in coord:
            continue
        try:
            lo, la = (float(x) for x in coord.split(","))
        except ValueError:
            continue
        idx.add(row.get("name", ""), lo, la, _SRC_CAP)

    return idx


def load_alias_map() -> dict[str, str]:
    amap: dict[str, str] = {}
    for row in _read_tsv(ALIAS_TSV):
        k = normalize(row.get("alias", ""))
        if k:
            amap.setdefault(k, row.get("standard", ""))
    return amap


def load_evidence() -> dict[str, dict]:
    """战役考证锚点：古地名 → 既有基准坐标（沿用其 method/confidence）。"""
    ev: dict[str, dict] = {}
    method_map = {"modern-county-seat": "modern-county-seat",
                  "ancient-anchor": "manual-anchor",
                  "areal-centroid": "centroid-of-region"}
    for row in _read_tsv(EVIDENCE_TSV):
        coord = row.get("基准坐标", "")
        if "," not in coord:
            continue
        try:
            lo, la = (float(x) for x in coord.split(","))
        except ValueError:
            continue
        k = normalize(row.get("place", ""))
        if k:
            ev[k] = {
                "lon": lo, "lat": la,
                "method": method_map.get(row.get("method", ""), "manual-anchor"),
                "confidence": row.get("confidence", "medium") or "medium",
                "anchor": "考证锚点 %s（center_evidence %s:%s）"
                          % (row.get("基准点", ""), row.get("textbook", ""),
                             row.get("line", "")),
            }
    return ev


# ---------------------------------------------------------------------------
# 逐条落位
# ---------------------------------------------------------------------------

def _junk(name: str) -> bool:
    s = normalize(name)
    return len(s) < 2 or bool(_JUNK.search(name or ""))


def resolve(name: str, region: str, kind: str, idx: GeoIndex,
            alias: dict[str, str], evidence: dict[str, dict]) -> dict:
    """返回坐标行 dict；落不上返回未解账 dict。"""
    k = normalize(name)

    # 0. 既有考证锚点直接沿用（最高优先，避免重算推翻已核结论）。
    if k in evidence:
        e = evidence[k]
        return {"name": name, "kind": kind, "lon": fmt5(e["lon"]),
                "lat": fmt5(e["lat"]), "method": e["method"],
                "anchor": e["anchor"], "confidence": e["confidence"]}

    # 抽取噪声残片（庙/墓/故城/管县/禹贡套语等）不落坐标，直接进未解账。
    if _junk(name):
        return {"name": name, "kind": kind, "reason": "地名残片非政区",
                "anchor": region or ""}

    # 1. 同名 high（仅行政等级候选；村/街级同名不撑 high）。
    ambiguous = False
    if not _junk(name):
        if idx.ambiguous_provinces(name):
            ambiguous = True
        else:
            cand = idx.lookup(name)
            if cand:
                level = cand[3]
                admin = level in _ADMIN_LEVELS or (level == "" and cand[4])
                if admin:
                    lon, lat, src, _lv, _prov, raw = cand
                    return {"name": name, "kind": kind, "lon": fmt5(lon),
                            "lat": fmt5(lat), "method": "modern-county-seat",
                            "anchor": "今地 %s（%s）" % (raw, src),
                            "confidence": "high"}

    # 2. 别名 medium：别名归到今地名再解析（同样只取行政等级候选）。
    std = alias.get(k, "")
    if std:
        cand = idx.lookup(std)
        if cand and (cand[3] in _ADMIN_LEVELS or (cand[3] == "" and cand[4])):
            lon, lat, src, _level, _prov, raw = cand
            return {"name": name, "kind": kind, "lon": fmt5(lon),
                    "lat": fmt5(lat), "method": "modern-alias",
                    "anchor": "别名归 %s（ancient_alias 标准名；%s）" % (std, src),
                    "confidence": "medium"}

    # 3. 上级质心 medium。
    region_cand = idx.lookup(region) if region else None
    if region_cand and not (region_cand[3] in _ADMIN_LEVELS
                            or (region_cand[3] == "" and region_cand[4])):
        region_cand = None
    if region_cand:
        lon, lat, src, _level, _prov, raw = region_cand
        return {"name": name, "kind": kind, "lon": fmt5(lon),
                "lat": fmt5(lat), "method": "centroid-of-region",
                "anchor": "上级 %s 落位（今地 %s，%s）" % (region, raw, src),
                "confidence": "medium"}

    # 4. 上级治所附近 30 km 内最近邻 low。
    if region_cand:
        near, dist = idx.nearest(region_cand[0], region_cand[1])
        if near:
            lon, lat, src, _level, _prov, raw = near
            return {"name": name, "kind": kind, "lon": fmt5(lon),
                    "lat": fmt5(lat), "method": "shard-nearest",
                    "anchor": "近上级治所 %s（%s，%.1f km）" % (raw, src, dist),
                    "confidence": "low"}

    # 未解账：reason 具体到失败类别。
    if _PUA.search(name or ""):
        reason = "缺字：私用区缺字无法归一"
    elif _junk(name):
        reason = "地名残片非政区"
    elif ambiguous:
        reason = "重名跨省：同名候选分布不同省级政区，本地无法消歧"
    elif kind == "terrain":
        reason = "山川无坐标：同名/别名/上级均未落到今地"
    elif not re.search(r"[一-鿿]", name or ""):
        reason = "境外古地名：本地中文底图未覆盖该域外地名"
    else:
        reason = "无同名今地：未对上本地底表，别名与上级亦无落位"
    return {"name": name, "kind": kind, "reason": reason,
            "anchor": region or ""}


def build() -> tuple[list[dict], list[dict]]:
    idx = load_index()
    alias = load_alias_map()
    evidence = load_evidence()

    coords: list[dict] = []
    unresolved: list[dict] = []
    seen: set[tuple[str, str]] = set()

    def emit(rec: dict) -> None:
        key = (rec["kind"], normalize(rec["name"]))
        if key in seen:
            return
        seen.add(key)
        if "lon" in rec:
            coords.append(rec)
        else:
            unresolved.append(rec)

    for row in _read_tsv(PLACES_TSV):
        kind = _KIND_MAP.get(row.get("类型", ""), "prefecture")
        rec = resolve(row.get("place", ""), row.get("上级", ""), kind,
                      idx, alias, evidence)
        rec.setdefault("book", row.get("book", ""))
        rec.setdefault("line", row.get("line", ""))
        emit(rec)

    for row in _read_tsv(TERRAIN_TSV):
        rec = resolve(row.get("name", ""), row.get("region", ""), "terrain",
                      idx, alias, evidence)
        rec.setdefault("book", row.get("book", ""))
        rec.setdefault("line", row.get("line", ""))
        emit(rec)

    # 确定性排序：kind → name → lon → lat；未解账同序。
    coords.sort(key=lambda r: (r["kind"], r["name"], r["lon"], r["lat"]))
    unresolved.sort(key=lambda r: (r["kind"], r["name"], r["book"], r["line"]))
    return coords, unresolved


def write_outputs(coords: list[dict], unresolved: list[dict]) -> None:
    os.makedirs(ANCIENT_DIR, exist_ok=True)
    with open(COORDS_TSV, "w", encoding="utf-8", newline="") as fh:
        fh.write("# " + "\t".join(COORD_COLS) + "\n")
        for r in coords:
            fh.write("\t".join(str(r.get(c, "")) for c in COORD_COLS) + "\n")
    with open(UNRES_TSV, "w", encoding="utf-8", newline="") as fh:
        fh.write("# " + "\t".join(UNRES_COLS) + "\n")
        for r in unresolved:
            fh.write("\t".join(str(r.get(c, "")) for c in UNRES_COLS) + "\n")


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def cmd_check() -> int:
    """只读校验：列对齐 / 坐标区间 / 枚举合法 / 锚点非空；不重写产物。"""
    problems = 0
    n_co = n_un = 0
    if not os.path.exists(COORDS_TSV):
        print("ANCIENT-COORDS: CHECK FAIL（坐标表缺失）")
        return 1
    with open(COORDS_TSV, encoding="utf-8") as fh:
        fh.readline()
        for line in fh:
            if not line.strip():
                continue
            n_co += 1
            c = line.rstrip("\n").split("\t")
            if len(c) != len(COORD_COLS):
                problems += 1
                continue
            rec = dict(zip(COORD_COLS, c))
            try:
                lon, lat = float(rec["lon"]), float(rec["lat"])
                if not (-180 <= lon <= 180 and -90 <= lat <= 90):
                    problems += 1
            except ValueError:
                problems += 1
            if rec["method"] not in METHODS:
                problems += 1
            if rec["confidence"] not in CONFIDENCE:
                problems += 1
            if not rec["anchor"].strip():
                problems += 1
    if os.path.exists(UNRES_TSV):
        with open(UNRES_TSV, encoding="utf-8") as fh:
            fh.readline()
            for line in fh:
                if not line.strip():
                    continue
                n_un += 1
                c = line.rstrip("\n").split("\t")
                if len(c) != len(UNRES_COLS):
                    problems += 1
                    continue
                rec = dict(zip(UNRES_COLS, c))
                if not rec["reason"].strip():
                    problems += 1
    verdict = "PASS" if problems == 0 else "FAIL"
    print("ANCIENT-COORDS: CHECK %s（坐标 %d / 未解 %d / 违规 %d）"
          % (verdict, n_co, n_un, problems))
    return 0 if problems == 0 else 1


def cmd_stats() -> int:
    coords, unresolved = build()
    by_kind: dict[str, int] = {}
    by_method: dict[str, int] = {}
    by_conf: dict[str, int] = {}
    for r in coords:
        by_kind[r["kind"]] = by_kind.get(r["kind"], 0) + 1
        by_method[r["method"]] = by_method.get(r["method"], 0) + 1
        by_conf[r["confidence"]] = by_conf.get(r["confidence"], 0) + 1
    print("坐标表 %d 行；未解账 %d 行" % (len(coords), len(unresolved)))
    print("按 kind：" + ", ".join("%s %d" % (k, v) for k, v in sorted(by_kind.items())))
    print("按 method：" + ", ".join("%s %d" % (k, v) for k, v in sorted(by_method.items())))
    print("按 confidence：" + ", ".join("%s %d" % (k, v) for k, v in sorted(by_conf.items())))
    return 0


def main(argv: list[str]) -> int:
    if "--check" in argv:
        return cmd_check()
    if "--stats" in argv:
        return cmd_stats()
    coords, unresolved = build()
    write_outputs(coords, unresolved)
    print("ANCIENT-COORDS: 坐标 %d 条 / 未解 %d 条" % (len(coords), len(unresolved)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
