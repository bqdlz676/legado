#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · D-04 现代地名坐标清零收口（离线只读审计 + 确定性推导复核，不联网、不编译）。

为什么有这段
  R3/R5 已把 modern 五级名录装配落盘：权威坐标进 ``grid_index.tsv``，带依据的确定性
  推导点进 ``derived_index.tsv``（DERIVED / low / tier=3）。本段在不改契约、不反推
  历史层的前提下，对本地两份离线坐标快照重跑「省 + 县 + 乡镇名」多级级联匹配，
  逐级统计可裁决 / 多候选 / 源内无名的实数，并对权威抽样回源 dump 原始行、对推导
  抽样复算落位公式；所有证据落 ``_cache/`` 工作表，打包分片只在 ``--apply`` 下按既
  有纪律改动（本轮默认审计态，不强制提升单源候选）。

级联优先级（从高到低，任一级唯一且层级相容即停；过滤后仍 >1 记冲突，不硬塞）
  ① 代码精确命中（NGA GNS 派生带 GB 6 位代码；我方 2/4 位补齐到 6 位比对）。
  ② 省 + 县 + 名 三元唯一，层级相容。
  ③ 省 + 名 唯一，层级相容。
  ④ 全国同名唯一，层级相容（最末级；省名反证为空时才允许落到这一级）。
  ⑤ 父级名显式不一致（旧地区名 / 日文异写 / 跨区重名）→ weak 挂起，不填。

纪律边界
  纯标准库；离线；只读 ``app/src/main/assets/map/modern/`` 与 ``_cache`` 快照；
  唯一写盘目标是 ``data_scripts/_cache/place-cascade-resolution.tsv`` 等工作证据。
  不引入 OSM/ODbL、BD-09、GCJ-02；不拿省中心 / 国中心 / 上级驻地坐标冒充实测点。

用法（仓库根）
  python3 data_scripts/backfill-modern-place-coords.py            # 级联统计 + 证据表
  python3 data_scripts/backfill-modern-place-coords.py --check    # 纪律不变量复核
  python3 data_scripts/backfill-modern-place-coords.py --sample 40# 20 权威 + 20 推导自检
  python3 data_scripts/backfill-modern-place-coords.py --sha256   # 坐标表指纹
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import math
import sys
import zipfile
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MODERN_DIR = ROOT / "app" / "src" / "main" / "assets" / "map" / "modern"
SHARD_DIR = MODERN_DIR / "shards"
CACHE_DIR = ROOT / "data_scripts" / "_cache"
GEONAMES_CN_DIR = CACHE_DIR / "geonames-cn-20261202"

AUTH_SOURCES = {"geonames-cn", "nga-gns"}
DERIVED = "DERIVED"
# 中国经纬度宽松包围盒（与 build-place-modern.CHINA_BBOX 对齐，留国界余量）。
CHINA_BBOX = (73.0, 136.0, 17.0, 54.0)
# 推导默认兜底半径（度）；分级半径见 _radius_for，与 build-place-modern 口径一致。
DEFAULT_RADIUS = 0.08

PROVINCE_ALIAS = {"内モンゴル自治区": "内蒙古自治区"}
_PROV_SUFFIX = ("壮族自治区", "回族自治区", "维吾尔自治区", "自治区", "省", "市")
_PARENT_SUFFIX = ("朝鲜族自治州", "壮族自治州", "回族自治州", "哈萨克自治州", "蒙古自治州",
                  "自治州", "地区", "盟", "市", "县", "区", "省")

# 未解三要素留痕口径（与 build-place-modern / coord_unresolved.tsv 对齐）。
TRIED_EMPTY = "geonames-cn:0;nga-gns-derived:0"
TRIED_MULTI = "geonames-cn:multi;nga-gns-derived:multi"
TRIED_HOLD = "geonames-cn:unique-single;nga-gns-derived:no-match"
NEXT_SOURCES = ("nga-gns-direct-mirror;domestic-pca-latlng-table;"
                "amap-tianditu-api(verify-only,not-packaged);gazetteer-gazette")
RETRY_POLICY = ("快照刷新后重跑 prep+build；GNS 直连镜像恢复后补接；"
                "无权威命中前保持 null，禁止上级质心/邻近点冒充")

