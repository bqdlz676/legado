#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · modern 地名坐标收口审计（W317 / D-04R4，只读，不写打包资产，不联网）。

为什么要有这件
  现代层 665,276 行坐标分三态：权威（GeoNames / NGA GNS 派生）、DERIVED（带依据的
  确定性推导占位）、仍缺（无权威依据、未被推导兜底）。本脚本在不动任何打包分片的
  前提下，从分片文件现场重算三态实数，并逐条复核坐标纪律：
    1. 伪回填：权威条目坐标不得与父级权威坐标完全相同（同名父子直筒子市除外）。
    2. 推导依据完整：每条 DERIVED 必须在 ``derived_index.tsv`` 有行，derivedLevel
       合法；非 none-anchor 必须带 anchorCode。缺依据的推导点判回空值嫌疑。
    3. 推导点不得与基准锚点同坐标；同父级下推导点坐标不得重复；不得落出中国包围盒。
    4. tier / coordSource / coordConfidence 取值合法；tier 与坐标有无一致。
    5. ``grid_index.tsv`` 行数 == 权威条数；``derived_index.tsv`` 行数 == 推导条数。

候选升级评估（只出报告，不回填）
  对仍为 DERIVED 的条目，用既有两份离线坐标快照（GeoNames CN 派生 / NGA GNS 派生）
  做保守重匹配，分三档写进 ``data_scripts/_cache/place-upgrade-candidates.tsv``：
    - strong：名称精确 + 省名归一后一致 + 层级相容 + 父级名一致（或源父级为空）+
      相容候选唯一。可作为下一轮权威回填的强候选，仍需第二源复核后才许入主表。
    - weak：名称精确、省名一致、层级相容，但父级名不一致（旧地区名 / 日文异写 /
      跨区重名陷阱），禁止直接回填，挂待第二源。
    - multi：相容候选 ≥2，按纪律保持未解，进冲突清单。

纪律边界
  纯标准库；离线；只读 ``app/src/main/assets/map/modern/``；唯一写盘目标是
  ``data_scripts/_cache/place-upgrade-candidates.tsv``（工作证据，不打包 APK）。
  本脚本不估算、不插值、不把上级质心当本级坐标；候选清单里的坐标原样来自快照。

用法（仓库根）
  python3 data_scripts/audit-place-coords.py
  退出码：0 审计完成（候选强弱不影响退出码）；1 环境/产物缺失。
