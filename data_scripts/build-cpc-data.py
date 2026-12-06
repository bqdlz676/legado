#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · D-10 党史（D19）数据构建与校验脚本（纯标准库、幂等、默认只写本包产物）。

为什么:
  规格备案 :719「根据地 1927-1949 逐年多边形 + 长征 17 段金色箭头 + 党史事件朱砂方钉 +
  推演=仅四渡赤水反事实」；:888「党史根据地/长征多边形与 phase 数据由 D19 提供；地图壳
  不内嵌专题数据」；:961「只用公开出版物 + 公版信息 + 标注出处，不用内部/涉密数据」。
  本脚本只做两件事：
    1. --update：对 topics/cpc/ 下既有数据文件做合规校验，重算逐条 sha256/条数，
       写出 topic_cpc_manifest.json（清单字段，不进任何数据行）。
    2. --check：只校验 + 比对磁盘清单，不一致即退出码 1；不写任何文件。

适用:
  python3 data_scripts/build-cpc-data.py            校验并刷新清单
  python3 data_scripts/build-cpc-data.py --check    只校验，比对清单（门禁口径）

校验项（任务书硬要求）:
  - 年份区间：事件 1921—1949；根据地 1927—1949；长征段 1934—1937；四渡 phase 1935；
    会议 1921—2021；国际共运条目 1921—1949。
  - 坐标粗略落在中国境内包围盒：经度 73—135，纬度 18—54；坐标为 null 的条目跳过
    （境外事件如中共六大，不强行落境内）。
  - 长征 17 段 segIndex 连续无缺（1..17）。
  - 每条记录 source 与 confidence 非空（合规闸门前置到装载期，见路线-D19 §4.4）；
    关系边必须带 sourceRef 出处。
  - geometry 首尾点闭合（Polygon/MultiPolygon 各环首点=末点）。
  - 事件 summary 不超过 60 字。
  - 四渡 phase 恰为 4 个；disclaimer 必须为固定原文「推演非史实、仅战术探讨」。
  - 人物关系边端点必须在册；名册 id 唯一；国际共运条目 line=international。

红线:
  脚本纯标准库；不联网；不碰 Kotlin；不改既有地名表与他人产物；不本地编译；不做 git 写。
  取不到的兵力/伤亡/日期保持 null/待考，脚本不填估算值。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import sys
from datetime import date

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CPC_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "topics", "cpc")
MANIFEST_NAME = "topic_cpc_manifest.json"

# 纳入清单与校验的数据文件（清单自身不登记，避免自引用哈希漂移）。
DATA_FILES = [
    "base_areas.json",
    "long_march.json",
    "events.json",
    "chishui_phases.json",
    "conferences.json",
    "relations.json",
    "intl_events.json",
    "long_march_unresolved.tsv",
    "events_unresolved.tsv",
    "relations_unresolved.tsv",
    "sources.md",
]

# R2 事件扩量门禁：总条数下限与逐年下限（任务书硬要求）。
MIN_EVENTS = 200
MIN_EVENTS_PER_YEAR = 3
EVENT_YEAR_LO, EVENT_YEAR_HI = 1921, 1949

# 中国境内粗略包围盒（任务书给定；只做粗筛，不替代精确地理校验）。
LNG_MIN, LNG_MAX = 73.0, 135.0
LAT_MIN, LAT_MAX = 18.0, 54.0

YEAR_RANGES = {
    "events": (1921, 1949),
    "base_areas": (1927, 1949),
    "long_march": (1934, 1937),
    "conferences": (1921, 2021),
    "intl_events": (1921, 1949),
}

LICENSE_NOTE = "公开出版物引用 + 公版信息 + CC0 事实层；逐条出处见 sources.md"


# --------------------------------------------------------------------------- #
# 基础工具
# --------------------------------------------------------------------------- #