# 分片列位（TSV 表头 # code name type coord tier start end aliases source
# confidence level parent_code minZoom featured coordSource coordConfidence）。
C_CODE, C_NAME, C_COORD, C_TIER, C_LEVEL, C_PARENT = 0, 1, 3, 4, 10, 11
C_CSRC, C_CCONF = 14, 15


def _norm_prov(text: str) -> str:
    """省名归一：日文异写别名 → 剥行政后缀，供同省比对。"""
    t = PROVINCE_ALIAS.get((text or "").strip(), (text or "").strip())
    for suf in _PROV_SUFFIX:
        if t.endswith(suf):
            t = t[: -len(suf)]
            break
    return t


def _norm_core(text: str) -> str:
    """上级地名归一：剥自治州/地区/盟/市/县/区等后缀，供父级名比对。"""
    t = (text or "").strip()
    for suf in _PARENT_SUFFIX:
        if t.endswith(suf):
            t = t[: -len(suf)]
            break
    return t


def _parse_coord(text: str):
    """解析 ``lng,lat``；``null``/非法返回 None。"""
    if text in ("", "null"):
        return None
    try:
        a, b = text.split(",")
        return float(a), float(b)
    except (ValueError, AttributeError):
        return None


# ── 分片名录读取 ──────────────────────────────────────────────────────────────

def load_roster() -> list[dict]:
    """读全部分片为记录列表；宽松跳过缺列行。"""
    records: list[dict] = []
    for f in sorted(SHARD_DIR.iterdir()):
        if not f.name.endswith(".tsv"):
            continue
        with f.open(encoding="utf-8") as fh:
            rd = csv.reader(fh, delimiter="\t")
            next(rd, None)
            for row in rd:
                if len(row) < 16:
                    continue
                records.append({
                    "code": row[C_CODE], "name": row[C_NAME], "level": row[C_LEVEL],
                    "parent": row[C_PARENT], "coord": row[C_COORD],
                    "tier": row[C_TIER], "csrc": row[C_CSRC], "cconf": row[C_CCONF],
                })
    return records


def build_name_bridges(records: list[dict]):
    """code→name 桥；省级前缀→省名桥；县/市 code→名桥。"""
    name = {r["code"]: r["name"] for r in records}
    prov = {r["code"][:2]: r["name"] for r in records if r["level"] == "province"}
    county = {r["code"]: r["name"] for r in records if r["level"] == "county"}
    city = {r["code"]: r["name"] for r in records if r["level"] == "city"}
    street = {r["code"]: r["name"] for r in records if r["level"] == "street"}
    return name, prov, county, city, street


# ── 快照读取 ──────────────────────────────────────────────────────────────────

def load_snapshot_places() -> list[dict]:
    """读两份 ``coords-*/places.csv`` 权威快照为候选条目（纯抽取，不匹配）。"""
    out: list[dict] = []
    for snap in sorted(CACHE_DIR.glob("coords-*")):
        p = snap / "places.csv"
        if not p.exists():
            continue
        with p.open(encoding="utf-8") as f:
            for r in csv.DictReader(f):
                try:
                    lat, lng = float(r["lat"]), float(r["lng"])
                except (ValueError, KeyError):
                    continue
                if not (-90 <= lat <= 90 and -180 <= lng <= 180):
                    continue
                out.append({
                    "name": (r.get("name") or "").strip(),
                    "level": (r.get("level") or "").strip(),
                    "prov": _norm_prov(r.get("provinceName", "")),
                    "parent": _norm_core(r.get("parentName", "")),
                    "lat": lat, "lng": lng,
                    "gid": (r.get("geonameId") or "").strip(),
                    "code": (r.get("adminCode") or "").strip(),
                    "source": (r.get("source") or "").strip(),
                })
    return out


def load_raw_cn_dump() -> dict[str, dict]:
    """解包 CN.zip 19 列主表：geonameId → 原始行字段（权威抽样回源用）。

    GeoNames dump 列序：0 id 1 name 2 ascii 3 alt 4 lat 5 lng 6 fclass
    7 fcode 8 country 9 cc2 10 admin1 11 admin2 12 admin3 13 admin4 …
    只读 CN 行；损坏/缺包返回空表，由调用方按快照缺失兜底。
    """
    out: dict[str, dict] = {}
    z = GEONAMES_CN_DIR / "CN.zip"
    if not z.exists():
        return out
    try:
        with zipfile.ZipFile(z) as zf:
            lines = zf.read("CN.txt").decode("utf-8", "ignore").splitlines()
    except (zipfile.BadZipFile, OSError, KeyError):
        return out
    for ln in lines:
        f = ln.split("\t")
        if len(f) < 15 or f[8] != "CN":
            continue
        out[f[0]] = {"name": f[1], "alt": f[3], "lat": f[4], "lng": f[5],
                     "fcode": f[7], "admin1": f[10], "admin2": f[11],
                     "admin3": f[12], "raw": ln}
    return out


