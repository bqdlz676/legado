#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · modern 现代地名本体构建（第一段：省 / 地市 / 区县 三级全量）。

为什么是这段
  现代层与历史层主键互不混：modern 主键 = 官方区划代码，historical 主键 = 契约 id。
  本段只落 L1 省 / L2 地市 / L3 区县；乡镇 L4、村 L5、世界层、historical 层由后续
  单接手（见 ``docs/交接-地名modern下一段.md``），不在本段截断或预埋半成品点。

口径（对应规格：现代地图放大到村；本段只到区县）
  - 名称与层级取自民政部行政区划代码 / 统计用区划代码体系（政府公开信息，可再分发）；
    离线底料为 ``data_scripts/_cache/modood-admin-<日期>/`` 快照（provinces/cities/areas）。
  - 主键 = 官方区划代码；父级按代码前缀挂接：省 2 位 / 地市 4 位 / 区县 6 位。
    前缀挂不上、父级缺失、代码重复、名称为空 → 进 unresolved，不静默丢弃。
  - 坐标纪律：能取到权威坐标才填；取不到 ``coord=null`` 且 ``tier=3``，
    绝不拿上级质心 / 古地名坐标冒充现代区县坐标。本段快照内无可下载的带坐标区划源，
    故三级坐标全为 null，坐标可得率在 ``_index.json`` 与报告里给实数。
  - 纯标准库；幂等（行按代码排序、无时间戳、无随机序，两次跑出字节一致）；
    ``--check`` 只比对产物与重算结果；``--offline`` 只读本地快照，不发任何网络请求。

用法（仓库根）
  python3 data_scripts/build-place-modern.py            # --update 生成/刷新产物
  python3 data_scripts/build-place-modern.py --check    # 重算并逐件比对，漂移则退出 1
  python3 data_scripts/build-place-modern.py --offline  # 只读快照（本脚本默认即离线，保留口径位）

产物（app/src/main/assets/map/modern/）
  shards/CN-<省代码>.tsv   按省分片：该省 L1/L2/L3 三级
  _index.json              级别 / 分片 / 条数 / 字节 / sha256 / 坐标 null 率 / 缺口
  modern_unresolved.tsv    缺省单元、父级断裂、坐标源缺口等逐条可回源记录

契约字段对齐（place_entity 冻结 v1 十列在前，modern 扩展列在后）
  id=code, name, type=点, coord, tier, start, end, aliases, source, confidence,
  其后追加 level / parent_code / minZoom / featured（modern 层专用，不回写历史表）。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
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
    "province": {"code_len": 2, "min_zoom": 3, "label": "省"},
    "city": {"code_len": 4, "min_zoom": 5, "label": "地市"},
    "county": {"code_len": 6, "min_zoom": 7, "label": "区县"},
}

# 本段统一来源标注。底层为政府公开行政区划信息；快照汇编为 WTFPL，
# 落文结构化整理层按仓库惯例标 CC BY 4.0（见 luowen-data/LICENSE-DATA.md）。
SOURCE_OFFICIAL = ("民政部/统计用区划代码（modood-admin 快照；原始为政府公开信息，"
                   "快照 WTFPL；整理层 CC BY 4.0）")
# 无坐标快照时的置信度：名录身份为官方单源、未做第二源交叉，给 medium；
# 坐标缺失不影响身份置信度，但 tier 压到 3（文献/名录推定层）。
CONFIDENCE_DEFAULT = "medium"

# 标准省级前缀（GB/T 2260）。快照未含港澳台，仅用于在 unresolved 登记缺口目标，
# 不据此造点、不补坐标。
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
    """读 provinces/cities/areas 三层名录；文件缺失记空表，由缺口表兜底。"""
    out: dict[str, list[dict]] = {"provinces": [], "cities": [], "areas": []}
    if snap_dir is None:
        return out
    mapping = {"provinces": "provinces.json", "cities": "cities.json",
               "areas": "areas.json"}
    for level, fn in mapping.items():
        data = _load_json(snap_dir / fn)
        if isinstance(data, list):
            out[level] = data
    return out


def load_coord_index() -> dict[str, tuple[float, float]]:
    """预留坐标索引钩子：读可选 ``coords-*/places.csv``（code,lng,lat）。

    本段快照内无带坐标区划源，返回空表；后续单落到坐标快照后无需改本脚本解析口径。
    坐标只接受权威快照，禁止由脚本按上级质心推算。
    """
    index: dict[str, tuple[float, float]] = {}
    for snap in sorted(CACHE_DIR.glob("coords-*")):
        csv = snap / "places.csv"
        if not csv.exists():
            continue
        for ln in csv.read_text(encoding="utf-8").splitlines():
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
    return code[:4]  # county