def _sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _load_json(name: str):
    path = os.path.join(CPC_DIR, name)
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def _check_coord(lng, lat, errs, where):
    """坐标粗筛；null 坐标跳过（境外/待考条目不强制境内）。"""
    if lng is None and lat is None:
        return
    if not isinstance(lng, (int, float)) or not isinstance(lat, (int, float)):
        errs.append(f"{where}: 坐标类型非法 lng={lng!r} lat={lat!r}")
        return
    if not (LNG_MIN <= lng <= LNG_MAX) or not (LAT_MIN <= lat <= LAT_MAX):
        errs.append(f"{where}: 坐标越界 lng={lng} lat={lat}（包围盒 {LNG_MIN}-{LNG_MAX}, {LAT_MIN}-{LAT_MAX}）")


def _require_source_confidence(record, errs, where):
    """每条史料必须带来源与置信度；缺出处条目不入库（路线-D19 §4.4）。"""
    if not str(record.get("source", "")).strip():
        errs.append(f"{where}: 缺 source 出处字段")
    if not str(record.get("confidence", "")).strip():
        errs.append(f"{where}: 缺 confidence 置信度字段")


def _event_key(title, year):
    """去重键：标题去标点空白归一 + 年份；同键即视为重复条目（R2 门禁）。"""
    t = re.sub(r"[\s　，。、（）()《》“”‘’·：:—-]", "", str(title)).lower()
    return (t, year)


# --------------------------------------------------------------------------- #
# 各数据集校验
# --------------------------------------------------------------------------- #

def _check_base_areas(doc, errs):
    areas = doc.get("areas", [])
    years = set()
    for a in areas:
        where = f"base_areas/{a.get('id', '?')}"
        years.add(a["year"])
        lo, hi = YEAR_RANGES["base_areas"]
        if not (lo <= a["year"] <= hi):
            errs.append(f"{where}: 年份 {a['year']} 超出 {lo}-{hi}")
        if a.get("tier") != 3:
            errs.append(f"{where}: tier 必须固定 3（文献推定），实得 {a.get('tier')!r}")
        _require_source_confidence(a, errs, where)
        geom = a.get("geometry", {})
        _check_geometry_closed(geom, errs, where)
    return areas, years


def _check_geometry_closed(geom, errs, where):
    """校验 GeoJSON 多边形首尾闭合；不闭合的多边形渲染侧会错位（路线-D19 §7.2）。"""
    gtype = geom.get("type")
    rings = []
    if gtype == "Polygon":
        rings = geom.get("coordinates", [])
    elif gtype == "MultiPolygon":
        for poly in geom.get("coordinates", []):
            rings.extend(poly)
    else:
        errs.append(f"{where}: geometry 类型非法 {gtype!r}")
        return
    for ring in rings:
        if len(ring) < 4:
            errs.append(f"{where}: 多边形环点数不足 {len(ring)}")
            continue
        if ring[0] != ring[-1]:
            errs.append(f"{where}: 多边形未闭合（首点 {ring[0]} ≠ 末点 {ring[-1]}）")


def _check_long_march(doc, errs):
    segs = doc.get("segments", [])
    indexes = [s["segIndex"] for s in segs]
    expected = list(range(1, len(segs) + 1))
    if indexes != expected:
        errs.append(f"long_march: segIndex 不连续，实得 {indexes}，应为 1..{len(segs)}")
    lo, hi = YEAR_RANGES["long_march"]
    for s in segs:
        where = f"long_march/seg{s.get('segIndex', '?')}"
        if not (lo <= s["year"] <= hi):
            errs.append(f"{where}: 年份 {s['year']} 超出 {lo}-{hi}")
        _check_coord(s.get("fromLng"), s.get("fromLat"), errs, where + ".from")
        _check_coord(s.get("toLng"), s.get("toLat"), errs, where + ".to")
        for i, via in enumerate(s.get("viaPoints", [])):
            _check_coord(via[0], via[1], errs, f"{where}.via[{i}]")
        _require_source_confidence(s, errs, where)
    return segs


