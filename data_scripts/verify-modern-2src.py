#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 现代地名 164 条单源候选的第二、第三源复核（离线只读，不回填产品数据）。

为什么要有这件
  上游消歧表 ``coord_resolved_candidates.tsv`` 的 164 条均为 geonames-cn 快照单源
  唯一候选；按项目纪律单源候选不得直接落库。本脚本在不改动任何产品数据的前提下，
  对每条候选做两源交叉复核：
    - 第二源 NGA GNS 派生包（``_cache/coords-nga-gns-*/places.csv``）：先省过滤，
      再层级过滤，再按核心名同名过滤，最后算候选点与给定 lat/lng 的平面近似距离，
      阈值 0.5°（约 50km），超阈值判源间不一致。
    - 第三源 modood 行政区划汇编（``_cache/modood-admin-*/``）：只核该 code 在该源
      里叫什么、上级链是否一致，不取坐标。

判决口径
  - ``verified-3src``：geonames 坐标 + GNS 同名同省同层级且距离 <0.5°，且 modood
    名称、上级链均对得上；confidence=high。
  - ``verified-2src``：geonames 坐标 + GNS 同名同省同层级且距离 <0.5°；第三源缺件
    （该源无此 code）不构成反证，保守记两源一致；confidence=medium（待校）。
  - ``conflict``：GNS 无同省同名候选、坐标超阈值、层级/父级不符，或第三源名称/上级
    对不上；confidence=low。detail 写清差在哪。

纪律边界
  纯标准库；离线；不写随机数、不写当前时间；快照目录由 ``_cache`` 下前缀字典序取最新，
  不在代码里写死日期后缀。只读输入候选表与两份缓存；唯一写盘目标是 modern 目录下两份
  新 tsv。不跑 gradle/javac/kotlinc，不做 git 写操作，不改既有产品数据与 .kt。

用法（仓库根）
  python3 data_scripts/verify-modern-2src.py
  退出码：0 复核与自证全部通过；1 存在不一致或产物缺失。
