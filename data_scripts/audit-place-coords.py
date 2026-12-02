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
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MODERN_DIR = ROOT / "app" / "src" / "main" / "assets" / "map" / "modern"
SHARD_DIR = MODERN_DIR / "shards"
CACHE_DIR = ROOT / "data_scripts" / "_cache"
CANDIDATE_OUT = CACHE_DIR / "place-upgrade-candidates.tsv"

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


def main() -> int:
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