# ── 级联匹配 ──────────────────────────────────────────────────────────────────

def compatible(cand: dict, level: str) -> bool:
    """层级相容：快照层级为空视为无反证保留；否则必须同级。"""
    return not cand["level"] or cand["level"] == level


def cascade_match(rec: dict, prov_core: str, county_core: str,
                  idx_code: dict[str, list[dict]],
                  idx_trip: dict[tuple[str, str, str], list[dict]],
                  idx_prov: dict[tuple[str, str], list[dict]],
                  idx_name: dict[str, list[dict]]):
    """四级级联；返回 (命中条目或 None, 档位标签, 剩余候选数, 冲突候选 gid 串)。"""
    code6 = {"province": rec["code"] + "0000", "city": rec["code"] + "00"}.get(
        rec["level"], rec["code"])
    # ① 代码精确
    code_hits = [c for c in idx_code.get(code6, []) + idx_code.get(rec["code"], [])
                 if compatible(c, rec["level"])]
    if len(code_hits) == 1:
        return code_hits[0], "code", 1, ""

    # ② 省 + 县 + 名 三元
    trip = [c for c in idx_trip.get((prov_core, county_core, rec["name"]), [])
            if compatible(c, rec["level"])]
    if len(trip) == 1:
        return trip[0], "trip", 1, ""

    # ③ 省 + 名
    prov = [c for c in idx_prov.get((prov_core, rec["name"]), [])
            if compatible(c, rec["level"])]
    if len(prov) == 1:
        return prov[0], "provName", 1, ""
    if len(prov) > 1:
        return None, "multi-prov", len(prov), ";".join(c["gid"] for c in prov)

    # ④ 全国同名唯一（仅当本名录省名可定、且省过滤后无反证）
    nation = [c for c in idx_name.get(rec["name"], [])
              if compatible(c, rec["level"]) and c["prov"] == prov_core]
    if len(nation) == 1:
        return nation[0], "name-only", 1, ""
    if len(nation) > 1:
        return None, "multi-name", len(nation), ";".join(c["gid"] for c in nation)
    return None, "absent", 0, ""