def build_records(modood: dict[str, list[dict]],
                  coord_index: dict[str, tuple[float, float]]):
    """把三层名录装配成统一记录；返回 (records, unresolved)。"""
    records: list[dict] = []
    unresolved: list[dict] = []
    seen: set[str] = set()
    province_codes = {x.get("code", "") for x in modood["provinces"]}
    city_codes = {x.get("code", "") for x in modood["cities"]}

    def add(level: str, code: str, name: str, parent: str, raw: dict):
        code = (code or "").strip()
        name = (name or "").strip()
        meta = LEVEL_META[level]
        # 校验：代码位数 / 数字 / 名称非空 / 主键唯一 / 父级存在。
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
        if level != "province":
            parent_ok = parent in (province_codes if level == "city" else city_codes)
            if not parent_ok:
                unresolved.append(_gap(code, name, level, "PARENT-MISSING",
                                       "父级代码在前级名录中不存在", raw))
                return
        coord = coord_index.get(code)
        records.append({
            "code": code, "name": name, "level": level,
            "parent_code": parent, "coord": coord,
            "tier": "3", "source": SOURCE_OFFICIAL, "confidence": CONFIDENCE_DEFAULT,
            "min_zoom": meta["min_zoom"], "featured": 0,
        })
        seen.add(code)

    for x in modood["provinces"]:
        add("province", x.get("code", ""), x.get("name", ""), "", x)
    for x in modood["cities"]:
        add("city", x.get("code", ""), x.get("name", ""),
            _parent_code(x.get("code", ""), "city"), x)
    for x in modood["areas"]:
        add("county", x.get("code", ""), x.get("name", ""),
            _parent_code(x.get("code", ""), "county"), x)

    # 快照未含的省级单元：登记缺口目标，不造点。
    have_prov = {r["code"] for r in records if r["level"] == "province"}
    for code, name in EXPECTED_MISSING_PROVINCES:
        if code not in have_prov:
            unresolved.append(_gap(code, name, "province", "MISSING-UNIT",
                                   "本段快照未含港澳台省级单元，待下一段补权威名录", {}))
    return records, unresolved


def _gap(code: str, name: str, level: str, issue: str, reason: str, raw: dict) -> dict:
    return {
        "code": code, "name": name, "level": level, "issue": issue,
        "reason": reason, "source": SOURCE_OFFICIAL, "confidence": CONFIDENCE_DEFAULT,
    }


# ── 序列化 ──────────────────────────────────────────────────────────────────

def _coord_cell(coord) -> str:
    if coord is None:
        return "null"
    return "%.6f,%.6f" % (coord[0], coord[1])


def render_shard(rows: list[dict]) -> str:
    """一个省分片的 TSV 文本；行按代码排序，确定性输出。"""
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


def build_index(records: list[dict], shard_meta: list[dict],
                unresolved: list[dict]) -> dict:
    by_level: dict[str, list[dict]] = {k: [] for k in LEVEL_META}
    for r in records:
        by_level[r["level"]].append(r)
    levels = {}
    for level, meta in LEVEL_META.items():
        rows = by_level[level]
        null_coord = sum(1 for r in rows if r["coord"] is None)
        levels[level] = {
            "label": meta["label"], "codeLen": meta["code_len"],
            "minZoom": meta["min_zoom"], "rows": len(rows),
            "coordNull": null_coord,
        }
    total = len(records)
    null_total = sum(1 for r in records if r["coord"] is None)
    return {
        "layer": "modern",
        "schemaVersion": 1,
        "pk": "code",
        "parentRule": "code prefix: province=2 / city=4 / county=6",
        "coordPolicy": "无权威坐标快照则 coord=null 且 tier=3；禁止上级质心或古地名坐标冒充",
        "levels": levels,
        "coordNull": {"total": total, "null": null_total,
                      "rate": round(null_total / total, 6) if total else 0.0},
        "shards": shard_meta,
        "totals": {"rows": total, "shards": len(shard_meta),
                   "bytes": sum(s["bytes"] for s in shard_meta)},
        "unresolved": {"rows": len(unresolved),
                       "issues": sorted({g["issue"] for g in unresolved})},
        "gaps": [
            "坐标源缺：2MB 代理上限内无可完整下载的带坐标区划快照，本段三级坐标全 null",
            "快照未含港澳台三个省级单元（见 modern_unresolved.tsv）",
            "L4 乡镇 / L5 村 / 世界层 / historical 层不在本段范围",
        ],
    }


# ── 落盘 / 比对 ──────────────────────────────────────────────────────────────