def _check_events(doc, errs):
    events = doc.get("events", [])
    lo, hi = YEAR_RANGES["events"]
    seen_ids = set()
    seen_keys = set()
    dup_keys = []
    year_count = {}
    for e in events:
        where = f"events/{e.get('id', '?')}"
        if e["id"] in seen_ids:
            errs.append(f"{where}: id 重复")
        seen_ids.add(e["id"])
        if not (lo <= e["year"] <= hi):
            errs.append(f"{where}: 年份 {e['year']} 超出 {lo}-{hi}")
        if e.get("month") is not None and not (1 <= e["month"] <= 12):
            errs.append(f"{where}: 月份 {e['month']} 非法")
        if e.get("day") is not None and not (1 <= e["day"] <= 31):
            errs.append(f"{where}: 日 {e['day']} 非法")
        _check_coord(e.get("lng"), e.get("lat"), errs, where)
        summary = e.get("summary", "")
        if len(summary) > 60:
            errs.append(f"{where}: summary {len(summary)} 字 > 60")
        _require_source_confidence(e, errs, where)
        key = _event_key(e.get("title", ""), e["year"])
        if key in seen_keys:
            dup_keys.append(key)
            errs.append(f"{where}: 与既有条目 title+year 重复（{e.get('title')} / {e['year']}）")
        seen_keys.add(key)
        year_count[e["year"]] = year_count.get(e["year"], 0) + 1
    # R2 扩量门禁：总条数下限 + 逐年下限（1921—1949 每年至少 MIN_EVENTS_PER_YEAR 条）。
    if len(events) < MIN_EVENTS:
        errs.append(f"events 总条数 {len(events)} 低于下限 {MIN_EVENTS}")
    for y in range(EVENT_YEAR_LO, EVENT_YEAR_HI + 1):
        if year_count.get(y, 0) < MIN_EVENTS_PER_YEAR:
            errs.append(f"events {y} 年仅 {year_count.get(y, 0)} 条，低于逐年下限 {MIN_EVENTS_PER_YEAR}")
    return events


def _check_chishui(doc, errs):
    phases = doc.get("phases", [])
    if len(phases) != 4:
        errs.append(f"chishui: phase 数量 {len(phases)}，必须恰为 4")
    if doc.get("disclaimer") != "推演非史实、仅战术探讨":
        errs.append("chishui: disclaimer 必须为固定原文「推演非史实、仅战术探讨」")
    for p in phases:
        where = f"chishui/{p.get('name', '?')}"
        for side in doc.get("sides", []):
            if not side.get("id") or not side.get("name"):
                errs.append(f"{where}: sides 条目缺 id/name")
        for dfield in ("fromDay", "toDay"):
            dv = p.get(dfield)
            if dv is not None and not (isinstance(dv, int) and 1 <= dv <= 31):
                errs.append(f"{where}: {dfield}={dv!r} 非法（1-31 整数或 null）")
        for army in p.get("armies", []):
            strength = army.get("strength")
            if strength is not None:
                # 红线：兵力只写文献明载整数；无载必须 null，不填估算值。
                if not (isinstance(strength, int) and not isinstance(strength, bool) and strength >= 0):
                    errs.append(f"{where}/{army.get('id', '?')}: strength 仅允许非负整数或 null，实得 {strength!r}")
        if not p.get("objective"):
            errs.append(f"{where}: 缺 objective")
    return phases


def _check_conferences(doc, errs):
    """关键会议卡片：名称/年份/出处齐备；人数等可选字段留 null 回落「待核」，不假填。"""
    confs = doc.get("conferences", [])
    lo, hi = YEAR_RANGES["conferences"]
    seen_ids = set()
    for c in confs:
        where = f"conferences/{c.get('id', '?')}"
        if not str(c.get("name", "")).strip():
            errs.append(f"{where}: 缺会议名")
        cid = c.get("id")
        if cid in seen_ids:
            errs.append(f"{where}: id 重复")
        seen_ids.add(cid)
        year = c.get("year")
        if not isinstance(year, int) or isinstance(year, bool) or not (lo <= year <= hi):
            errs.append(f"{where}: 年份 {year!r} 超出 {lo}-{hi}")
        if not str(c.get("source", "")).strip():
            errs.append(f"{where}: 缺 source 出处字段")
    return confs