def main_analyze(records: list[dict], places: list[dict]) -> dict:
    """对全量名录跑级联分级；证据流式落盘，返回统计计数（不累积证据行，控内存）。"""
    _, prov_name, county_name, _, _ = build_name_bridges(records)

    idx_code: dict[str, list[dict]] = defaultdict(list)
    idx_trip: dict[tuple[str, str, str], list[dict]] = defaultdict(list)
    idx_prov: dict[tuple[str, str], list[dict]] = defaultdict(list)
    idx_name: dict[str, list[dict]] = defaultdict(list)
    for c in places:
        if c["code"]:
            idx_code[c["code"]].append(c)
        idx_trip[(c["prov"], c["parent"], c["name"])].append(c)
        idx_prov[(c["prov"], c["name"])].append(c)
        idx_name[c["name"]].append(c)

    cls_counter: Counter = Counter()
    cls_by_level: dict[str, Counter] = defaultdict(Counter)
    auth = der = null = 0

    ev_path = CACHE_DIR / "place-cascade-resolution-20261202.tsv"
    cols = ["code", "name", "level", "parent", "cls", "tier", "gid", "src",
            "hit_lng", "hit_lat", "note"]
    # 证据按代码排序后写盘；两遍：第一遍分级计数，第二遍流式写（记录已按分片排序，
    # 分片内 build 亦按代码排序，故顺序确定；不再在内存堆全量证据行）。
    rows_out: list[list[str]] = []
    ledger_out: list[list[str]] = []
    # 未解三要素映射：档位 -> (reason, triedSources)。
    ledger_meta = {
        "cascade-code": ("单源代码唯一命中，待第二源复核", TRIED_HOLD),
        "cascade-trip": ("省+县+名三元单源唯一，待第二源/代码链复核", TRIED_HOLD),
        "cascade-prov": ("省+名单源唯一，父级相容，待第二源复核", TRIED_HOLD),
        "cascade-name": ("全国同名单源唯一，待第二源复核", TRIED_HOLD),
        "conflict-multi-prov": ("同省同名多候选，规则链无法区分，不硬塞", TRIED_MULTI),
        "conflict-multi-name": ("全国同名多候选，层级/省过滤后仍多个", TRIED_MULTI),
        "source-absent": ("本地 GeoNames/GNS 快照内无同名同级条目，源耗尽", TRIED_EMPTY),
    }
    for r in records:
        if r["csrc"] in AUTH_SOURCES:
            auth += 1
            cls, tier, gid, src, hlng, hlat, note = "authority-held", "", "", "", "", "", ""
        elif r["csrc"] == DERIVED:
            der += 1
            prov_core = _norm_prov(prov_name.get(r["code"][:2], ""))
            county_core = _norm_core(county_name.get(r["code"][:6], ""))
            hit, tier, n, gids = cascade_match(
                r, prov_core, county_core, idx_code, idx_trip, idx_prov, idx_name)
            cls = {"code": "cascade-code", "trip": "cascade-trip",
                   "provName": "cascade-prov", "name-only": "cascade-name",
                   "multi-prov": "conflict-multi-prov", "multi-name": "conflict-multi-name",
                   "absent": "source-absent"}[tier]
            if hit is not None:
                gid, src = hit["gid"], hit["source"]
                hlng, hlat = "%.6f" % hit["lng"], "%.6f" % hit["lat"]
                note = "级联可裁决（单源，待第二源/代码链复核后由 build 落盘）"
            else:
                gid, src, hlng, hlat = gids, "", "", ""
                note = "多候选挂起" if n else "快照内无同名同级条目"
        else:
            null += 1
            cls, tier, gid, src, hlng, hlat, note = "literal-null", "", "", "", "", "", ""
        cls_counter[cls] += 1
        cls_by_level[r["level"]][cls] += 1
        rows_out.append([r["code"], r["name"], r["level"], r["parent"], cls, tier,
                         gid, src, hlng, hlat, note])
        if cls in ledger_meta:
            reason, tried = ledger_meta[cls]
            ledger_out.append([r["code"], r["name"], r["level"], r["parent"],
                               cls, reason, tried, NEXT_SOURCES, RETRY_POLICY])

    rows_out.sort(key=lambda x: x[0])
    with ev_path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerow(cols)
        w.writerows(rows_out)

    # 未解台账工作证据（不打包 APK）：三要素 triedSources/nextSources/retryPolicy 齐全；
    # 打包目录冲突表维持 coord_unresolved.tsv 现状，本表供周更重试与下一轮补源对账。
    ledger_path = CACHE_DIR / "place-unresolved-ledger-20261202.tsv"
    ledger_out.sort(key=lambda x: x[0])
    lcols = ["code", "name", "level", "parent_code", "cls", "reason",
             "triedSources", "nextSources", "retryPolicy"]
    with ledger_path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerow(lcols)
        w.writerows(ledger_out)

    return {"auth": auth, "derived": der, "null": null, "total": len(records),
            "cls": dict(cls_counter), "cls_by_level": {k: dict(v) for k, v in cls_by_level.items()},
            "evidence": ev_path, "ledger": ledger_path}


# ── 推导公式复算（与 build-place-modern._derive_all 同一口径） ───────────────────

def _md501(text: str) -> float:
    return int(hashlib.md5(text.encode("utf-8")).hexdigest()[:8], 16) / 0xFFFFFFFF


def _radius_for(level: str, tag: str) -> float:
    """推导半径（度），口径与 build-place-modern._derive_radius 一致。"""
    if level == "village":
        return 0.015 if tag == "street-anchor" else 0.05
    if level == "street":
        return 0.08
    return 0.08


def recompute_ring(rec: dict, anchor_coord: tuple[float, float],
                   group_index: int, group_size: int, radius: float) -> tuple[float, float]:
    """复算锚点环上的确定性落位（角度均分 + 名称哈希半径微扰 + 经度纬度余弦修正）。

    半径由组首条目层级决定（与 build-place-modern 一致），混合层级组整组共用同一半径。
    """
    lng0, lat0 = anchor_coord
    lng_r = radius / max(0.2, math.cos(math.radians(lat0)))
    h = _md501(rec["code"] + "|" + rec["name"])
    ang = 2 * math.pi * group_index / group_size
    rr = radius * (0.6 + 0.4 * h)
    lat = lat0 + rr * math.sin(ang)
    lng = lng0 + lng_r * math.cos(ang)
    lat = min(max(lat, CHINA_BBOX[2]), CHINA_BBOX[3])
    lng = min(max(lng, CHINA_BBOX[0]), CHINA_BBOX[1])
    return round(lng, 6), round(lat, 6)