def _sha256_text(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def plan_shards(records: list[dict]) -> dict[str, list[dict]]:
    """按省代码分组；省代码即记录前 2 位。"""
    groups: dict[str, list[dict]] = {}
    for r in records:
        groups.setdefault(r["code"][:2], []).append(r)
    return dict(sorted(groups.items()))


def cmd_update(offline: bool) -> int:
    snap_dir = _latest_snapshot_dir("modood-admin-")
    modood = load_modood(snap_dir)
    coord_index = load_coord_index()
    records, unresolved = build_records(modood, coord_index)

    SHARD_DIR.mkdir(parents=True, exist_ok=True)
    groups = plan_shards(records)
    shard_meta: list[dict] = []
    for prov_code, rows in groups.items():
        prov_name = next((r["name"] for r in rows if r["level"] == "province"), "")
        text = render_shard(rows)
        rel = "shards/CN-%s.tsv" % prov_code
        (MODERN_DIR / rel).write_text(text, encoding="utf-8")
        shard_meta.append({
            "file": rel, "provinceCode": prov_code, "provinceName": prov_name,
            "rows": len(rows), "bytes": len(text.encode("utf-8")),
            "sha256": _sha256_text(text),
        })

    index = build_index(records, shard_meta, unresolved)
    (MODERN_DIR / "_index.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    (MODERN_DIR / "modern_unresolved.tsv").write_text(
        render_unresolved(unresolved), encoding="utf-8")

    export_public(records, unresolved)
    _print_summary(index, unresolved, snap_dir)
    return 0


def export_public(records: list[dict], unresolved: list[dict]) -> None:
    """同名公开子集导出到 luowen-data/data/geo/，附许可标注。"""
    LUOWEN_GEO.mkdir(parents=True, exist_ok=True)
    header = (
        "# 落文 modern 地名 L1-L3 公开子集（CC BY 4.0 整理层；底层政府公开信息 / WTFPL 快照）\n"
        "# 主键=官方区划代码；coord=null 表示本段无权威坐标来源，禁止据此反推质心。\n"
    )
    body = render_shard(records)
    (LUOWEN_GEO / "modern-l123.tsv").write_text(header + body, encoding="utf-8")
    (LUOWEN_GEO / "modern-l123.UNRESOLVED.tsv").write_text(
        render_unresolved(unresolved), encoding="utf-8")
    (LUOWEN_GEO / "LICENSE-modern.txt").write_text(
        "modern-l123.tsv：结构化整理层 CC BY 4.0（署名：落文项目）。\n"
        "底层行政区划名称与代码为政府公开信息；汇编快照 modood/Administrative-divisions-of-China "
        "为 WTFPL。本段未引入 GeoNames（CC BY 4.0）数据，世界层导出时再补署名。\n",
        encoding="utf-8")


def _print_summary(index: dict, unresolved: list[dict], snap_dir: Path | None) -> None:
    print("BUILD-PLACE-MODERN: 快照=%s" % (snap_dir.name if snap_dir else "<缺>"))
    for level, meta in index["levels"].items():
        print("  %s: 行 %d / 坐标null %d / minZoom %d" % (
            meta["label"], meta["rows"], meta["coordNull"], meta["minZoom"]))
    print("  分片 %d / 字节 %d / 未决 %d" % (
        index["totals"]["shards"], index["totals"]["bytes"], len(unresolved)))


def cmd_check() -> int:
    snap_dir = _latest_snapshot_dir("modood-admin-")
    modood = load_modood(snap_dir)
    coord_index = load_coord_index()
    records, unresolved = build_records(modood, coord_index)
    groups = plan_shards(records)

    problems: list[str] = []
    if not MODERN_DIR.is_dir():
        print("CHECK: 产物目录不存在 %s" % MODERN_DIR)
        return 1

    for prov_code, rows in groups.items():
        rel = "shards/CN-%s.tsv" % prov_code
        expected = render_shard(rows)
        path = MODERN_DIR / rel
        if not path.exists():
            problems.append("%s：缺分片" % rel)
            continue
        actual = path.read_text(encoding="utf-8")
        if actual != expected:
            problems.append("%s：内容漂移（行数/字节不一致）" % rel)

    expected_index = build_index(records, [
        {"file": "shards/CN-%s.tsv" % k,
         "provinceCode": k,
         "provinceName": next((r["name"] for r in v if r["level"] == "province"), ""),
         "rows": len(v), "bytes": len(render_shard(v).encode("utf-8")),
         "sha256": _sha256_text(render_shard(v))}
        for k, v in groups.items()
    ], unresolved)
    index_path = MODERN_DIR / "_index.json"
    if not index_path.exists():
        problems.append("_index.json：缺失")
    else:
        actual_index = json.loads(index_path.read_text(encoding="utf-8"))
        if actual_index != expected_index:
            problems.append("_index.json：与重算结果不一致")

    exp_unres = render_unresolved(unresolved)
    unres_path = MODERN_DIR / "modern_unresolved.tsv"
    if not unres_path.exists():
        problems.append("modern_unresolved.tsv：缺失")
    elif unres_path.read_text(encoding="utf-8") != exp_unres:
        problems.append("modern_unresolved.tsv：内容漂移")

    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("BUILD-PLACE-MODERN: CHECK 不一致（%d 件）" % len(problems))
        return 1
    print("BUILD-PLACE-MODERN: CHECK OK（分片 %d / 行 %d）" % (
        len(groups), len(records)))
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="modern 地名 L1-L3 构建（本段）")
    ap.add_argument("--update", action="store_true", help="生成/刷新产物（默认）")
    ap.add_argument("--check", action="store_true", help="重算并比对产物")
    ap.add_argument("--offline", action="store_true", help="只读本地快照，不联网")
    args = ap.parse_args(argv)
    if args.check:
        return cmd_check()
    return cmd_update(offline=args.offline)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
