#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · modern 现代地名本体构建（R2：L4 乡镇 + L5 村；L1-L3 延续首段口径）。

为什么是这段
  现代层与历史层主键互不混：modern 主键 = 官方区划代码，historical 主键 = 契约 id。
  首段已落 L1 省 / L2 地市 / L3 区县；本段在同一生成器内增量接入 L4 乡镇、L5 村，
  不新起第二套生成器。世界层、坐标回填、港澳台补齐留 R3（见 docs/交接-地名modernR3.md）。

口径（对应规格：现代地图放大到村）
  - 名录与代码取自国家统计局统计用区划代码体系（政府公开信息，可再分发）；离线底料为
    ``data_scripts/_cache/modood-admin-<日期>/``（provinces/cities/areas/streets.json +
    streets.csv 交叉核对 + villages.csv）。
  - 主键 = 官方区划代码（字符串，保留前导零）；父级按代码前缀挂接：
    省 2 / 地市 4 / 区县 6 / 乡镇 9 / 村 12。前缀挂不上、父级缺失、代码重复、名称为空
    → 进 unresolved，不静默丢弃。
  - 坐标纪律：能取到权威坐标才填；取不到 ``coord=null`` 且 ``tier=3``，绝不拿上级质心 /
    古地名坐标冒充。本快照无任何坐标，五级坐标全 null；坐标索引钩子 ``load_coord_index()``
    保留，R3 坐标快照落地后无需改解析口径即可回填。
  - 纯标准库；幂等（行按代码排序、无时间戳、无随机序，两次跑出字节一致）；``--check`` 重算
    比对 + 层级完整性 / 主键唯一 / 条数下限校验；``--offline`` 只读本地快照，不发网络请求。

用法（仓库根）
  python3 data_scripts/build-place-modern.py                  # 生成/刷新全部五级
  python3 data_scripts/build-place-modern.py --level L4,L5    # 只装配指定级别（L1..L5）
  python3 data_scripts/build-place-modern.py --check           # 重算并逐件比对 + 校验
  python3 data_scripts/build-place-modern.py --offline        # 只读快照（本脚本默认即离线）

产物（app/src/main/assets/map/modern/）
  shards/CN-<省代码>.tsv              省片：L1-L4；小省并入该省 L5
  shards/CN-<省>-<地市>.tsv           大省 L5 按地市二级分片（阈值见 VILLAGE_SPLIT）
  grid_index.tsv                       仅对有坐标条目建 0.1° 格网桶；无坐标不进索引
  _index.json                          级别 / minZoom / 分片规则 / 条数 / 字节 / gzip / sha256
  modern_unresolved.tsv                缺省单元、父级断裂、交叉核对差异等逐条可回源记录

契约字段对齐（place_entity 冻结 v1 十列在前，modern 扩展列在后）
  id=code, name, type=点, coord, tier, start, end, aliases, source, confidence,
  其后追加 level / parent_code / minZoom / featured（modern 层专用，不回写历史表）。