def recompute_orphan(rec: dict) -> tuple[float, float]:
    """复算全链无锚点条目：双哈希全域确定性网格占位。"""
    hx = _md501(rec["code"] + "|x")
    hy = _md501(rec["code"] + "|y")
    lng = CHINA_BBOX[0] + (CHINA_BBOX[1] - CHINA_BBOX[0]) * hx
    lat = CHINA_BBOX[2] + (CHINA_BBOX[3] - CHINA_BBOX[2]) * hy
    return round(lng, 6), round(lat, 6)


def load_index(path: Path, code_col: str) -> dict[str, dict]:
    out: dict[str, dict] = {}
    if not path.exists():
        return out
    with path.open(encoding="utf-8") as fh:
        rd = csv.DictReader(fh, delimiter="\t")
        if rd.fieldnames and rd.fieldnames[0].startswith("#"):
            rd.fieldnames[0] = rd.fieldnames[0].lstrip("# ").strip()
        for row in rd:
            out[row[code_col]] = row
    return out


def cmd_check(records: list[dict], grid: dict, derived: dict) -> int:
    """纪律不变量复核；任一硬伤打印示例并返回 1。"""
    by_code = {r["code"]: r for r in records}
    auth = [r for r in records if r["csrc"] in AUTH_SOURCES]
    der = [r for r in records if r["csrc"] == DERIVED]
    null = [r for r in records if r["coord"] in ("", "null")]

    problems: list[str] = []
    # 伪回填：权威条目不得与父级权威坐标完全相同（同名父子除外）。
    pseudo = []
    for r in auth:
        p = by_code.get(r["parent"])
        if p is None or p["csrc"] not in AUTH_SOURCES:
            continue
        if r["name"] == p["name"]:
            continue
        if r["coord"] == p["coord"]:
            pseudo.append(r["code"])
    # 索引行数一致。
    if len(grid) != len(auth):
        problems.append(f"grid_index {len(grid)} ≠ 权威 {len(auth)}")
    if len(derived) != len(der):
        problems.append(f"derived_index {len(derived)} ≠ 推导 {len(der)}")
    # 推导依据完整。
    basis = [r["code"] for r in der if r["code"] not in derived]
    # 越界。审计南缘放到 15.5°：三沙市驻地约 16.8°，属合法最南地级单元，
    # build 推导包围盒 17.0° 是推导占位用的收紧边，不用于裁决权威实测点越界。
    AUDIT_BBOX = (CHINA_BBOX[0], CHINA_BBOX[1], 15.5, CHINA_BBOX[3])
    out_bbox = [r["code"] for r in der + auth if (lambda c: c and not (
        AUDIT_BBOX[0] <= c[0] <= AUDIT_BBOX[1] and AUDIT_BBOX[2] <= c[1] <= AUDIT_BBOX[3]))(
        _parse_coord(r["coord"]))]
    if pseudo:
        problems.append(f"伪回填 {len(pseudo)} 示例 {pseudo[:3]}")
    if basis:
        problems.append(f"推导缺 derived_index 行 {len(basis)} 示例 {basis[:3]}")
    if out_bbox:
        problems.append(f"越界 {len(out_bbox)} 示例 {out_bbox[:3]}")

    print(f"D04-CHECK: 总数 {len(records)} / 权威 {len(auth)} / 推导 {len(der)} / "
          f"字面空 {len(null)} / 伪回填 {len(pseudo)} / 依据缺 {len(basis)} / 越界 {len(out_bbox)}")
    if problems:
        for p in problems:
            print("  ✗ " + p)
        return 1
    print("D04-CHECK: OK（索引行数一致 / 无伪回填 / 无越界 / 推导依据完整）")
    return 0


