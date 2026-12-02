#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""战役 center 坐标回填器（纯标准库、离线、幂等）。

为什么:
  map/campaigns/ 中 center=null 的战役需要可复算、可回源的经纬回填。
  口径照 build-campaigns.py --check：center=[经度, 纬度]，中国包围盒
  73—135 / 18—54，世界 -180—180 / -90—90；null 时须保留 centerName。

方法分级（method 列，证据表 center_evidence.tsv 逐行留痕）:
  ancient-mileage-offset  古地名命中 ancient_places.tsv，其上级命中现代基准点，
                          按「1 古里 ≈ 0.42 km」+ 方位推算偏移；多里程取中位数降档。
  ancient-anchor          古地名上级命中现代基准点，但里程缺失，只落基准点概位。
  modern-county-seat      括注今地县/市命中 modern 分片，落县/市治所概位；
                          方位记入证据行，无里程不做线性偏移。
  modern-direct           战役古名本身在 modern 表有同名条目，直接取其坐标。

换算依据:
  1 古里 = 0.42 km（唐宋里折今公里保守取短里；不确定度 ±20%，道路里与直线里
  未甄别，故偏移点一律按概位对待）。纬度 1° ≈ 111.32 km；经度 1° 按
  111.32·cos(基准纬度) 收缩；八到方位四分向量等权分解。

适用:
  python3 data_scripts/backfill-campaign-coords.py            回填 null 战役并落证据表
  python3 data_scripts/backfill-campaign-coords.py --check    只统计不写盘
  python3 data_scripts/backfill-campaign-coords.py --report  打印分类计数（供报告引用）

红线:
  只读 map/ancient/、map/modern/；只写 map/campaigns/ 的 center 字段与新增
  center_evidence.tsv；不改战役其它字段，不跑 data-manifest.py --update，
  不联网，不本地编译，不做 git 写。