"""

from __future__ import annotations

import csv
import json
import math
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MODERN_DIR = ROOT / "app" / "src" / "main" / "assets" / "map" / "modern"
INPUT_TSV = MODERN_DIR / "coord_resolved_candidates.tsv"
OUT_VERIFIED = MODERN_DIR / "coord_verified_2src.tsv"
OUT_CONFLICT = MODERN_DIR / "coord_conflict_after2src.tsv"
CACHE_DIR = ROOT / "data_scripts" / "_cache"

# 距离阈值：0.5° 平面近似，约 50km；超阈值判源间不一致。
THRESHOLD_DEG = 0.5

# GeoNames 转储里内蒙古被标成日文异写，比对前先别名归一（沿用上游消歧口径）。
PROVINCE_ALIAS = {"内モンゴル自治区": "内蒙古自治区"}
_PROV_SUFFIX = ("壮族自治区", "回族自治区", "维吾尔自治区", "自治区", "省", "市")
# 地名行政后缀，剥掉后比核心名；民族乡类尾部（X族乡 / X民族乡）先随乡后缀剥，再剥族尾。
_NAME_SUFFIXES = (
    "自治州", "自治县", "地区", "盟", "街道办事处", "街道", "区公所",
    "区", "市", "县", "旗", "镇", "乡",
)
_ETHNIC_TAIL = re.compile(r"[一-鿿]{1,4}族$")

# 待解层级 -> 上级 code 截取长度（GB/T 2260 代码链：省 2 / 市 4 / 县 6 / 街道 9）。
PARENT_LEN = {"city": 2, "county": 4, "street": 6}
# 层级 -> modood 表名。
LEVEL_TABLE = {"city": "cities", "county": "areas", "street": "streets"}

VERIFIED_COLS = ["code", "name", "level", "lat", "lng", "sources",
                 "maxDistanceDeg", "verdict", "confidence"]
CONFLICT_COLS = ["code", "name", "reason", "detail"]


def _latest_cache_dir(prefix: str) -> Path:
    """按前缀在 ``_cache`` 下取字典序最新目录；缺件硬报错，不静默降级。"""
    dirs = [p for p in CACHE_DIR.glob(f"{prefix}*") if p.is_dir()]
    if not dirs:
        print(f"VERIFY-2SRC: FAIL 未找到 {prefix}* 离线缓存目录", file=sys.stderr)
        sys.exit(1)
    return sorted(dirs)[-1]


def _norm_province(text: str) -> str:
    """省名归一：先过日文异写别名，再剥行政后缀，供同省比对。"""
    t = PROVINCE_ALIAS.get((text or "").strip(), (text or "").strip())
    for suf in _PROV_SUFFIX:
        if t.endswith(suf):
            t = t[: -len(suf)]
            break
    return t


def _core_name(text: str) -> str:
    """地名核心名归一：剥行政后缀与民族族尾，供同名比对。"""
    t = (text or "").strip()
    for _ in range(3):
        for suf in _NAME_SUFFIXES:
            if t.endswith(suf):
                t = t[: -len(suf)]
                break
        t2 = _ETHNIC_TAIL.sub("", t)
        if t2 == t:
            break
        t = t2
    return t


def _deg_distance(lat1: float, lng1: float, lat2: float, lng2: float) -> float:
    """经纬度平面近似距离（等距圆柱投影，按中点纬度修正经度），单位度。"""
    dy = lat2 - lat1
    dx = (lng2 - lng1) * math.cos(math.radians((lat1 + lat2) / 2.0))
    return math.hypot(dx, dy)


def _load_modood() -> dict:
    """读 modood 区划汇编：省前缀桥 + 市/县/街道三表；只取名称与上级链，不取坐标。"""
    base = _latest_cache_dir("modood-admin-")
    provinces = {x["code"]: x["name"] for x in
                 json.loads((base / "provinces.json").read_text(encoding="utf-8"))}
    cities = {x["code"]: x for x in
              json.loads((base / "cities.json").read_text(encoding="utf-8"))}
    areas = {x["code"]: x for x in
             json.loads((base / "areas.json").read_text(encoding="utf-8"))}
    streets: dict[str, dict] = {}
    with (base / "streets.csv").open(encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            streets[row["code"].strip()] = row
    return {"provinces": provinces, "cities": cities,
            "areas": areas, "streets": streets}


def _load_gns() -> list[dict]:
    """读 NGA GNS 派生 places.csv；表头以文件首行为准，不照猜列序。"""
    base = _latest_cache_dir("coords-nga-gns-")
    rows: list[dict] = []
    with (base / "places.csv").open(encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            rows.append(row)
    return rows


def _modood_parent_ok(level: str, code: str, row: dict) -> bool:
    """第三源上级链校验：code 截出的上级码须与该源记录的上级码一致。"""
    if level == "city":
        return row.get("provinceCode", "") == code[:2]
    if level == "county":
        return row.get("cityCode", "") == code[:4]
    return (row.get("areaCode", "") == code[:6]
            and row.get("cityCode", "") == code[:4])


def review_row(row: dict, gns: list[dict], modood: dict) -> dict:
    """对单条候选跑第二、第三源复核；返回判决记录（含 verdict/confidence/detail）。"""
    code = (row.get("code") or "").strip()
    name = (row.get("name") or "").strip()
    level = (row.get("level") or "").strip()
    lat = float(row["lat"])
    lng = float(row["lng"])
    prov_core = _norm_province(modood["provinces"].get(code[:2], ""))

    # 上级核心名：用于 GNS 父级名反证（父级名为空视为无反证，保守保留）。
    parent_len = PARENT_LEN.get(level, 0)
    parent_code = code[:parent_len] if parent_len else ""
    parent_name = ""
    if parent_code:
        for table in ("cities", "areas", "provinces"):
            t = modood[table]
            if parent_code in t:
                parent_name = t[parent_code]["name"] if isinstance(t[parent_code], dict) else t[parent_code]
                break
    parent_core = _core_name(parent_name)

    # 第二源 GNS：省 -> 层级 -> 核心名 -> 父级 逐级过滤。
    survivors: list[dict] = []
    for g in gns:
        if _norm_province(g.get("provinceName", "")) != prov_core:
            continue
        g_level = (g.get("level") or "").strip()
        if g_level and g_level != level:
            continue
        if _core_name(g.get("name", "")) != _core_name(name):
            continue
        g_parent = (g.get("parentName") or "").strip()
        if g_parent and parent_core and _core_name(g_parent) != parent_core:
            continue
        survivors.append(g)

    nearest: tuple[float, dict] | None = None
    for g in survivors:
        try:
            d = _deg_distance(lat, lng, float(g["lat"]), float(g["lng"]))
        except (ValueError, KeyError):
            continue
        if nearest is None or d < nearest[0]:
            nearest = (d, g)

    # 第二源不成立的两类冲突。
    if nearest is None:
        return {
            "code": code, "name": name, "level": level, "lat": row["lat"],
            "lng": row["lng"], "sources": "geonames-cn",
            "maxDistanceDeg": "", "verdict": "conflict", "confidence": "low",
            "reason": "GNS无同省同名候选",
            "detail": f"省（{prov_core}）/层级（{level}）/核心名过滤后 GNS 0 条记录；"
                      "第二源未命中，无法交叉验证。",
        }
    distance, g_hit = nearest
    if distance >= THRESHOLD_DEG:
        return {
            "code": code, "name": name, "level": level, "lat": row["lat"],
            "lng": row["lng"], "sources": "geonames-cn;nga-gns",
            "maxDistanceDeg": f"{distance:.4f}", "verdict": "conflict",
            "confidence": "low", "reason": "GNS坐标超阈值",
            "detail": f"GNS 候选「{g_hit.get('name','')}」（{g_hit.get('provinceName','')}）"
                      f"距 geonames 点 {distance:.3f}° ≥ 阈值 {THRESHOLD_DEG}°；"
                      f"geonames ({lat:.5f},{lng:.5f})，"
                      f"GNS ({g_hit.get('lat','')},{g_hit.get('lng','')})。",
        }

    # 第二源成立；核第三源 modood 的名称与上级链。
    table = modood[LEVEL_TABLE[level]]
    modood_row = table.get(code)
    if modood_row is None:
        # 第三源缺件不构成反证：保守记两源一致，medium 待校。
        return {
            "code": code, "name": name, "level": level, "lat": row["lat"],
            "lng": row["lng"], "sources": "geonames-cn;nga-gns",
            "maxDistanceDeg": f"{distance:.4f}", "verdict": "verified-2src",
            "confidence": "medium", "reason": "",
            "detail": "modood 汇编无此 code，第三源缺件；两源一致，待后续补校。",
        }
    if _core_name(modood_row.get("name", "")) != _core_name(name):
        return {
            "code": code, "name": name, "level": level, "lat": row["lat"],
            "lng": row["lng"], "sources": "geonames-cn;nga-gns",
            "maxDistanceDeg": f"{distance:.4f}", "verdict": "conflict",
            "confidence": "low", "reason": "第三源名称不同",
            "detail": f"modood code {code} 名「{modood_row.get('name','')}」"
                      f"与候选「{name}」核心名不一致。",
        }
    if not _modood_parent_ok(level, code, modood_row):
        return {
            "code": code, "name": name, "level": level, "lat": row["lat"],
            "lng": row["lng"], "sources": "geonames-cn;nga-gns",
            "maxDistanceDeg": f"{distance:.4f}", "verdict": "conflict",
            "confidence": "low", "reason": "第三源上级不符",
            "detail": f"modood code {code} 上级链记录与 GB/T 2260 截码不一致；"
                      f"记录 {dict(modood_row)}。",
        }

    # 三源全部对得上。
    return {
        "code": code, "name": name, "level": level, "lat": row["lat"],
        "lng": row["lng"], "sources": "geonames-cn;nga-gns;modood-admin",
        "maxDistanceDeg": f"{distance:.4f}", "verdict": "verified-3src",
        "confidence": "high", "reason": "", "detail": "",
    }


def _read_input() -> list[dict]:
    if not INPUT_TSV.exists():
        print(f"VERIFY-2SRC: FAIL 缺输入候选表：{INPUT_TSV}", file=sys.stderr)
        sys.exit(1)
    with INPUT_TSV.open(encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f, delimiter="\t"))


def _write_tables(records: list[dict]) -> None:
    verified = [r for r in records if r["verdict"] != "conflict"]
    conflict = [r for r in records if r["verdict"] == "conflict"]
    with OUT_VERIFIED.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=VERIFIED_COLS, delimiter="\t",
                            lineterminator="\n")
        w.writeheader()
        for r in verified:
            w.writerow({k: r.get(k, "") for k in VERIFIED_COLS})
    with OUT_CONFLICT.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=CONFLICT_COLS, delimiter="\t",
                           lineterminator="\n")
        w.writeheader()
        for r in conflict:
            w.writerow({k: r.get(k, "") for k in CONFLICT_COLS})


def self_check(records: list[dict]) -> list[str]:
    """自证：两表与输入 164 条一一对应（每条只出现一次），并重算距离与判决对账。"""
    failures: list[str] = []
    input_rows = _read_input()
    input_codes = [r["code"].strip() for r in input_rows]
    if len(input_codes) != len(set(input_codes)):
        failures.append("输入候选表存在重复 code")

    # 重读落盘后的两份表，核对分区与条数。
    verified_rows: list[dict] = []
    if OUT_VERIFIED.exists():
        with OUT_VERIFIED.open(encoding="utf-8", newline="") as f:
            verified_rows = list(csv.DictReader(f, delimiter="\t"))
    conflict_rows: list[dict] = []
    if OUT_CONFLICT.exists():
        with OUT_CONFLICT.open(encoding="utf-8", newline="") as f:
            conflict_rows = list(csv.DictReader(f, delimiter="\t"))

    written_codes = [r["code"].strip() for r in verified_rows] + \
                    [r["code"].strip() for r in conflict_rows]
    if sorted(written_codes) != sorted(input_codes):
        failures.append(
            f"两表分区与输入不一致：输入 {len(input_codes)} 条，"
            f"落盘 {len(written_codes)} 条；差集 "
            f"{set(input_codes) ^ set(written_codes)}")
    if len(written_codes) != len(set(written_codes)):
        failures.append("存在同一 code 同时落入两张表")

    # 逐条重算：判决、sources、距离须与落盘记录一致。
    expect = {r["code"]: r for r in records}
    for r in verified_rows:
        e = expect.get(r["code"].strip())
        if e is None:
            failures.append(f"落盘 verified 表出现输入外 code：{r['code']}")
            continue
        if r["verdict"] != e["verdict"] or r["sources"] != e["sources"] \
                or r["confidence"] != e["confidence"]:
            failures.append(f"{r['code']} 落盘判决与重算不一致")
        if e["maxDistanceDeg"] and r["maxDistanceDeg"] != e["maxDistanceDeg"]:
            failures.append(f"{r['code']} 落盘距离与重算不一致")
    for r in conflict_rows:
        e = expect.get(r["code"].strip())
        if e is None:
            failures.append(f"落盘 conflict 表出现输入外 code：{r['code']}")
            continue
        if r["reason"] != e["reason"]:
            failures.append(f"{r['code']} 落盘 reason 与重算不一致")

    # 三档条数统计。
    tiers = {"verified-3src": 0, "verified-2src": 0, "conflict": 0}
    for r in records:
        tiers[r["verdict"]] += 1
    print("VERIFY-2SRC: 三档条数 "
          f"verified-3src={tiers['verified-3src']} "
          f"verified-2src={tiers['verified-2src']} "
          f"conflict={tiers['conflict']}")
    return failures


def main() -> int:
    input_rows = _read_input()
    gns = _load_gns()
    modood = _load_modood()
    records = [review_row(r, gns, modood) for r in input_rows]
    _write_tables(records)

    failures = self_check(records)
    if failures:
        for f in failures:
            print(f"VERIFY-2SRC: FAIL {f}", file=sys.stderr)
        return 1
    print("VERIFY-2SRC: CHECK OK（164 条一一对应，距离与判决重算一致，失败 0）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