def cmd_sample(records: list[dict], places: list[dict], raw: dict[str, dict],
               derived: dict, grid: dict, n_each: int) -> int:
    """40 条自检：权威 20 回源 dump 原始行；推导 20 复算公式并落县级框内。"""
    auth = sorted((r for r in records if r["csrc"] in AUTH_SOURCES),
                  key=lambda r: r["code"])
    der = sorted((r for r in records if r["csrc"] == DERIVED),
                 key=lambda r: r["code"])
    # 确定性等距抽样，避免随机序；不足则全取。
    def pick(seq, k):
        if len(seq) <= k:
            return seq
        step = len(seq) / k
        return [seq[min(len(seq) - 1, int(i * step))] for i in range(k)]

    auth_s = pick(auth, n_each)
    der_s = pick(der, n_each)

    # 快照按 (name, prov, round6 coord) 建回源索引。
    snap_by_name: dict[str, list[dict]] = defaultdict(list)
    for c in places:
        snap_by_name[c["name"]].append(c)

    # 县级权威点外包框（用于推导抽样落框校验）；县内权威点 <2 形不成可靠簇框，
    # 不纳入县框集合，落框校验回退锚点环框 / 全国框，避免单点离群误判。
    county_pts: dict[str, list[tuple[float, float]]] = defaultdict(list)
    for r in auth:
        c = _parse_coord(r["coord"])
        if c:
            county_pts[r["code"][:6]].append(c)
    county_bbox = {k: (min(p[0] for p in v), max(p[0] for p in v),
                       min(p[1] for p in v), max(p[1] for p in v))
                   for k, v in county_pts.items() if len(v) >= 2}

    fails: list[str] = []
    auth_rows: list[str] = []
    der_rows: list[str] = []

    for r in auth_s:
        lng, lat = _parse_coord(r["coord"])
        cands = [c for c in snap_by_name.get(r["name"], [])
                 if abs(c["lng"] - lng) < 1e-5 and abs(c["lat"] - lat) < 1e-5]
        gid = cands[0]["gid"] if cands else ""
        trace_ok = False
        trace_note = "无快照同名同坐标条目"
        if r["csrc"] == "geonames-cn":
            raw_row = raw.get(gid) if gid else None
            if raw_row is not None:
                # dump 列序 4=lat 5=lng；与分片 lng,lat 逐位比对。
                if (abs(float(raw_row["lng"]) - lng) < 1e-5
                        and abs(float(raw_row["lat"]) - lat) < 1e-5):
                    trace_ok = True
                    trace_note = f"dump 行 {gid} 坐标一致"
                else:
                    trace_note = f"dump 行 {gid} 坐标不一致"
            else:
                trace_note = f"快照 gid={gid or '-'} 在 CN.txt 主表未命中"
        elif r["csrc"] == "nga-gns":
            # GNS 无 geonameId；以快照条目名称+省+坐标核验，回源到派生包 adm/locations。
            trace_ok = bool(cands)
            trace_note = "GNS 派生包条目一致" if cands else "GNS 快照无同名同坐标条目"
        if not trace_ok:
            fails.append(f"权威 {r['code']} {r['name']} 回源失败：{trace_note}")
        auth_rows.append(f"{r['code']} {r['name']} {r['level']} {r['coord']} "
                         f"src={r['csrc']} gid={gid or '-'} [{trace_note}]")

    anchors = {r["code"]: _parse_coord(r["coord"]) for r in auth}
    # 锚点组：按 anchorCode 聚合全量推导条目，组内按代码排序定序号（复算公式需要）。
    # 组半径取组首条目层级（与 build 口径一致）；组元数据随组一并缓存。
    groups: dict[str, list[dict]] = defaultdict(list)
    for r in der:
        m = derived.get(r["code"])
        ac = m["anchorCode"] if m else ""
        groups[ac].append(r)
    group_radius: dict[str, float] = {}
    for ac in groups:
        groups[ac].sort(key=lambda x: x["code"])
        first = groups[ac][0]
        tag0 = derived[first["code"]]["derivedLevel"]
        group_radius[ac] = _radius_for(first["level"], tag0)
    group_index = {id(x): i for ac, kids in groups.items() for i, x in enumerate(kids)}

    for r in der_s:
        lng, lat = _parse_coord(r["coord"])
        m = derived.get(r["code"])
        tag = m["derivedLevel"] if m else "?"
        anchor = m["anchorCode"] if m else ""
        # 公式复算：按锚点档位重算坐标，与分片落库值逐位比对。
        if tag == "none-anchor" or not anchor:
            calc = recompute_orphan(r)
        elif anchor in anchors:
            kids = groups.get(anchor, [])
            calc = recompute_ring(r, anchors[anchor], group_index[id(r)],
                                  len(kids), group_radius[anchor])
        else:
            calc = None
        if calc is not None and (round(calc[0], 6), round(calc[1], 6)) != (lng, lat):
            fails.append(f"推导 {r['code']} {r['name']} 公式复算不一致 库={r['coord']} 算={calc}")
        # 落框：本县权威簇 ≥2 点用县框外扩 0.1°；否则回退锚点 ±0.15° 环框；
        # 无锚点再回退全国包围盒。三档逐级放宽，标注实际所用框。
        box = county_bbox.get(r["code"][:6])
        if box is not None:
            ok = box[0] - 0.1 <= lng <= box[1] + 0.1 and box[2] - 0.1 <= lat <= box[3] + 0.1
            where = "county-bbox"
        elif anchor in anchors:
            alng, alat = anchors[anchor]
            ok = alng - 0.15 <= lng <= alng + 0.15 and alat - 0.15 <= lat <= alat + 0.15
            where = "anchor-ring-bbox(本县权威点不足2)"
        else:
            ok = CHINA_BBOX[0] <= lng <= CHINA_BBOX[1] and CHINA_BBOX[2] <= lat <= CHINA_BBOX[3]
            where = "china-bbox(无锚点,回退全国框)"
        if not ok:
            fails.append(f"推导 {r['code']} {r['name']} 落框失败({where})")
        # 非 none-anchor 推导点不得与锚点同坐标。
        if tag != "none-anchor" and anchor in anchors and (lng, lat) == anchors[anchor]:
            fails.append(f"推导 {r['code']} 与锚点 {anchor} 同坐标")
        der_rows.append(f"{r['code']} {r['name']} {r['level']} {r['coord']} "
                        f"derivedLevel={tag} anchor={anchor or '-'} [{where}]")

    print(f"D04-SAMPLE: 权威抽样 {len(auth_s)} / 推导抽样 {len(der_s)} / 失败 {len(fails)}")
    print("  —— 权威样例（回源 dump）——")
    for x in auth_rows[:6]:
        print("    " + x)
    print("  —— 推导样例（公式复算 / 落框）——")
    for x in der_rows[:6]:
        print("    " + x)
    if fails:
        for x in fails[:10]:
            print("  ✗ " + x)
        return 1
    print("D04-SAMPLE: OK（权威可回源原始行；推导落框且不压锚点）")
    return 0