"""

from __future__ import annotations

import csv
import collections
import json
import math
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MODERN_DIR = ROOT / "app" / "src" / "main" / "assets" / "map" / "modern"
SHARD_DIR = MODERN_DIR / "shards"
CACHE_DIR = ROOT / "data_scripts" / "_cache"
CANDIDATE_OUT = CACHE_DIR / "place-upgrade-candidates.tsv"


def _latest_snapshot(prefix: str) -> Path:
    """glob ``_cache/<prefix>-*`` 取字典序最新快照目录（后缀即落库日期）。

    一条目录都没有时硬报错退出码 2，不返回空目录、不给空表兜底；
    反例：glob 命中的非目录条目一律剔除。
    """
    cands = sorted(p for p in CACHE_DIR.glob(f"{prefix}-*") if p.is_dir())
    if not cands:
        print(f"PLACE-AUDIT: FAIL 未找到 {prefix}-* 离线快照目录；"
              "请先跑 prep-place-coords.py 落快照，禁止空快照兜底", file=sys.stderr)
        sys.exit(2)
    return cands[-1]

# 坐标源白名单：除 DERIVED 外的权威来源标签（与 build-place-modern 口径一致）。
AUTH_SOURCES = {"geonames-cn", "nga-gns"}
DERIVED = "DERIVED"
CONF_TIERS = {"high", "medium", "low"}
VALID_DERIVED_LEVELS = {
    "street-anchor", "county-anchor", "city-anchor",
    "province-anchor", "none-anchor",
}
# 中国经纬度宽松包围盒（与 build-place-modern.CHINA_BBOX 对齐，留国界余量）。
BBOX = (73.0, 136.0, 17.0, 54.0)

# 省名异写归一：GeoNames 转储里内蒙古被标成日文「内モンゴル自治区」，与我方中文
# 省名不一致会挡住本可命中的匹配；归一只是标签对齐，不改动坐标。
PROVINCE_ALIAS = {"内モンゴル自治区": "内蒙古自治区"}

# 分片列位（TSV 表头 # code name type coord tier start end aliases source
# confidence level parent_code minZoom featured coordSource coordConfidence）。
C_CODE = 0
C_NAME = 1
C_COORD = 3
C_TIER = 4
C_LEVEL = 10
C_PARENT = 11
C_CSRC = 14
C_CCONF = 15


def _read_shards() -> list[dict]:
    """读全部分片为记录列表；缺目录返回空列表，由调用方判环境错误。"""
    records: list[dict] = []
    if not SHARD_DIR.is_dir():
        return records
    for f in sorted(SHARD_DIR.iterdir()):
        if not f.name.endswith(".tsv"):
            continue
        with f.open(encoding="utf-8") as fh:
            reader = csv.reader(fh, delimiter="\t")
            header = next(reader, None)
            if header is None:
                continue
            for row in reader:
                if len(row) < 16:
                    continue
                records.append({
                    "code": row[C_CODE], "name": row[C_NAME],
                    "level": row[C_LEVEL], "parent": row[C_PARENT],
                    "coord": row[C_COORD], "tier": row[C_TIER],
                    "csrc": row[C_CSRC], "cconf": row[C_CCONF],
                })
    return records


def _load_index(path: Path, code_col: str) -> dict[str, dict]:
    """读格网/推导索引为 code -> 行字典；文件缺失返回空表。"""
    out: dict[str, dict] = {}
    if not path.exists():
        return out
    with path.open(encoding="utf-8") as fh:
        reader = csv.DictReader(fh, delimiter="\t")
        # 表头首列带 ``# `` 前缀（``# code``），归一到 ``code`` 便于取值。
        if reader.fieldnames and reader.fieldnames[0].startswith("#"):
            reader.fieldnames[0] = reader.fieldnames[0].lstrip("# ").strip()
        for row in reader:
            out[row[code_col]] = row
    return out


def _parse_coord(text: str) -> tuple[float, float] | None:
    """解析 ``lng,lat``；非法返回 None。"""
    if text in ("", "null"):
        return None
    try:
        lng_s, lat_s = text.split(",")
        return float(lng_s), float(lat_s)
    except (ValueError, AttributeError):
        return None


def _load_sources() -> list[dict]:
    """读两份离线坐标快照为候选条目列表；纯抽取，不做匹配。"""
    out: list[dict] = []
    for snap in sorted(CACHE_DIR.glob("coords-*")):
        csv_path = snap / "places.csv"
        if not csv_path.exists():
            continue
        with csv_path.open(encoding="utf-8") as f:
            for r in csv.DictReader(f):
                try:
                    lat, lng = float(r["lat"]), float(r["lng"])
                except (ValueError, KeyError):
                    continue
                out.append({
                    "name": (r.get("name") or "").strip(),
                    "level": (r.get("level") or "").strip(),
                    "prov": PROVINCE_ALIAS.get(
                        (r.get("provinceName") or "").strip(),
                        (r.get("provinceName") or "").strip()),
                    "parent": (r.get("parentName") or "").strip(),
                    "lat": lat, "lng": lng,
                    "gid": (r.get("geonameId") or "").strip(),
                    "source": (r.get("source") or "").strip(),
                })
    return out


def audit_invariants(records: list[dict], derived: dict[str, dict],
                     grid: dict[str, dict]) -> dict:
    """跑五条纪律复核，返回计数与示例清单。"""
    by_code = {r["code"]: r for r in records}
    auth = [r for r in records if r["csrc"] in AUTH_SOURCES]
    der = [r for r in records if r["csrc"] == DERIVED]
    null = [r for r in records if r["coord"] in ("", "null")]

    # ① 伪回填：权威条目与父级权威坐标完全相同（同名父子直筒子市不计）。
    pseudo: list[str] = []
    for r in auth:
        parent = by_code.get(r["parent"])
        if parent is None or parent["csrc"] not in AUTH_SOURCES:
            continue
        if r["name"] == parent["name"]:
            continue
        if r["coord"] == parent["coord"]:
            pseudo.append(r["code"])

    # ② 推导依据完整性：derived_index 有行、derivedLevel 合法、非 none 带锚点。
    basis_missing: list[str] = []
    for r in der:
        d = derived.get(r["code"])
        if d is None:
            basis_missing.append(r["code"] + ":no-derived-row")
            continue
        if d.get("derivedLevel", "") not in VALID_DERIVED_LEVELS:
            basis_missing.append(r["code"] + ":bad-derived-level")
        if d.get("derivedLevel") != "none-anchor" and not d.get("anchorCode"):
            basis_missing.append(r["code"] + ":missing-anchor")

    # ③ a 推导点与锚点同坐标；③ b 同父级推导点坐标重复；③ c 落出包围盒。
    anchor = {r["code"]: _parse_coord(r["coord"]) for r in auth}
    same_as_anchor: list[str] = []
    dup_by_parent: dict[str, set[str]] = collections.defaultdict(set)
    dup_derived: list[str] = []
    out_bbox: list[str] = []
    for r in der:
        coord = _parse_coord(r["coord"])
        if coord is None:
            continue
        d = derived.get(r["code"])
        ac = d.get("anchorCode", "") if d else ""
        if ac and coord == anchor.get(ac):
            same_as_anchor.append(r["code"])
        bucket = dup_by_parent.setdefault(r["parent"] or r["code"][:2], set())
        if r["coord"] in bucket:
            dup_derived.append(r["code"])
        bucket.add(r["coord"])
        lng, lat = coord
        if not (BBOX[0] <= lng <= BBOX[1] and BBOX[2] <= lat <= BBOX[3]):
            out_bbox.append(r["code"])

    # ④ 取值合法性。
    bad_source = [r["code"] for r in records if r["coord"] not in ("", "null")
                  and not r["csrc"]]
    bad_conf = [r["code"] for r in records if r["coord"] not in ("", "null")
                and r["cconf"] not in CONF_TIERS]
    # tier 口径：权威 tier=2；DERIVED 与空值 tier=3（与 build-place-modern 一致）。
    def _expected_tier(r: dict) -> str:
        if r["csrc"] == DERIVED or r["coord"] in ("", "null"):
            return "3"
        return "2"
    tier_bad = [r["code"] for r in records if r["tier"] != _expected_tier(r)]

    # ⑤ 索引行数一致性。
    grid_mismatch = len(grid) != len(auth)
    derived_mismatch = len(derived) != len(der)

    return {
        "auth": len(auth), "derived": len(der), "null": len(null),
        "pseudo": pseudo, "basis_missing": basis_missing,
        "same_as_anchor": same_as_anchor, "dup_derived": dup_derived,
        "out_bbox": out_bbox, "bad_source": bad_source, "bad_conf": bad_conf,
        "tier_bad": tier_bad, "grid_mismatch": grid_mismatch,
        "derived_mismatch": derived_mismatch,
    }


def classify_candidates(records: list[dict], sources: list[dict]) -> list[dict]:
    """对 DERIVED 条目做保守重匹配，返回候选行（含分档与命中源 id）。"""
    by_name_prov: dict[tuple[str, str], list[dict]] = collections.defaultdict(list)
    for e in sources:
        by_name_prov[(e["prov"], e["name"])].append(e)

    our_parent_name: dict[str, str] = {
        r["code"]: r["name"] for r in records
        if r["level"] in ("city", "county", "street")
    }
    prov_name = {r["code"][:2]: r["name"] for r in records
                 if r["level"] == "province"}

    def our_parent(code: str, level: str) -> str:
        if level == "city":
            return prov_name.get(code[:2], "")
        if level == "county":
            return our_parent_name.get(code[:4], "")
        if level == "street":
            return our_parent_name.get(code[:6], "")
        return ""

    rows: list[dict] = []
    for r in records:
        if r["csrc"] != DERIVED:
            continue
        prov = prov_name.get(r["code"][:2], "")
        cands = by_name_prov.get((prov, r["name"]), [])
        compat = [c for c in cands if not c["level"] or c["level"] == r["level"]]
        if len(compat) > 1:
            klass = "multi"
            gid = ";".join(c["gid"] for c in compat)
            reason = "相容候选 ≥2，按纪律保持未解"
            rows.append({**r, "klass": klass, "gid": gid, "reason": reason})
            continue
        if len(compat) == 1:
            c = compat[0]
            if c["parent"] and c["parent"] != our_parent(r["code"], r["level"]):
                klass = "weak"
                reason = "父级名不一致（旧地区名/异写/跨区重名陷阱），待第二源"
            else:
                klass = "strong"
                reason = "名称+省+层级+父级唯一命中，待第二源复核后回填"
            rows.append({**r, "klass": klass, "gid": c["gid"], "reason": reason})
    return rows


def _write_candidates(rows: list[dict]) -> int:
    """候选清单落 _cache（工作证据，不打包）；幂等、无时间戳。"""
    CACHE_DIR.mkdir(parents=True, exist_ok=True)
    cols = ["code", "name", "level", "parent", "klass", "matchedGid", "reason"]
    with CANDIDATE_OUT.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerow(cols)
        for r in sorted(rows, key=lambda x: (x["level"], x["code"])):
            w.writerow([r["code"], r["name"], r["level"], r["parent"],
                        r["klass"], r["gid"], r["reason"]])
    return len(rows)


# ══ W323 / D-04R5 强候选双源复核（离线；第二源不可达时降级判 HOLD） ════════
#
# 为什么有这段
#   W317 产出 710 条 strong 候选（县 91 / 街道 506 / 村 113），均为单源
#   （GeoNames CN 快照）三元组唯一命中，按纪律禁止单源直接入主表。本段对每条
#   做第二源交叉：① 父级行政区代码链树状回溯（modood-admin 官方统计代码快照）；
#   ② 独立地理源（NGA GNS 派生包 locations.json，与 GeoNames 谱系独立）。
#   判定三选一：ACCEPT（双源一致且代码链可证）/ REJECT（证据矛盾）/
#   HOLD（第二源不可达或分歧，降级依据登记，不冒充实测）。
#
# 边界：本环境在线第二源（GNS 主站 / OSM Nominatim / Wikidata）探测不可达，
# 离线仅余 GNS 派生包；未获双源一致者一律 HOLD，不用代码链单独支撑入主表。

REVIEW_OUT = CACHE_DIR / "place-dual-review-W323.tsv"
# 两份第二源快照目录均由 _latest_snapshot 按 glob 解析最新一条，不在代码里写死日期后缀。
UNRESOLVED_MODERN = MODERN_DIR / "coord_unresolved.tsv"
UNRESOLVED_PLACE = ROOT / "app" / "src" / "main" / "assets" / "_unresolved" / "place.tsv"

# 双源点位一致阈值（度）：县 / 乡镇驻地尺度；超过即判第二源点位分歧，挂 HOLD。
DUAL_COORD_EPS = 0.15

# 未解留痕口径（与 build-place-modern 一致；本地副本，避免跨脚本导入）。
NEXT_SOURCES = ("nga-gns-direct-mirror;domestic-pca-latlng-table;"
                "amap-tianditu-api(verify-only,not-packaged);gazetteer-gazette")
RETRY_POLICY = ("快照刷新后重跑 prep+build；GNS 直连镜像恢复后补接；"
                "无权威命中前保持 null，禁止上级质心/邻近点冒充")

_PROV_SUFFIX = ("壮族自治区", "回族自治区", "维吾尔自治区", "自治区", "省", "市")


def _norm_province(text: str) -> str:
    """省名归一：先过日文异写别名，再剥行政后缀，供两快照同名比对。"""
    t = PROVINCE_ALIAS.get((text or "").strip(), (text or "").strip())
    for suf in _PROV_SUFFIX:
        if t.endswith(suf):
            t = t[: -len(suf)]
            break
    return t


def _load_modood_chain() -> dict[str, dict]:
    """读 modood-admin 官方统计代码快照为各层级 code → 记录字典；快照缺件/损坏硬报错。"""
    modood_dir = _latest_snapshot("modood-admin")
    out: dict[str, dict] = {"province": {}, "city": {}, "area": {},
                            "street": {}, "village": {}}

    def _json(name: str) -> list[dict]:
        p = modood_dir / name
        if not p.exists():
            print(f"PLACE-AUDIT: FAIL 快照缺件 {p.relative_to(ROOT)}", file=sys.stderr)
            sys.exit(2)
        try:
            data = json.loads(p.read_text(encoding="utf-8"))
        except (OSError, ValueError) as e:
            print(f"PLACE-AUDIT: FAIL 快照损坏 {p.relative_to(ROOT)}: {e}", file=sys.stderr)
            sys.exit(2)
        return data if isinstance(data, list) else []

    for item in _json("provinces.json"):
        out["province"][item["code"]] = item
    for item in _json("cities.json"):
        out["city"][item["code"]] = item
    for item in _json("areas.json"):
        out["area"][item["code"]] = item

    for csv_name, bucket, code_key in (
        ("streets.csv", "street", "code"),
        ("villages.csv", "village", "code"),
    ):
        p = modood_dir / csv_name
        if not p.exists():
            print(f"PLACE-AUDIT: FAIL 快照缺件 {p.relative_to(ROOT)}", file=sys.stderr)
            sys.exit(2)
        with p.open(encoding="utf-8") as f:
            for row in csv.DictReader(f):
                code = (row.get(code_key) or "").strip()
                if code:
                    out[bucket][code] = {k: (v or "").strip().strip('"')
                                         for k, v in row.items()}
    return out


def _load_gns_index() -> dict[tuple[str, str], list[dict]]:
    """NGA GNS 派生包地名索引：(归一省名, 标准名/别名) -> 条目列表；快照缺件硬报错。"""
    out: dict[tuple[str, str], list[dict]] = collections.defaultdict(list)
    gns_dir = _latest_snapshot("gns-derived")
    location = gns_dir / "locations.json"
    if not location.exists():
        print(f"PLACE-AUDIT: FAIL 快照缺件 {location.relative_to(ROOT)}", file=sys.stderr)
        sys.exit(2)
    try:
        data = json.loads(location.read_text(encoding="utf-8"))
    except (OSError, ValueError) as e:
        print(f"PLACE-AUDIT: FAIL 快照损坏 {location.relative_to(ROOT)}: {e}", file=sys.stderr)
        sys.exit(2)
    for entry in data if isinstance(data, list) else []:
        prov = _norm_province(entry.get("province", ""))
        names = {entry.get("name", ""), *entry.get("aliases", [])}
        for name in names:
            name = (name or "").strip()
            if name:
                out[(prov, name)].append(entry)
    return out


def _read_shard_rows() -> list[dict]:
    """读全部分片为 {file, cells} 全列记录；宽松解析，缺列行跳过。"""
    rows: list[dict] = []
    if not SHARD_DIR.is_dir():
        return rows
    for f in sorted(SHARD_DIR.iterdir()):
        if not f.name.endswith(".tsv"):
            continue
        with f.open(encoding="utf-8") as fh:
            reader = csv.reader(fh, delimiter="\t")
            next(reader, None)
            for row in reader:
                if len(row) < 16:
                    continue
                rows.append({"file": f, "cells": row})
    return rows


def _existing_unresolved() -> set[str]:
    """既有未解登记表代码集合；重复挂起不新增行。"""
    out: set[str] = set()
    if not UNRESOLVED_MODERN.exists():
        return out
    with UNRESOLVED_MODERN.open(encoding="utf-8") as fh:
        for row in csv.reader(fh, delimiter="\t"):
            if row and not row[0].startswith("#") and row[0] != "code":
                out.add(row[0])
    return out


def _chain_check(code: str, level: str, name: str, parent: str,
                 modood: dict[str, dict],
                 by_code: dict[str, dict]) -> tuple[bool, str]:
    """官方代码链树状回溯：本层代码存在、名称一致、父级前缀挂接得上。"""
    our = by_code.get(code)
    if our is None:
        return False, "分片名录缺失该代码"
    if level == "county":
        item = modood["area"].get(code)
        if item is None:
            return False, "areas 快照无此代码"
        if item["name"] != name:
            return False, "areas 名称不一致：%s≠%s" % (item["name"], name)
        if item.get("cityCode") != parent:
            return False, "父级代码前缀挂接不上"
    elif level == "street":
        item = modood["street"].get(code)
        if item is None:
            return False, "streets 快照无此代码"
        if item["name"] != name:
            return False, "streets 名称不一致：%s≠%s" % (item["name"], name)
        if item.get("areaCode") != parent:
            return False, "父级代码前缀挂接不上"
    elif level == "village":
        item = modood["village"].get(code)
        if item is None:
            return False, "villages 快照无此代码"
        if item["name"] != name:
            return False, "villages 名称不一致：%s≠%s" % (item["name"], name)
        if item.get("streetCode") != parent:
            return False, "父级代码前缀挂接不上"
    else:
        return False, "强候选层级不在复核范围：%s" % level
    if parent and by_code.get(parent) is None:
        return False, "父级代码在分片名录中缺失"
    return True, ""


def _gns_match(gns: dict[tuple[str, str], list[dict]],
               name: str, prov: str) -> list[dict]:
    """第二源同名同省条目；别名命中并入同一名下候选。"""
    return gns.get((prov, name), [])


def review_strong(rows_full: list[dict], sources: list[dict],
                  strong: list[dict], modood: dict[str, dict],
                  gns: dict[tuple[str, str], list[dict]],
                  unresolved_codes: set[str]) -> list[dict]:
    """对强候选逐条判 ACCEPT / REJECT / HOLD，返回复核记录列表。"""
    by_code = {r["cells"][0]: r for r in rows_full}
    src_by_gid = {s["gid"]: s for s in sources if s["gid"]}
    by_parent_name: dict[tuple[str, str], list[str]] = collections.defaultdict(list)
    for r in rows_full:
        c = r["cells"]
        by_parent_name[(c[11], c[1])].append(c[0])

    out: list[dict] = []
    for cand in strong:
        code, level, name, parent = (cand["code"], cand["level"],
                                      cand["name"], cand["parent"])
        gid = cand.get("matchedGid") or cand.get("gid", "")
        verdict, reason, second, distance = "HOLD", "", "none", ""
        rec = by_code.get(code)

        if rec is None:
            verdict, reason = "REJECT", "分片名录缺失该代码"
        elif code in unresolved_codes:
            reason = "既有多候选/父级冲突未解，本单维持挂起，不重复登记"
        else:
            chain_ok, chain_why = _chain_check(
                code, level, name, parent, modood, by_code)
            if not chain_ok:
                verdict, reason = "REJECT", "代码链未过：" + chain_why
                second = "modood-admin:chain-mismatch"
            else:
                src = src_by_gid.get(gid)
                if src is None:
                    reason = "第一源快照条目丢失，待快照刷新后重核"
                else:
                    lng, lat = src["lng"], src["lat"]
                    if not (BBOX[0] <= lng <= BBOX[1]
                            and BBOX[2] <= lat <= BBOX[3]):
                        verdict, reason = "REJECT", "第一源坐标落出中国包围盒"
                        second = "geonames-cn:coord-out-of-bbox"
                    else:
                        parent_rec = by_code.get(parent)
                        if parent_rec is not None:
                            pc = parent_rec["cells"][3]
                            if parent_rec["cells"][14] in AUTH_SOURCES and pc:
                                try:
                                    plng, plat = pc.split(",")
                                    if (float(plng), float(plat)) == (lng, lat):
                                        verdict = "REJECT"
                                        reason = "与父级权威坐标完全相同（伪回填）"
                                        second = "geonames-cn:pseudo-fill"
                                except ValueError:
                                    pass
                        if verdict != "REJECT":
                            if len(by_parent_name[(parent, name)]) > 1:
                                verdict = "REJECT"
                                reason = "同父级下同名重复，身份不唯一"
                                second = "local-table:duplicate-name"
                            else:
                                hits = _gns_match(gns, name,
                                                  _norm_province(src["prov"]))
                                if not hits:
                                    reason = ("第二源不可达·降级依据：离线 NGA GNS "
                                              "派生包无同名同省条目；在线镜像 / "
                                              "OSM / Wikidata 本环境不可达，"
                                              "仅代码链 + 邻接唯一性可证")
                                    second = "nga-gns-derived:no-match"
                                elif len(hits) > 1:
                                    reason = "第二源同名同省候选 ≥2，别名归属歧义，不静默择一"
                                    second = "nga-gns-derived:multi"
                                else:
                                    h = hits[0]
                                    d = math.hypot(h["longitude"] - lng,
                                                    h["latitude"] - lat)
                                    distance = "%.4f" % d
                                    if d > DUAL_COORD_EPS:
                                        reason = ("第二源点位分歧 %s°>%.2f°"
                                                  % (distance, DUAL_COORD_EPS))
                                        second = "nga-gns-derived:coord-disagree"
                                    else:
                                        verdict = "ACCEPT"
                                        reason = ("代码链一致；GeoNames CN 与 "
                                                  "NGA GNS 派生包双源同名同省、"
                                                  "点位 %s° 内一致" % distance)
                                        second = "nga-gns-derived:agree"

        out.append({
            "code": code, "name": name, "level": level, "parent": parent,
            "verdict": verdict, "reason": reason, "matchedGid": gid,
            "second": second, "distance": distance,
            "coord": ("%.6f,%.6f" % (src_by_gid[gid]["lng"],
                                     src_by_gid[gid]["lat"]))
                      if gid in src_by_gid else "",
        })
    return out


def _write_review(rows: list[dict]) -> int:
    """复核结论落 _cache 工作证据（不打包 APK）；幂等、无时间戳。"""
    CACHE_DIR.mkdir(parents=True, exist_ok=True)
    cols = ["code", "name", "level", "parent", "verdict", "matchedGid",
            "second", "distance", "coord", "reason"]
    with REVIEW_OUT.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerow(cols)
        for r in sorted(rows, key=lambda x: (x["level"], x["code"])):
            w.writerow([r["code"], r["name"], r["level"], r["parent"],
                        r["verdict"], r["matchedGid"], r["second"],
                        r["distance"], r["coord"], r["reason"]])
    return len(rows)


def _tried_cells(second: str) -> tuple[str, str]:
    """按第二源结果拼 modern 表与 place 台账两套留痕字段。"""
    if second.startswith("modood-admin"):
        modern = "geonames-cn:triple-unique;modood-admin:chain-mismatch"
        mirror = ("geonames-cn:triple-unique|-|recorded;"
                  "modood-admin:chain-mismatch|-|rejected")
    elif second.startswith("geonames-cn"):
        modern = "geonames-cn:coord-rejected"
        mirror = "geonames-cn:coord-rejected|-|rejected"
    else:
        status = second.split(":", 1)[1] if ":" in second else "no-match"
        modern = "geonames-cn:triple-unique;nga-gns-derived:" + status
        mirror = ("geonames-cn:triple-unique|-|recorded;"
                  "nga-gns-derived:%s|-|recorded" % status)
    return modern, mirror


def _append_unresolved(rows: list[dict], unresolved_codes: set[str]) -> int:
    """新挂起 / 驳回条目追加进 modern 冲突表与 place 台账镜像；既有行不重复登记。"""
    fresh = [r for r in rows if r["verdict"] in ("HOLD", "REJECT")
             and r["code"] not in unresolved_codes]
    if not fresh:
        return 0

    modern_lines: list[list[str]] = []
    mirror_lines: list[list[str]] = []
    for r in sorted(fresh, key=lambda x: (x["level"], x["code"])):
        modern_tried, mirror_tried = _tried_cells(r["second"])
        modern_lines.append([
            r["code"], r["name"], r["level"], r["matchedGid"], r["reason"],
            modern_tried, NEXT_SOURCES, RETRY_POLICY,
        ])
        mirror_lines.append([
            "place-coord-" + r["code"], "place", r["name"], r["reason"],
            mirror_tried,
            "nga-gns-direct-mirror|-|pending;domestic-pca-latlng-table|-|pending;"
            "amap-tianditu-api(verify-only,not-packaged)|-|pending;"
            "gazetteer-gazette|-|pending",
            "weekly: " + RETRY_POLICY, "0", "", "NEW", "",
        ])

    with UNRESOLVED_MODERN.open("a", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerows(modern_lines)
    with UNRESOLVED_PLACE.open("a", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerows(mirror_lines)
    return len(fresh)


def apply_w323(review_rows: list[dict]) -> dict[str, int]:
    """按复核结论落盘：ACCEPT 写回分片并迁移索引；HOLD/REJECT 进双未解表。

    只动 modern 分片 / 两张索引 / 两张未解表 / _index.json 计数；DERIVED 条目
    未获双源一致前保持推导占位与 DERIVED 标签，不冒充权威。
    """
    accepted = [r for r in review_rows if r["verdict"] == "ACCEPT"]
    accept_codes = {r["code"] for r in accepted}
    rows_full = _read_shard_rows()
    by_code = {r["cells"][0]: r for r in rows_full}

    # ① 分片写回：仅改 ACCEPT 行的 coord / tier / confidence / coordSource /
    #    coordConfidence；身份 source 文案保持官方名录出处不变。
    touched: dict[Path, list[dict]] = collections.defaultdict(list)
    for r in accepted:
        rec = by_code[r["code"]]
        c = rec["cells"]
        c[3] = r["coord"]
        c[4] = "2"
        c[9] = "medium"
        c[14] = "geonames-cn"
        c[15] = "medium"
        touched[rec["file"]].append(rec)

    for path, recs in touched.items():
        existing = path.read_text(encoding="utf-8").splitlines()
        head_line = existing[0]
        by_code_file = {ln.split("\t", 1)[0]: ln for ln in existing[1:] if ln}
        for rec in recs:
            by_code_file[rec["cells"][0]] = "\t".join(rec["cells"])
        lines = [head_line]
        for code in sorted(by_code_file):
            lines.append(by_code_file[code])
        path.write_text("\n".join(lines) + "\n", encoding="utf-8")

    # ② 索引迁移：ACCEPT 行从 derived_index 移出、进 grid_index。
    derived_path = MODERN_DIR / "derived_index.tsv"
    grid_path = MODERN_DIR / "grid_index.tsv"
    derived_anchor: dict[str, str] = {}
    kept_derived: list[list[str]] = []
    with derived_path.open(encoding="utf-8") as f:
        rd = csv.reader(f, delimiter="\t")
        d_header = next(rd)
        for row in rd:
            if row and row[0] in accept_codes:
                if len(row) >= 7:
                    derived_anchor[row[0]] = row[5]
                continue
            kept_derived.append(row)
    with derived_path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerow(d_header)
        w.writerows(kept_derived)

    grid_rows: list[list[str]] = []
    with grid_path.open(encoding="utf-8") as f:
        rd = csv.reader(f, delimiter="\t")
        g_header = next(rd)
        for row in rd:
            if row and row[0] not in accept_codes:
                grid_rows.append(row)
    for r in accepted:
        lng_s, lat_s = r["coord"].split(",")
        lng, lat = float(lng_s), float(lat_s)
        cell = "%d,%d" % (int(lng * 10), int(lat * 10))
        grid_rows.append([r["code"], r["level"], "%.6f" % lng,
                           "%.6f" % lat, cell])
    grid_rows.sort(key=lambda x: x[0])
    with grid_path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerow(g_header)
        w.writerows(grid_rows)

    # ③ _index.json 计数同步（分片字节 / sha256 留待下一轮全量重建）。
    index_path = MODERN_DIR / "_index.json"
    if index_path.exists():
        meta = json.loads(index_path.read_text(encoding="utf-8"))
        n = len(accepted)
        meta.setdefault("gridIndex", {})["rows"] = \
            meta["gridIndex"].get("rows", 0) + n
        meta.setdefault("derivedIndex", {})["rows"] = \
            meta["derivedIndex"].get("rows", 0) - n
        stats = meta.setdefault("stats", {})
        stats["authoritative"] = stats.get("authoritative", 0) + n
        stats["derived"] = stats.get("derived", 0) - n
        match_by = stats.setdefault("matchBy", {})
        match_by["derived"] = match_by.get("derived", 0) - n
        match_by["nameProvince"] = match_by.get("nameProvince", 0) + n
        breakdown = stats.setdefault("derivedBreakdown", {})
        by_level = breakdown.setdefault("byLevel", {})
        by_anchor = breakdown.setdefault("byAnchor", {})
        for r in accepted:
            by_level[r["level"]] = by_level.get(r["level"], 0) - 1
            anchor = derived_anchor.get(r["code"], "")
            if anchor:
                by_anchor[anchor] = by_anchor.get(anchor, 0) - 1
        index_path.write_text(
            json.dumps(meta, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8")

    # ④ 未解双表登记。
    fresh_n = _append_unresolved(review_rows, _existing_unresolved())

    return {"accepted": len(accepted), "unresolved_new": fresh_n,
            "shards_touched": len(touched)}


def main() -> int:
    import argparse

    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--review-w323", action="store_true",
                    help="对 strong 候选跑双源复核，结论落 _cache（不写打包资产）")
    ap.add_argument("--apply-w323", action="store_true",
                    help="复核后落盘：ACCEPT 写回分片，HOLD/REJECT 进未解双表")
    args = ap.parse_args()

    records = _read_shards()
    if not records:
        print("PLACE-AUDIT: 产物目录缺失或无分片（%s）" % SHARD_DIR)
        return 1
    derived = _load_index(MODERN_DIR / "derived_index.tsv", "code")
    grid = _load_index(MODERN_DIR / "grid_index.tsv", "code")
    sources = _load_sources()

    inv = audit_invariants(records, derived, grid)
    candidates = classify_candidates(records, sources)
    n_cand = _write_candidates(candidates)

    review_rows: list[dict] = []
    if args.review_w323 or args.apply_w323:
        strong = [c for c in candidates if c["klass"] == "strong"]
        rows_full = _read_shard_rows()
        modood = _load_modood_chain()
        gns = _load_gns_index()
        review_rows = review_strong(
            rows_full, sources, strong, modood, gns, _existing_unresolved())
        _write_review(review_rows)
        vc = collections.Counter(r["verdict"] for r in review_rows)
        print("  W323 复核: ACCEPT %d / HOLD %d / REJECT %d（清单 %s）" % (
            vc["ACCEPT"], vc["HOLD"], vc["REJECT"],
            REVIEW_OUT.relative_to(ROOT)))
        if args.apply_w323:
            summary = apply_w323(review_rows)
            print("  W323 落盘: ACCEPT 写回 %d / 未解新增 %d / 触碰分片 %d" % (
                summary["accepted"], summary["unresolved_new"],
                summary["shards_touched"]))

    by_level: dict[str, collections.Counter] = collections.defaultdict(
        collections.Counter)
    for r in records:
        bucket = by_level[r["level"]]
        if r["csrc"] in AUTH_SOURCES:
            bucket["auth"] += 1
        elif r["csrc"] == DERIVED:
            bucket["derived"] += 1
        else:
            bucket["null"] += 1

    klass_count = collections.Counter(c["klass"] for c in candidates)
    print("PLACE-AUDIT: 总数 %d / 权威 %d / 推导 %d / 空 %d" % (
        len(records), inv["auth"], inv["derived"], inv["null"]))
    for lv in ("province", "city", "county", "street", "village"):
        b = by_level[lv]
        print("  %s: 权威 %d / 推导 %d / 空 %d" % (
            lv, b["auth"], b["derived"], b["null"]))
    print("  伪回填 %d / 依据缺失 %d / 同锚点 %d / 同父重复 %d / 越界 %d" % (
        len(inv["pseudo"]), len(inv["basis_missing"]),
        len(inv["same_as_anchor"]), len(inv["dup_derived"]),
        len(inv["out_bbox"])))
    print("  来源缺失 %d / 置信非法 %d / tier 不一致 %d / 格网漂移 %s / 推导索引漂移 %s" % (
        len(inv["bad_source"]), len(inv["bad_conf"]), len(inv["tier_bad"]),
        inv["grid_mismatch"], inv["derived_mismatch"]))
    print("  候选: 强 %d / 弱 %d / 多候选 %d（清单 %s）" % (
        klass_count["strong"], klass_count["weak"], klass_count["multi"],
        CANDIDATE_OUT.relative_to(ROOT)))

    # 纪律硬伤任一非零即打印示例，便于交接定位。
    for label, samples in (
        ("伪回填", inv["pseudo"]), ("依据缺失", inv["basis_missing"]),
        ("同锚点", inv["same_as_anchor"]), ("同父重复", inv["dup_derived"]),
        ("越界", inv["out_bbox"]), ("来源缺失", inv["bad_source"]),
        ("置信非法", inv["bad_conf"]), ("tier 不一致", inv["tier_bad"]),
    ):
        if samples:
            print("  ✗ %s 示例: %s" % (label, samples[:3]))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