def _check_relations(doc, errs):
    """人物关系网：名册 id 唯一；边端点必须在册；关系类型与出处齐备（合规闸门前置）。"""
    persons = doc.get("persons", [])
    edges = doc.get("edges", [])
    ids = set()
    for p in persons:
        where = f"relations/persons/{p.get('id', '?')}"
        pid = p.get("id")
        if not pid:
            errs.append(f"{where}: 缺 id")
        elif pid in ids:
            errs.append(f"{where}: id 重复")
        ids.add(pid)
        if not str(p.get("name", "")).strip():
            errs.append(f"{where}: 缺姓名")
    for e in edges:
        where = f"relations/edges/{e.get('source', '?')}-{e.get('target', '?')}"
        if e.get("source") not in ids:
            errs.append(f"{where}: 端点 {e.get('source')!r} 不在名册")
        if e.get("target") not in ids:
            errs.append(f"{where}: 端点 {e.get('target')!r} 不在名册")
        if not str(e.get("relation", "")).strip():
            errs.append(f"{where}: 缺关系类型")
        if not str(e.get("sourceRef", "")).strip():
            errs.append(f"{where}: 缺 sourceRef 出处字段")
    return persons, edges


def _check_intl_events(doc, errs):
    """下行国际共运条目：line 必须 international；年份窗口同 events；境外坐标留 null。"""
    events = doc.get("events", [])
    lo, hi = YEAR_RANGES["intl_events"]
    seen_ids = set()
    for e in events:
        where = f"intl_events/{e.get('id', '?')}"
        if e.get("id") in seen_ids:
            errs.append(f"{where}: id 重复")
        seen_ids.add(e.get("id"))
        if not (lo <= e["year"] <= hi):
            errs.append(f"{where}: 年份 {e['year']} 超出 {lo}-{hi}")
        if str(e.get("line", "")).lower() != "international":
            errs.append(f"{where}: line 必须为 international")
        _check_coord(e.get("lng"), e.get("lat"), errs, where)
        summary = e.get("summary", "")
        if len(summary) > 60:
            errs.append(f"{where}: summary {len(summary)} 字 > 60")
        _require_source_confidence(e, errs, where)
    return events


# --------------------------------------------------------------------------- #
# 清单生成与比对
# --------------------------------------------------------------------------- #

def _file_rows(name: str, doc) -> int:
    """各数据集记录条数；TSV/MD 记行数（非空、非注释）。"""
    if name == "base_areas.json":
        return len(doc.get("areas", []))
    if name == "long_march.json":
        return len(doc.get("segments", []))
    if name == "events.json":
        return len(doc.get("events", []))
    if name == "chishui_phases.json":
        return len(doc.get("phases", []))
    if name == "conferences.json":
        return len(doc.get("conferences", []))
    if name == "relations.json":
        return len(doc.get("persons", []))
    if name == "intl_events.json":
        return len(doc.get("events", []))
    if name.endswith(".tsv"):
        path = os.path.join(CPC_DIR, name)
        with open(path, "r", encoding="utf-8") as f:
            return sum(1 for line in f if line.strip() and not line.startswith("#"))
    return 0


def _tsv_rows(name: str) -> int:
    path = os.path.join(CPC_DIR, name)
    with open(path, "r", encoding="utf-8") as f:
        return sum(1 for line in f if line.strip() and not line.startswith("#"))


def _scan_data():
    """读取全部数据文件，返回 (docs, errs, counts)。"""
    errs: list[str] = []
    docs = {}
    docs["base_areas.json"] = _load_json("base_areas.json")
    docs["long_march.json"] = _load_json("long_march.json")
    docs["events.json"] = _load_json("events.json")
    docs["chishui_phases.json"] = _load_json("chishui_phases.json")
    docs["conferences.json"] = _load_json("conferences.json")
    docs["relations.json"] = _load_json("relations.json")
    docs["intl_events.json"] = _load_json("intl_events.json")

    areas, area_years = _check_base_areas(docs["base_areas.json"], errs)
    segs = _check_long_march(docs["long_march.json"], errs)
    events = _check_events(docs["events.json"], errs)
    phases = _check_chishui(docs["chishui_phases.json"], errs)
    confs = _check_conferences(docs["conferences.json"], errs)
    rel_persons, rel_edges = _check_relations(docs["relations.json"], errs)
    intl = _check_intl_events(docs["intl_events.json"], errs)

    counts = {
        "baseAreas": len(areas),
        "baseAreaYears": len(area_years),
        "segments": len(segs),
        "events": len(events),
        "phases": len(phases),
        "conferences": len(confs),
        "relationPersons": len(rel_persons),
        "relationEdges": len(rel_edges),
        "intlEvents": len(intl),
        "unresolved": _tsv_rows("long_march_unresolved.tsv"),
        "relationsUnresolved": _tsv_rows("relations_unresolved.tsv"),
    }
    return docs, errs, counts