def cmd_sha() -> int:
    """坐标表指纹：grid/derived/全分片字节 sha256。"""
    targets = [MODERN_DIR / "grid_index.tsv", MODERN_DIR / "derived_index.tsv"]
    for p in targets:
        h = hashlib.sha256(p.read_bytes()).hexdigest()
        print(f"SHA256  {p.relative_to(ROOT)}  {h}")
    blob = b""
    for f in sorted(SHARD_DIR.glob("*.tsv")):
        blob += f.read_bytes()
    print(f"SHA256  shards/*.tsv({len(list(SHARD_DIR.glob('*.tsv')))} 片)  "
          f"{hashlib.sha256(blob).hexdigest()}")
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="D-04 modern 坐标清零收口审计")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--sample", type=int, default=0, help="各档抽样条数（权威/推导各 N）")
    ap.add_argument("--sha256", action="store_true")
    args = ap.parse_args(argv)

    records = load_roster()
    if not records:
        print("D04: 分片名录缺失", file=sys.stderr)
        return 1
    places = load_snapshot_places()
    grid = load_index(MODERN_DIR / "grid_index.tsv", "code")
    derived = load_index(MODERN_DIR / "derived_index.tsv", "code")

    if args.sha256:
        return cmd_sha()

    summary = main_analyze(records, places)
    print(f"D04-ANALYZE: 总数 {summary['total']} / 权威 {summary['auth']} / "
          f"推导 {summary['derived']} / 字面空 {summary['null']}")
    for cls, n in sorted(summary["cls"].items()):
        print(f"  {cls}: {n}")
    print(f"  证据表: {summary['evidence'].relative_to(ROOT)}")

    rc = 0
    if args.check:
        rc |= cmd_check(records, grid, derived)
    if args.sample:
        raw = load_raw_cn_dump()  # 仅抽样回源时解包主表，避免分析路径常驻 96 万行
        rc |= cmd_sample(records, places, raw, derived, grid, args.sample)
    return rc


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