"""

from __future__ import annotations

import argparse
import csv
import gzip
import hashlib
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
MODERN_DIR = ASSETS / "map" / "modern"
SHARD_DIR = MODERN_DIR / "shards"
CACHE_DIR = ROOT / "data_scripts" / "_cache"

# 公开子集导出目录（与 legado 仓库平级的 luowen-data 数据集）。
LUOWEN_GEO = ROOT.parent / "luowen-data" / "data" / "geo"

# 级别元数据：代码长度 / LOD minZoom（规格：省 3、市 5、县 7、乡镇 9、村 11）。
LEVEL_META = {
    "province": {"code_len": 2, "min_zoom": 3, "label": "省", "alias": "L1"},
    "city": {"code_len": 4, "min_zoom": 5, "label": "地市", "alias": "L2"},
    "county": {"code_len": 6, "min_zoom": 7, "label": "区县", "alias": "L3"},
    "street": {"code_len": 9, "min_zoom": 9, "label": "乡镇", "alias": "L4"},
    "village": {"code_len": 12, "min_zoom": 11, "label": "村", "alias": "L5"},
}
LEVEL_ALIAS = {m["alias"]: k for k, m in LEVEL_META.items()}

# 条数下限（--check 硬校验；低于下限判 FAIL，不静默放行）。
MIN_ROWS = {"street": 40000, "village": 300000}

# 大省 L5 二级分片阈值：一省村条目达到该数即按地市拆 ``CN-<省>-<地市>.tsv``，
# 避免单片过大；小省村条目并入省片。阈值写进 _index.json 的 shardRule。
VILLAGE_SPLIT = 15000

# 本段统一来源标注。底层为政府公开行政区划信息；快照汇编为 WTFPL，
# 落文结构化整理层按仓库惯例标 CC BY 4.0（见 luowen-data/LICENSE-DATA.md）。
SOURCE_OFFICIAL = ("国家统计局统计用区划代码（modood-admin 快照；原始为政府公开信息，"
                   "快照 WTFPL v2；整理层 CC BY 4.0）")
# 无坐标快照时的置信度：名录身份为官方单源、未做第二源交叉，给 medium；
# 坐标缺失不影响身份置信度，但 tier 压到 3（文献/名录推定层）。
CONFIDENCE_DEFAULT = "medium"

# 标准省级前缀（GB/T 2260）。快照未含港澳台，仅用于在 unresolved 登记缺口目标，
# 不据此造点、不补代码或坐标。
EXPECTED_MISSING_PROVINCES = [
    ("71", "台湾省"),
    ("81", "香港特别行政区"),
    ("82", "澳门特别行政区"),
]

TSV_HEADER = (
    "# code\tname\ttype\tcoord\ttier\tstart\tend\taliases\tsource\tconfidence\t"
    "level\tparent_code\tminZoom\tfeatured"
)


# ── 快照读取（只读；缺失则记缺口继续，不崩） ──────────────────────────────────

def _latest_snapshot_dir(prefix: str) -> Path | None:
    """按日期后缀找最新快照目录；找不到返回 None。"""
    if not CACHE_DIR.is_dir():
        return None
    candidates = [p for p in CACHE_DIR.iterdir()
                  if p.is_dir() and p.name.startswith(prefix)]
    if not candidates:
        return None
    return sorted(candidates)[-1]


def _load_json(path: Path):
    if not path.exists():
        return None
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def load_modood(snap_dir: Path | None) -> dict[str, list[dict]]:
    """读 provinces/cities/areas/streets 四层 JSON；文件缺失记空表，由缺口表兜底。"""
    out: dict[str, list[dict]] = {k: [] for k in
                                  ("provinces", "cities", "areas", "streets")}
    if snap_dir is None:
        return out
    mapping = {"provinces": "provinces.json", "cities": "cities.json",
               "areas": "areas.json", "streets": "streets.json"}
    for level, fn in mapping.items():
        data = _load_json(snap_dir / fn)
        if isinstance(data, list):
            out[level] = data
    return out


def load_streets_csv(snap_dir: Path | None) -> dict[str, str]:
    """L4 交叉核对快照 streets.csv；返回 code→name。"""
    out: dict[str, str] = {}
    if snap_dir is None:
        return out
    path = snap_dir / "streets.csv"
    if not path.exists():
        return out
    with path.open(encoding="utf-8") as f:
        for row in csv.DictReader(f):
            code = (row.get("code") or "").strip()
            if code:
                out[code] = (row.get("name") or "").strip()
    return out


def load_villages_csv(snap_dir: Path | None) -> list[dict]:
    """L5 名录 villages.csv；字段 code,name,streetCode,provinceCode,cityCode,areaCode。"""
    if snap_dir is None:
        return []
    path = snap_dir / "villages.csv"
    if not path.exists():
        return []
    rows: list[dict] = []
    with path.open(encoding="utf-8") as f:
        for row in csv.DictReader(f):
            rows.append({k: (v or "").strip() for k, v in row.items()})
    return rows


def load_coord_index() -> dict[str, tuple[float, float]]:
    """预留坐标索引钩子：读可选 ``coords-*/places.csv``（code,lng,lat）。

    当前快照内无带坐标区划源，返回空表；R3 坐标快照落地后无需改本脚本解析口径。
    坐标只接受权威快照，禁止由脚本按上级质心推算。
    """
    index: dict[str, tuple[float, float]] = {}
    for snap in sorted(CACHE_DIR.glob("coords-*")):
        csv_path = snap / "places.csv"
        if not csv_path.exists():
            continue
        for ln in csv_path.read_text(encoding="utf-8").splitlines():
            if not ln.strip() or ln.startswith("#"):
                continue
            parts = ln.split(",")
            if len(parts) < 3:
                continue
            code, lng_s, lat_s = parts[0].strip(), parts[1].strip(), parts[2].strip()
            try:
                lng, lat = float(lng_s), float(lat_s)
            except ValueError:
                continue
            if -180 <= lng <= 180 and -90 <= lat <= 90:
                index[code] = (lng, lat)
    return index


# ── 记录装配与校验 ────────────────────────────────────────────────────────────

def _parent_code(code: str, level: str) -> str:
    if level == "province":
        return ""
    if level == "city":
        return code[:2]
    if level == "county":
        return code[:4]
    if level == "street":
        return code[:6]
    return code[:9]  # village


def _gap(code: str, name: str, level: str, issue: str, reason: str, raw: dict) -> dict:
    return {
        "code": code, "name": name, "level": level, "issue": issue,
        "reason": reason, "source": SOURCE_OFFICIAL, "confidence": CONFIDENCE_DEFAULT,
    }


def build_records(modood: dict[str, list[dict]], street_csv: dict[str, str],
                  villages: list[dict], coord_index: dict[str, tuple[float, float]],
                  want: set[str]):
    """把五级名录装配成统一记录；返回 (records, unresolved)。

    want：本次要装配输出的级别集合；父级校验仍基于全部已加载名录，避免跨级断裂漏网。
    """
    records: list[dict] = []
    unresolved: list[dict] = []
    seen: set[str] = set()

    province_codes = {x.get("code", "") for x in modood["provinces"]}
    city_codes = {x.get("code", "") for x in modood["cities"]}
    county_codes = {x.get("code", "") for x in modood["areas"]}
    street_json = {x.get("code", ""): x.get("name", "") for x in modood["streets"]}

    def add(level: str, code: str, name: str, parent: str, parent_set: set[str],
            raw: dict, coord_code: str | None = None):
        code = (code or "").strip()
        name = (name or "").strip()
        meta = LEVEL_META[level]
        if not code or not code.isdigit():
            unresolved.append(_gap(code, name, level, "BAD-CODE", "区划代码非数字或为空", raw))
            return
        if len(code) != meta["code_len"]:
            unresolved.append(_gap(code, name, level, "CODE-LEN",
                                   "代码位数与级别不符（应为 %d 位）" % meta["code_len"], raw))
            return
        if not name:
            unresolved.append(_gap(code, name, level, "EMPTY-NAME", "名称为空", raw))
            return
        if code in seen:
            unresolved.append(_gap(code, name, level, "DUP-CODE", "区划代码重复", raw))
            return
        if level != "province" and parent not in parent_set:
            unresolved.append(_gap(code, name, level, "PARENT-MISSING",
                                   "父级代码在前级名录中不存在", raw))
            return
        coord = coord_index.get(coord_code or code)
        records.append({
            "code": code, "name": name, "level": level,
            "parent_code": parent, "coord": coord,
            "tier": "3", "source": SOURCE_OFFICIAL, "confidence": CONFIDENCE_DEFAULT,
            "min_zoom": meta["min_zoom"], "featured": 0,
        })
        seen.add(code)

    # L1-L3：首段口径不变。
    if "province" in want:
        for x in modood["provinces"]:
            add("province", x.get("code", ""), x.get("name", ""), "", province_codes, x)
    if "city" in want:
        for x in modood["cities"]:
            add("city", x.get("code", ""), x.get("name", ""),
                _parent_code(x.get("code", ""), "city"), province_codes, x)
    if "county" in want:
        for x in modood["areas"]:
            add("county", x.get("code", ""), x.get("name", ""),
                _parent_code(x.get("code", ""), "county"), city_codes, x)

    # L4 乡镇：streets.json 为主名录，streets.csv 交叉核对。
    street_codes: set[str] = set()
    if "street" in want:
        for code in sorted(set(street_json) | set(street_csv)):
            if code not in street_csv:
                unresolved.append(_gap(code, street_json.get(code, ""), "street",
                                       "CROSS-CHECK", "乡镇名录仅见于 JSON 快照，CSV 缺", {}))
            elif code not in street_json:
                unresolved.append(_gap(code, street_csv.get(code, ""), "street",
                                       "CROSS-CHECK", "乡镇名录仅见于 CSV 快照，JSON 缺", {}))
            elif street_json[code] != street_csv[code]:
                unresolved.append(_gap(code, street_json.get(code, ""), "street",
                                       "CROSS-CHECK-NAME", "双快照乡镇名称不一致", {}))
        for x in modood["streets"]:
            code = x.get("code", "")
            add("street", code, x.get("name", ""),
                _parent_code(code, "street"), county_codes, x)
            street_codes.add(code)
    else:
        street_codes = set(street_json)

    # L5 村：父级取源表 streetCode（9 位），并与代码前缀校验一致；父级必须在 L4 名录中。
    if "village" in want:
        for x in villages:
            code = x.get("code", "")
            street_code = x.get("streetCode", "")
            if code[:9] != street_code:
                unresolved.append(_gap(code, x.get("name", ""), "village",
                                       "PARENT-MISMATCH", "村级前缀与 streetCode 不一致", x))
                continue
            add("village", code, x.get("name", ""), street_code, street_codes, x)

    # 快照未含的省级单元：登记缺口目标，不造点。
    have_prov = {r["code"] for r in records if r["level"] == "province"}
    for code, name in EXPECTED_MISSING_PROVINCES:
        if code not in have_prov:
            unresolved.append(_gap(code, name, "province", "MISSING-UNIT",
                                   "快照未含港澳台省级单元（无官方代码），待 R3 补权威名录", {}))
    return records, unresolved


# ── 序列化 ──────────────────────────────────────────────────────────────────

def _coord_cell(coord) -> str:
    if coord is None:
        return "null"
    return "%.6f,%.6f" % (coord[0], coord[1])


def render_shard(rows: list[dict]) -> str:
    """一个分片的 TSV 文本；行按代码排序，确定性输出。"""
    lines = [TSV_HEADER]
    for r in sorted(rows, key=lambda x: x["code"]):
        lines.append("\t".join([
            r["code"], r["name"], "点", _coord_cell(r["coord"]), r["tier"],
            "", "", "", r["source"], r["confidence"], r["level"],
            r["parent_code"], str(r["min_zoom"]), str(r["featured"]),
        ]))
    return "\n".join(lines) + "\n"


def render_unresolved(unresolved: list[dict]) -> str:
    lines = ["# code\tname\tlevel\tissue\treason\tsource\tconfidence"]
    for g in sorted(unresolved, key=lambda x: (x["level"], x["code"] or "~")):
        lines.append("\t".join([
            g["code"], g["name"], g["level"], g["issue"], g["reason"],
            g["source"], g["confidence"],
        ]))
    return "\n".join(lines) + "\n"


def render_grid(records: list[dict]) -> str:
    """格网索引：仅收录有坐标的条目；0.1° 桶，无坐标不进索引（主表仍可检索）。"""
    lines = ["# code\tlevel\tlng\tlat\tcell"]
    coord_rows = [r for r in records if r["coord"] is not None]
    for r in sorted(coord_rows, key=lambda x: x["code"]):
        lng, lat = r["coord"]
        cell = "%d,%d" % (int(lng * 10), int(lat * 10))
        lines.append("\t".join([r["code"], r["level"], "%.6f" % lng, "%.6f" % lat, cell]))
    return "\n".join(lines) + "\n"


def _gzip_bytes(text: str) -> int:
    return len(gzip.compress(text.encode("utf-8"), compresslevel=9))


# ── 分片规划 ──────────────────────────────────────────────────────────────────

def plan_shards(records: list[dict]) -> tuple[list[dict], list[dict]]:
    """返回 (province_shards, city_village_shards)。

    省片 ``CN-<省>.tsv``：L1-L4 + 小省 L5；大省 L5 按地市二级分片
    ``CN-<省>-<地市>.tsv``。命名规则写入 _index.json 的 shardRule。
    """
    prov: dict[str, list[dict]] = {}
    for r in records:
        prov.setdefault(r["code"][:2], []).append(r)

    province_shards: list[dict] = []
    city_shards: list[dict] = []
    city_name = {r["code"]: r["name"] for r in records if r["level"] == "city"}

    for prov_code, rows in sorted(prov.items()):
        non_village = [r for r in rows if r["level"] != "village"]
        villages = [r for r in rows if r["level"] == "village"]
        prov_name = next((r["name"] for r in rows if r["level"] == "province"), "")

        if len(villages) >= VILLAGE_SPLIT:
            province_rows = non_village
            by_city: dict[str, list[dict]] = {}
            for r in villages:
                by_city.setdefault(r["code"][:4], []).append(r)
            for city_code, crows in sorted(by_city.items()):
                city_shards.append({
                    "file": "shards/CN-%s-%s.tsv" % (prov_code, city_code),
                    "scope": "village", "provinceCode": prov_code,
                    "cityCode": city_code,
                    "cityName": city_name.get(city_code, ""), "rows": crows,
                })
        else:
            province_rows = rows

        province_shards.append({
            "file": "shards/CN-%s.tsv" % prov_code, "scope": "province",
            "provinceCode": prov_code, "provinceName": prov_name, "rows": province_rows,
        })
    return province_shards, city_shards


# ── 索引构建 ──────────────────────────────────────────────────────────────────

def build_index(records: list[dict], prov_shards: list[dict], city_shards: list[dict],
                unresolved: list[dict]) -> dict:
    by_level: dict[str, list[dict]] = {k: [] for k in LEVEL_META}
    for r in records:
        by_level[r["level"]].append(r)

    levels: dict[str, dict] = {}
    for level, meta in LEVEL_META.items():
        rows = by_level[level]
        null_coord = sum(1 for r in rows if r["coord"] is None)
        body = render_shard(rows)
        levels[level] = {
            "label": meta["label"], "alias": meta["alias"],
            "codeLen": meta["code_len"], "minZoom": meta["min_zoom"],
            "rows": len(rows), "coordNull": null_coord,
            "bytes": len(body.encode("utf-8")), "gzipBytes": _gzip_bytes(body),
        }

    shard_meta: list[dict] = []
    for sh in prov_shards + city_shards:
        text = render_shard(sh["rows"])
        entry = {
            "file": sh["file"], "scope": sh["scope"], "rows": len(sh["rows"]),
            "bytes": len(text.encode("utf-8")), "sha256": hashlib.sha256(
                text.encode("utf-8")).hexdigest(),
        }
        if sh["scope"] == "province":
            entry["provinceCode"] = sh["provinceCode"]
            entry["provinceName"] = sh["provinceName"]
        else:
            entry["provinceCode"] = sh["provinceCode"]
            entry["cityCode"] = sh["cityCode"]
            entry["cityName"] = sh["cityName"]
        shard_meta.append(entry)

    total = len(records)
    null_total = sum(1 for r in records if r["coord"] is None)
    plain_bytes = sum(s["bytes"] for s in shard_meta)
    return {
        "layer": "modern",
        "schemaVersion": 2,
        "pk": "code",
        "parentRule": "code prefix: province=2 / city=4 / county=6 / street=9 / village=12",
        "coordPolicy": "无权威坐标快照则 coord=null 且 tier=3；禁止上级质心或古地名坐标冒充",
        "shardRule": {
            "province": "shards/CN-<省代码>.tsv：L1-L4 + 小省 L5",
            "cityVillage": "shards/CN-<省>-<地市>.tsv：省村条目 ≥ %d 时，L5 按地市二级分片"
                           % VILLAGE_SPLIT,
            "villageSplitThreshold": VILLAGE_SPLIT,
        },
        "gridIndex": {"file": "grid_index.tsv", "bucket": "0.1° 经纬度格网",
                      "rows": sum(1 for r in records if r["coord"] is not None)},
        "levels": levels,
        "coordNull": {"total": total, "null": null_total,
                      "rate": round(null_total / total, 6) if total else 0.0},
        "shards": shard_meta,
        "totals": {"rows": total, "shards": len(shard_meta), "bytes": plain_bytes,
                   "gzipBytes": sum(_gzip_bytes(render_shard(s["rows"]))
                                    for s in prov_shards + city_shards)},
        "unresolved": {"rows": len(unresolved),
                       "issues": sorted({g["issue"] for g in unresolved})},
        "gaps": [
            "坐标源缺：当前快照不含任何坐标，五级坐标全 null；回填钩子 load_coord_index() 已预留",
            "快照未含港澳台三个省级单元官方代码（见 modern_unresolved.tsv），HK-MO-TW.json 仅名称参考",
            "名录停留在 2023-06-30 统计口径；近年撤县设区/撤镇设街调整不在本快照",
            "世界层 / historical 层不在本段范围",
        ],
    }


# ── 落盘 / 比对 ──────────────────────────────────────────────────────────────

def _write_shards(prov_shards: list[dict], city_shards: list[dict]) -> list[dict]:
    SHARD_DIR.mkdir(parents=True, exist_ok=True)
    meta: list[dict] = []
    for sh in prov_shards + city_shards:
        text = render_shard(sh["rows"])
        (MODERN_DIR / sh["file"]).write_text(text, encoding="utf-8")
        meta.append({"file": sh["file"], "bytes": len(text.encode("utf-8")),
                     "sha256": hashlib.sha256(text.encode("utf-8")).hexdigest()})
    return meta


def _remove_stale_shards(keep: set[str]) -> None:
    """清理上一版残留分片，避免旧片混进索引。"""
    if not SHARD_DIR.is_dir():
        return
    for f in SHARD_DIR.iterdir():
        if f.is_file() and f.name not in keep:
            f.unlink()


def export_public(records: list[dict], unresolved: list[dict]) -> None:
    """同名公开子集导出到 luowen-data/data/geo/，附许可标注；清掉旧 l123 子集。"""
    LUOWEN_GEO.mkdir(parents=True, exist_ok=True)
    header = (
        "# 落文 modern 地名 L1-L5 公开子集（CC BY 4.0 整理层；底层政府公开信息 / WTFPL v2 快照）\n"
        "# 主键=官方区划代码；coord=null 表示本段无权威坐标来源，禁止据此反推质心。\n"
    )
    (LUOWEN_GEO / "modern-l12345.tsv").write_text(
        header + render_shard(records), encoding="utf-8")
    (LUOWEN_GEO / "modern-l12345.UNRESOLVED.tsv").write_text(
        render_unresolved(unresolved), encoding="utf-8")
    for stale in ("modern-l123.tsv", "modern-l123.UNRESOLVED.tsv"):
        p = LUOWEN_GEO / stale
        if p.exists():
            p.unlink()
    (LUOWEN_GEO / "LICENSE-modern.txt").write_text(
        "modern-l12345.tsv：结构化整理层 CC BY 4.0（署名：落文项目）。\n"
        "底层行政区划名称与代码为国家统计局统计用区划代码（政府公开信息）；汇编快照 "
        "modood/Administrative-divisions-of-China 为 WTFPL v2（零 copyleft）。\n"
        "本段未引入 GeoNames（CC BY 4.0）数据，世界层导出时再补署名；未引入 OSM/ODbL。\n",
        encoding="utf-8")


def _print_summary(index: dict, unresolved: list[dict], snap_dir: Path | None) -> None:
    print("BUILD-PLACE-MODERN: 快照=%s" % (snap_dir.name if snap_dir else "<缺>"))
    for level, meta in index["levels"].items():
        print("  %s: 行 %d / 坐标null %d / minZoom %d / 字节 %d / gzip %d" % (
            meta["label"], meta["rows"], meta["coordNull"], meta["minZoom"],
            meta["bytes"], meta["gzipBytes"]))
    t = index["totals"]
    print("  分片 %d / 字节 %d / gzip %d / 未决 %d" % (
        t["shards"], t["bytes"], t["gzipBytes"], len(unresolved)))


def cmd_update(offline: bool, want: set[str]) -> int:
    snap_dir = _latest_snapshot_dir("modood-admin-")
    modood = load_modood(snap_dir)
    street_csv = load_streets_csv(snap_dir)
    villages = load_villages_csv(snap_dir)
    coord_index = load_coord_index()
    records, unresolved = build_records(modood, street_csv, villages, coord_index, want)

    MODERN_DIR.mkdir(parents=True, exist_ok=True)
    prov_shards, city_shards = plan_shards(records)
    _write_shards(prov_shards, city_shards)
    keep = {Path(s["file"]).name for s in prov_shards + city_shards}
    _remove_stale_shards(keep)

    index = build_index(records, prov_shards, city_shards, unresolved)
    (MODERN_DIR / "_index.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    (MODERN_DIR / "modern_unresolved.tsv").write_text(
        render_unresolved(unresolved), encoding="utf-8")
    (MODERN_DIR / "grid_index.tsv").write_text(render_grid(records), encoding="utf-8")

    export_public(records, unresolved)
    _print_summary(index, unresolved, snap_dir)
    return 0


def _rebuild(want: set[str]):
    snap_dir = _latest_snapshot_dir("modood-admin-")
    modood = load_modood(snap_dir)
    street_csv = load_streets_csv(snap_dir)
    villages = load_villages_csv(snap_dir)
    coord_index = load_coord_index()
    records, unresolved = build_records(modood, street_csv, villages, coord_index, want)
    prov_shards, city_shards = plan_shards(records)
    index = build_index(records, prov_shards, city_shards, unresolved)
    return snap_dir, records, unresolved, prov_shards, city_shards, index


def cmd_check(want: set[str]) -> int:
    snap_dir, records, unresolved, prov_shards, city_shards, index = _rebuild(want)
    problems: list[str] = []
    if not MODERN_DIR.is_dir():
        print("CHECK: 产物目录不存在 %s" % MODERN_DIR)
        return 1

    # 1) 分片逐件比对（省片 + 地市村片）。
    for sh in prov_shards + city_shards:
        rel = sh["file"]
        expected = render_shard(sh["rows"])
        path = MODERN_DIR / rel
        if not path.exists():
            problems.append("%s：缺分片" % rel)
            continue
        if path.read_text(encoding="utf-8") != expected:
            problems.append("%s：内容漂移" % rel)

    # 2) 索引 / 未决表 / 格网索引比对。
    index_path = MODERN_DIR / "_index.json"
    if not index_path.exists():
        problems.append("_index.json：缺失")
    elif json.loads(index_path.read_text(encoding="utf-8")) != index:
        problems.append("_index.json：与重算结果不一致")

    unres_path = MODERN_DIR / "modern_unresolved.tsv"
    if not unres_path.exists():
        problems.append("modern_unresolved.tsv：缺失")
    elif unres_path.read_text(encoding="utf-8") != render_unresolved(unresolved):
        problems.append("modern_unresolved.tsv：内容漂移")

    grid_path = MODERN_DIR / "grid_index.tsv"
    if not grid_path.exists():
        problems.append("grid_index.tsv：缺失")
    elif grid_path.read_text(encoding="utf-8") != render_grid(records):
        problems.append("grid_index.tsv：内容漂移")

    # 3) 层级完整性：村父级在 L4、乡镇父级在 L3；主键唯一（装配时已拦，这里复核计数）。
    county = {r["code"] for r in records if r["level"] == "county"}
    street = {r["code"] for r in records if r["level"] == "street"}
    broken_parent = [r["code"] for r in records
                     if r["level"] == "street" and r["parent_code"] not in county]
    broken_parent += [r["code"] for r in records
                      if r["level"] == "village" and r["parent_code"] not in street]
    if broken_parent:
        problems.append("父级断裂 %d 条（示例 %s）" % (len(broken_parent), broken_parent[:3]))

    dup = len(records) - len({r["code"] for r in records})
    if dup:
        problems.append("主键重复 %d 条" % dup)

    # 4) 条数下限。
    counts = {level: sum(1 for r in records if r["level"] == level) for level in LEVEL_META}
    for level, floor in MIN_ROWS.items():
        if counts[level] < floor:
            problems.append("%s 条数 %d 低于下限 %d" % (
                LEVEL_META[level]["label"], counts[level], floor))

    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("BUILD-PLACE-MODERN: CHECK 不一致（%d 件）" % len(problems))
        return 1

    null_total = sum(1 for r in records if r["coord"] is None)
    print("BUILD-PLACE-MODERN: CHECK OK（L3 %d / L4 %d / L5 %d / 无坐标 %d）" % (
        counts["county"], counts["street"], counts["village"], null_total))
    return 0


def _parse_levels(text: str) -> set[str]:
    out: set[str] = set()
    for token in text.split(","):
        token = token.strip()
        if not token:
            continue
        if token in LEVEL_ALIAS:
            out.add(LEVEL_ALIAS[token])
        elif token in LEVEL_META:
            out.add(token)
        else:
            raise SystemExit("未知级别：%s（可选 L1-L5）" % token)
    return out or set(LEVEL_META)


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="modern 地名 L1-L5 构建（R2 接入 L4/L5）")
    ap.add_argument("--update", action="store_true", help="生成/刷新产物（默认）")
    ap.add_argument("--check", action="store_true", help="重算并比对产物 + 层级/下限校验")
    ap.add_argument("--offline", action="store_true", help="只读本地快照，不联网")
    ap.add_argument("--level", default="", help="装配级别 L1,L2,L3,L4,L5（默认全部）")
    args = ap.parse_args(argv)
    want = _parse_levels(args.level)
    if args.check:
        return cmd_check(want)
    return cmd_update(offline=args.offline, want=want)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