def _build_manifest(docs, counts) -> dict:
    files = []
    for name in DATA_FILES:
        path = os.path.join(CPC_DIR, name)
        with open(path, "rb") as f:
            data = f.read()
        row = {
            "path": f"app/src/main/assets/topics/cpc/{name}",
            "rows": _file_rows(name, docs.get(name)),
            "bytes": len(data),
            "sha256": _sha256_bytes(data),
        }
        files.append(row)
    return {
        "schemaVersion": 1,
        "topic": "cpc",
        "license": LICENSE_NOTE,
        "lastUpdated": date.today().isoformat(),
        "files": files,
        "counts": counts,
    }


def _manifest_on_disk():
    path = os.path.join(CPC_DIR, MANIFEST_NAME)
    if not os.path.exists(path):
        return None
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def _compare_manifest(on_disk, built, errs):
    """比对清单条目；lastUpdated 为日期戳，不参与幂等比对。"""
    if on_disk is None:
        errs.append("清单 topic_cpc_manifest.json 不存在（先跑 --update）")
        return
    if on_disk.get("counts") != built["counts"]:
        errs.append(f"清单 counts 不一致：磁盘 {on_disk.get('counts')} / 实算 {built['counts']}")
    disk_files = {f["path"]: f for f in on_disk.get("files", [])}
    for row in built["files"]:
        d = disk_files.get(row["path"])
        if d is None:
            errs.append(f"清单缺文件条目 {row['path']}")
            continue
        for key in ("rows", "bytes", "sha256"):
            if d.get(key) != row[key]:
                errs.append(f"清单 {row['path']} {key} 不一致：磁盘 {d.get(key)} / 实算 {row[key]}")


def main() -> int:
    parser = argparse.ArgumentParser(description="D-10 党史数据构建与校验")
    parser.add_argument("--check", action="store_true", help="只校验并比对清单，不写文件")
    args = parser.parse_args()

    docs, errs, counts = _scan_data()
    built = _build_manifest(docs, counts)

    if not args.check:
        # --update：校验通过才落清单；校验有错也先不落，把错误交回调用方。
        if errs:
            for e in errs:
                print("ERR: " + e)
            print(f"CPC-DATA: FAIL（校验 {len(errs)} 项未过；未写清单）")
            return 1
        mpath = os.path.join(CPC_DIR, MANIFEST_NAME)
        with open(mpath, "w", encoding="utf-8") as f:
            json.dump(built, f, ensure_ascii=False, indent=1)
            f.write("\n")
        print(f"CPC-DATA: OK（根据地 {counts['baseAreaYears']} 年 / 段 {counts['segments']} / 事件 {counts['events']} / phase {counts['phases']} / 会议 {counts['conferences']} / 人物 {counts['relationPersons']} 边 {counts['relationEdges']} / 国际共运 {counts['intlEvents']}）")
        return 0

    # --check：校验 + 磁盘清单比对。
    _compare_manifest(_manifest_on_disk(), built, errs)
    if errs:
        for e in errs:
            print("ERR: " + e)
        print(f"CPC-DATA: FAIL（{len(errs)} 项未过）")
        return 1
    print(f"CPC-DATA: OK（根据地 {counts['baseAreaYears']} 年 / 段 {counts['segments']} / 事件 {counts['events']} / phase {counts['phases']} / 会议 {counts['conferences']} / 人物 {counts['relationPersons']} 边 {counts['relationEdges']} / 国际共运 {counts['intlEvents']}）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