"""

from __future__ import annotations

import argparse
import csv
import glob
import json
import math
import os
import re
import statistics
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAMPAIGN_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "campaigns")
ANCIENT_TSV = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "ancient",
                           "ancient_places.tsv")
MODERN_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "modern")
EVIDENCE_TSV = os.path.join(CAMPAIGN_DIR, "center_evidence.tsv")

# 换算系数与地球尺度（公里制，WGS-84 球面近似）。
KM_PER_LI = 0.42
LAT_DEG_KM = 111.32

# 中国包围盒（与 build-campaigns.py / check-data-contract.py 同口径）。
LNG_MIN, LNG_MAX = 73.0, 135.0
LAT_MIN, LAT_MAX = 18.0, 54.0

PROV_CODE = {
    "北京": "11", "天津": "12", "河北": "13", "山西": "14", "内蒙古": "15",
    "辽宁": "21", "吉林": "22", "黑龙江": "23", "江苏": "32", "浙江": "33",
    "安徽": "34", "福建": "35", "江西": "36", "山东": "37", "河南": "41",
    "湖北": "42", "湖南": "43", "广东": "44", "广西": "45", "海南": "46",
    "重庆": "50", "四川": "51", "贵州": "52", "云南": "53", "西藏": "54",
    "陕西": "61", "甘肃": "62", "青海": "63", "宁夏": "64", "新疆": "65",
}
# 域外/直辖前缀：不进省码过滤，直接作为区域标签。
FOREIGN_PREFIX = ["哈萨克斯坦", "蒙古国", "朝鲜", "韩国", "南京", "北京"]

DIRS = ["东北", "西北", "东南", "西南", "东", "西", "南", "北"]
DIR_VEC = {
    "东": (1.0, 0.0), "西": (-1.0, 0.0), "南": (0.0, -1.0), "北": (0.0, 1.0),
    "东北": (math.sqrt(2) / 2, math.sqrt(2) / 2),
    "西北": (-math.sqrt(2) / 2, math.sqrt(2) / 2),
    "东南": (math.sqrt(2) / 2, -math.sqrt(2) / 2),
    "西南": (-math.sqrt(2) / 2, -math.sqrt(2) / 2),
}

SUFFIX = ("县", "市", "区", "旗", "州", "郡")
# 面状/河段/湖山泛指尾词（复合尾词；单字山/河/湖留到 lookup 落空后再判，
# 避免把潜山、华阴这类县名尾字误剥）。
REGION_TAIL = ("一带", "境内", "北岸", "南岸", "入海口", "长江岸", "门外", "附近",
               "以西", "以南", "以北", "以东", "沿岸", "河段", "高原", "走廊",
               "太湖", "黄河", "丹水", "洮河", "潍河", "渭河")
# 面状地理通名后缀：lookup 落空后命中即判无定点。
REGION_SUFFIX = ("山", "河", "湖", "沟", "原", "川", "泽", "海", "套")
LEVEL_RANK = {"province": 0, "city": 1, "county": 2, "street": 3, "village": 4,
              "PPL": 5, "P": 5, "settlement": 2}


def base_name(name: str) -> str:
    """去区划后缀，供同名归并比对；不改动原键。"""
    for s in SUFFIX:
        if name.endswith(s) and len(name) > 1:
            return name[:-1]
    return name


# ---------------------------------------------------------------------------
# 底表装载（只读）
# ---------------------------------------------------------------------------

def load_ancient() -> dict[str, list[dict]]:
    """古地名方位里程表：键 = place；同名多地按 book+line 保留多行。"""
    out: dict[str, list[dict]] = {}
    with open(ANCIENT_TSV, encoding="utf-8") as fh:
        for row in csv.DictReader(fh, delimiter="\t"):
            out.setdefault(row["place"], []).append(row)
    return out


def _add_modern(index: dict[str, list[dict]], name: str, coord: str,
                source: str, level: str, code: str,
                coord_source: str, coord_conf: str) -> None:
    if not name or not coord:
        return
    # DERIVED-low 在乡镇/村级是环上均匀落位的占位点，不作基准点；
    # 省/市/县级 DERIVED 仍为治所概位，保留并在置信度上降档。
    if coord_source == "DERIVED" and coord_conf == "low" and \
            level in ("street", "village", "PPL", "P"):
        return
    parts = coord.split(",")
    if len(parts) != 2:
        return
    try:
        lng, lat = float(parts[0]), float(parts[1])
    except ValueError:
        return
    entry = {"name": name.strip(), "coord": (lng, lat), "source": source,
             "level": level, "code": code}
    for key in (entry["name"], base_name(entry["name"])):
        index.setdefault(key, []).append(entry)


def load_modern() -> dict[str, list[dict]]:
    """现代坐标底表：CN 到村分片 + world_adm1 + world_shards + 合并世界地名。"""
    index: dict[str, list[dict]] = {}
    for path in glob.glob(os.path.join(MODERN_DIR, "shards", "CN-*.tsv")):
        with open(path, encoding="utf-8") as fh:
            for row in csv.DictReader(fh, delimiter="\t"):
                code = row.get("# code") or row.get("code", "")
                _add_modern(index, row.get("name", ""), row.get("coord", ""),
                            "CN-shard", row.get("level", ""), code,
                            row.get("coordSource", ""), row.get("coordConfidence", ""))
    adm1 = os.path.join(MODERN_DIR, "world_adm1.tsv")
    if os.path.exists(adm1):
        with open(adm1, encoding="utf-8") as fh:
            for row in csv.DictReader(fh, delimiter="\t"):
                _add_modern(index, row.get("name", ""), row.get("coord", ""),
                            "world_adm1", row.get("level", ""), "",
                            row.get("coordSource", ""), row.get("coordConfidence", ""))
    for path in glob.glob(os.path.join(MODERN_DIR, "world_shards", "WW-*.tsv")):
        with open(path, encoding="utf-8") as fh:
            for row in csv.DictReader(fh, delimiter="\t"):
                _add_modern(index, row.get("name", ""), row.get("coord", ""),
                            "world_shard", row.get("level", ""), "",
                            row.get("coordSource", ""), row.get("coordConfidence", ""))
    merged = os.path.join(MODERN_DIR, "world_places_merged.tsv")
    if os.path.exists(merged):
        with open(merged, encoding="utf-8") as fh:
            for row in csv.DictReader(fh, delimiter="\t"):
                _add_modern(index, row.get("name_zh", ""),
                            f"{row.get('lon', '')},{row.get('lat', '')}",
                            "world_merged", row.get("kind", ""), "",
                            row.get("source", ""), row.get("confidence", ""))
    return index


# ---------------------------------------------------------------------------
# 括注解析
# ---------------------------------------------------------------------------

def split_center_name(center_name: str) -> tuple[str, str]:
    """「古名（今地括注）」→ (古名, 括注)；无括注返回 (原名, '')。"""
    m = re.match(r"^([^（(]+)[（(](.*?)[）)]", center_name or "")
    if m:
        return m.group(1).strip(), m.group(2).strip()
    return (center_name or "").strip(), ""


def parse_descriptor(desc: str) -> dict:
    """解析今地括注：区域前缀、地名候选、尾方位、是否面状泛指。

    返回 region（省/国/直辖）、tokens（全词 → 剥方位词，按优先级排列）、
    direction、region_flag（面状/多点无定点）。地名尾字可能恰为南/东等
    方位字（如济南），故先拿全词查，落空再剥尾方位兜底。
    """
    s = re.sub(r"^今", "", desc or "").strip()
    region = ""
    for prov in sorted(PROV_CODE, key=len, reverse=True):
        if s.startswith(prov):
            region, s = prov, s[len(prov):]
            break
    if not region:
        for pref in FOREIGN_PREFIX:
            if s.startswith(pref):
                region, s = pref, s[len(pref):]
                break

    region_flag = any(t in s for t in ("—", "-", "、", "高原", "走廊", "沿岸", "河段"))
    token = s
    for tail in REGION_TAIL:
        if token.endswith(tail):
            token = token[:-len(tail)]
            region_flag = True
    token = token.strip("、—-/ 　")

    direction = ""
    token_no_dir = token
    for d in DIRS:  # 最长方向词优先
        if token.endswith(d) and len(token) > len(d) + 1:
            direction, token_no_dir = d, token[:-len(d)]
            break

    tokens: list[str] = []
    for cand in (token, token_no_dir):
        cand = cand.strip("、—-/ 　")
        if cand and cand not in tokens:
            tokens.append(cand)
    # 「荥阳汜水镇」类市县连用：后缀镇/村候选兜底。
    if len(token) > 3:
        for cand in (token[2:], token[:2]):
            if cand not in tokens:
                tokens.append(cand)
    return {"region": region, "tokens": tokens, "direction": direction,
            "region_flag": region_flag, "raw": desc or ""}


WORLD_SOURCES = {"world_merged", "world_shard", "world_adm1"}
FOREIGN_REGION = {"韩国", "朝鲜", "蒙古国", "哈萨克斯坦"}
# 古名直查只接受城镇以上层级；村/街道同名不作基准点。
DIRECT_LEVELS = {"province", "city", "county", "settlement"}


def lookup(index: dict[str, list[dict]], token: str, region: str,
           source_filter: set[str] | None = None,
           level_gate: set[str] | None = None
           ) -> tuple[dict | None, str]:
    """按地名候选查现代基准点。返回 (条目, 状态)；状态 ok / multi / miss。"""
    if not token:
        return None, "miss"
    cands = list(index.get(token, []))
    if not any(c["name"] == token for c in cands):
        cands += index.get(base_name(token), [])
    if source_filter:
        cands = [c for c in cands if c["source"] in source_filter]
    if level_gate:
        cands = [c for c in cands if c["level"] in level_gate]
    if not cands:
        return None, "miss"
    if region in PROV_CODE:
        code = PROV_CODE[region]
        same = [c for c in cands if c["code"].startswith(code)]
        if same:
            cands = same
    # 按层级排序后，只在最高层级内判多值；县治与下辖镇同存不冲突。
    cands = sorted(cands, key=lambda c: LEVEL_RANK.get(c["level"], 9))
    top_level = cands[0]["level"]
    uniq: dict[tuple[float, float], dict] = {}
    for c in cands:
        if c["level"] != top_level:
            break
        uniq.setdefault(c["coord"], c)
    if len(uniq) > 1:
        return None, "multi"
    return cands[0], "ok"


# ---------------------------------------------------------------------------
# 解算
# ---------------------------------------------------------------------------

def offset_coord(base: tuple[float, float], li: float, direction: str
                 ) -> tuple[float, float]:
    """按古里 + 八到方位从基准点推算近似点；经度按基准纬度收缩。"""
    lng0, lat0 = base
    dist_km = li * KM_PER_LI
    vx, vy = DIR_VEC.get(direction, (0.0, 0.0))
    d_lat = vy * dist_km / LAT_DEG_KM
    lng_km = LAT_DEG_KM * math.cos(math.radians(lat0))
    d_lng = vx * dist_km / lng_km if lng_km > 1 else 0.0
    return round(lng0 + d_lng, 5), round(lat0 + d_lat, 5)


def in_bounds(coord: tuple[float, float], world: bool) -> bool:
    lng, lat = coord
    if world:
        return -180.0 <= lng <= 180.0 and -90.0 <= lat <= 90.0
    return LNG_MIN <= lng <= LNG_MAX and LAT_MIN <= lat <= LAT_MAX


def resolve(doc: dict, ancient: dict, modern: dict) -> dict:
    """单场解算。返回 dict：status(ok/null)、coord、method、confidence、证据字段、原因。"""
    cid = doc["id"]
    focus = doc.get("terrainFocus") or {}
    center_name = focus.get("centerName") or ""
    ancient_name, desc_raw = split_center_name(center_name)
    desc = parse_descriptor(desc_raw)
    world = doc.get("dir") == "world"
    foreign = desc["region"] in FOREIGN_REGION
    src_filter = WORLD_SOURCES if foreign else None

    anc_rows = ancient.get(ancient_name, [])

    # 多点并列（「沈阳、辽阳」）不造单点，记多值矛盾。
    if "、" in desc_raw:
        return {"status": "null", "reason": "多值矛盾", "slug": cid,
                "place": ancient_name}

    base_entry: dict | None = None
    base_via = ""
    base_kind = ""  # parent / descriptor / direct / municipality
    parent_row: dict | None = None

    # 1) 古表路线：上级 → 现代基准点；异省同名郡名拒收（同名多地不合并）。
    for row in anc_rows:
        parent = row.get("上级", "")
        if not parent:
            continue
        entry, status = lookup(modern, parent, desc["region"],
                               source_filter=src_filter)
        if status != "ok":
            continue
        if desc["region"] in PROV_CODE and entry["code"] and \
                not entry["code"].startswith(PROV_CODE[desc["region"]]):
            continue
        base_entry, base_via, base_kind, parent_row = entry, parent, "parent", row
        break

    # 2) 括注今地县/市 → 现代基准点；直辖市名兜底。
    if base_entry is None:
        for token in desc["tokens"]:
            entry, status = lookup(modern, token, desc["region"],
                                   source_filter=src_filter)
            if status == "ok":
                base_entry, base_via, base_kind = entry, token, "descriptor"
                break
            if status == "multi":
                return {"status": "null", "reason": "多值矛盾", "slug": cid,
                        "place": ancient_name}
    if base_entry is None and desc["region"] in ("北京", "南京"):
        entry, status = lookup(modern, desc["region"], desc["region"],
                                source_filter=src_filter)
        if status == "ok":
            base_entry, base_via, base_kind = entry, desc["region"], "municipality"

    # 3) 古名同名直查现代表（仅城镇以上层级）。
    if base_entry is None:
        entry, status = lookup(modern, ancient_name, desc["region"],
                                source_filter=src_filter,
                                level_gate=DIRECT_LEVELS)
        if status == "ok":
            base_entry, base_via, base_kind = entry, ancient_name, "direct"
        elif status == "multi":
            return {"status": "null", "reason": "多值矛盾", "slug": cid,
                    "place": ancient_name}

    if base_entry is None:
        # 分类：面状泛指 / 无基准点 / 无同名 / 里程缺失。
        region_suffix = any(t.endswith(x) for t in desc["tokens"]
                            for x in REGION_SUFFIX)
        if desc["region_flag"] or not desc["tokens"] or region_suffix or foreign:
            reason = "无基准点"
        elif anc_rows:
            reason = "里程缺失" if any(r["里程里"] for r in anc_rows) else "无基准点"
        else:
            reason = "无同名"
        return {"status": "null", "reason": reason, "slug": cid,
                "place": ancient_name}

    # 里程与方位（古表行优先；缺则取括注方位）。
    miles_rows = [r for r in anc_rows if r.get("里程里")]
    direction = desc["direction"]
    miles_val = ""
    method = "modern-county-seat"
    confidence = "medium" if base_entry["level"] in ("city", "county", "settlement") else "low"
    if base_entry["source"] == "CN-shard" and \
            base_entry["level"] in ("street", "village"):
        confidence = "low"

    coord = base_entry["coord"]
    if base_kind == "parent":
        li_list = [int(r["里程里"]) for r in miles_rows if r["里程里"].isdigit()]
        # A1 四至八到为邻州间相对里程，可线性偏移；A2 县条目方位是县相对郡治
        # 的位置，郡治与今县治概位重合，再偏移属重复计数，只落锚点概位。
        can_offset = parent_row is not None and parent_row.get("句式") == "A1"
        if li_list and can_offset:
            med = statistics.median(li_list)
            miles_val = str(int(med))
            # 多值里程矛盾（极差 > 中位数 30%）取中位数并降档。
            conflict = len(li_list) > 1 and \
                (max(li_list) - min(li_list)) / med > 0.30
            if not direction:
                direction = miles_rows[0].get("方位", "")
            coord = offset_coord(base_entry["coord"], med, direction)
            method = "ancient-mileage-offset"
            confidence = "low" if conflict else "medium"
        else:
            method = "ancient-anchor"
            confidence = "low"
    elif miles_rows:
        # 基准点来自括注县治：古表里程只作旁证，不做偏移。
        miles_val = ";".join(r["里程里"] for r in miles_rows)
        if not direction:
            direction = miles_rows[0].get("方位", "")
        confidence = "low"
    elif base_kind == "direct":
        method = "modern-direct"

    coord = (round(coord[0], 5), round(coord[1], 5))
    if not in_bounds(coord, world):
        return {"status": "null", "reason": "无基准点", "slug": cid,
                "place": ancient_name}

    src = (doc.get("sources") or [{}])[0]
    return {
        "status": "ok", "slug": cid, "place": ancient_name,
        "base_name": base_via, "base_coord": base_entry["coord"],
        "source_table": base_entry["source"],
        "textbook": src.get("book", ""), "line": src.get("line") or "",
        "miles": miles_val, "direction": direction,
        "coord": coord, "method": method, "confidence": confidence,
    }


# ---------------------------------------------------------------------------
# 落盘
# ---------------------------------------------------------------------------

EVIDENCE_HEADER = ["slug", "place", "基准点", "基准坐标", "textbook", "line",
                   "古里", "方位", "推算坐标", "method", "confidence"]


def evidence_row(res: dict) -> list[str]:
    return [
        res["slug"], res["place"], res["base_name"],
        f"{res['base_coord'][0]},{res['base_coord'][1]}",
        res["textbook"], str(res["line"]), res["miles"], res["direction"],
        f"{res['coord'][0]},{res['coord'][1]}", res["method"], res["confidence"],
    ]


def write_json(doc: dict, path: str) -> None:
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(doc, fh, ensure_ascii=False, indent=1)
        fh.write("\n")


def load_existing_evidence() -> dict[str, list[str]]:
    """读取既有证据行（二跑幂等：已回填场不丢证据）。"""
    rows: dict[str, list[str]] = {}
    if not os.path.exists(EVIDENCE_TSV):
        return rows
    with open(EVIDENCE_TSV, encoding="utf-8") as fh:
        for line in fh:
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            parts = line.split("\t")
            if parts:
                rows[parts[0]] = parts
    return rows


def main() -> int:
    ap = argparse.ArgumentParser(description="战役 center 坐标回填器")
    ap.add_argument("--check", action="store_true", help="只统计不写盘")
    ap.add_argument("--report", action="store_true", help="打印分类计数")
    args = ap.parse_args()

    ancient = load_ancient()
    modern = load_modern()
    existing = load_existing_evidence()

    results: list[dict] = []
    evidence: list[dict] = []
    json_paths = sorted(glob.glob(os.path.join(CAMPAIGN_DIR, "*.json")))
    for path in json_paths:
        with open(path, encoding="utf-8") as fh:
            doc = json.load(fh)
        focus = doc.get("terrainFocus") or {}
        stored = focus.get("center")
        res = resolve(doc, ancient, modern)
        results.append(res)

        if stored is None:
            if res["status"] == "ok":
                # 本轮新回填：落 center 并登记证据。
                evidence.append(res)
                if not args.check:
                    doc["terrainFocus"]["center"] = list(res["coord"])
                    write_json(doc, path)
        elif res["slug"] in existing:
            # 既往轮次本工具回填：证据行按确定性解算重建，坐标与落盘件核对一致。
            # 既有批次坐标不进本表（证据归属以证据台账为准，不按坐标相似反推）。
            evidence.append(res)

    filled = [r for r in results if r["status"] == "ok"]
    nulls = [r for r in results if r["status"] == "null"]
    by_reason: dict[str, int] = {}
    for r in nulls:
        by_reason[r["reason"]] = by_reason.get(r["reason"], 0) + 1
    by_table: dict[str, int] = {}
    for r in evidence:
        by_table[r["source_table"]] = by_table.get(r["source_table"], 0) + 1

    if not args.check:
        # 证据表：确定序、无时间戳，连跑两次字节不变。
        lines = ["# " + "\t".join(EVIDENCE_HEADER)]
        for res in sorted(evidence, key=lambda r: r["slug"]):
            lines.append("\t".join(evidence_row(res)))
        with open(EVIDENCE_TSV, "w", encoding="utf-8") as fh:
            fh.write("\n".join(lines) + "\n")

    print(f"BACKFILL: 回填 {len(evidence)} / 仍 null {len(nulls)} / 待补总计 {len(results)}")
    print("NULL-REASON: " + "；".join(f"{k} {v}" for k, v in sorted(by_reason.items())))
    print("BASE-TABLE: " + "；".join(f"{k} {v}" for k, v in sorted(by_table.items())))
    if args.report:
        for r in sorted(results, key=lambda r: r["slug"]):
            if r["status"] == "ok":
                print(f"OK\t{r['slug']}\t{r['method']}\t{r['source_table']}\t"
                      f"{r['coord'][0]},{r['coord'][1]}\t{r['confidence']}")
            else:
                print(f"NULL\t{r['slug']}\t{r['reason']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
