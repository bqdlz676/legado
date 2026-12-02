#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 现代地名同名多候选消歧判别器（离线只读，不回填产品数据，不联网）。

为什么要有这件
  ``coord_unresolved.tsv`` 里 8,721 条现代地名因「同省同名多候选，按纪律不静默择一」
  而坐标留空。本脚本在不改动任何产品数据的前提下，对每条待解行按四级规则链做
  保守判别，产出两份工作表：
    - ``coord_resolved_candidates.tsv``：规则链唯一化的候选判决行（仅候选，是否落库
      由上游决定）；
    - ``coord_unresolved_after.tsv``：仍未判决的行，reason 改写为具体卡在哪一级。

四级规则（按序判决，任一级唯一即停；后续级仍对唯一幸存者做结构校验，校验不过则
判 0 候选，不硬选）
  1. 省过滤：code 前两位（GB/T 2260 省级前缀）在分片省名桥中推出省名，归一后与
     候选 ``provinceName`` 比对，只留同省候选。
  2. 层级过滤：待解行 ``level`` 与候选快照层级（由 featureCode 经上游同一座桥
     ``LEVEL_BY_FEATURE`` 归出）比对，只留同级。
  3. 父级过滤：按 code 截出上级 code，在分片桥中取上级地名，归一后与候选
     ``parentName`` 比对；候选父级名为空视为无反证，保守保留；显式不一致则剔除。
  4. 坐标外包框：用同省同层级全量快照点的经纬度 min/max 生成外包框，框外剔除；
     框内仍剩多个则判「仍多候选」，不填。

纪律边界
  纯标准库；离线；不写随机数、不写当前时间；快照目录由 ``_cache/coords-geonames-cn-*``
  字典序取最新，不在代码里写死日期后缀。只读 ``coord_unresolved.tsv``、快照
  ``places.csv`` 与分片桥；唯一写盘目标是 modern 目录下两份新 tsv，不回填坐标、
  不改既有产品数据。

用法（仓库根）
  python3 data_scripts/resolve-modern-coords.py
  退出码：0 判别完成；1 环境/产物缺失。
"""

from __future__ import annotations

import csv
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MODERN_DIR = ROOT / "app" / "src" / "main" / "assets" / "map" / "modern"
SHARD_DIR = MODERN_DIR / "shards"
UNRESOLVED = MODERN_DIR / "coord_unresolved.tsv"
CANDIDATE_OUT = MODERN_DIR / "coord_resolved_candidates.tsv"
AFTER_OUT = MODERN_DIR / "coord_unresolved_after.tsv"
CACHE_DIR = ROOT / "data_scripts" / "_cache"

# 省名异写归一：GeoNames 转储里内蒙古被标成日文「内モンゴル自治区」，与我方中文桥
# 不一致；比对前先别名归一，再剥行政后缀。
PROVINCE_ALIAS = {"内モンゴル自治区": "内蒙古自治区"}
_PROV_SUFFIX = ("壮族自治区", "回族自治区", "维吾尔自治区", "自治区", "省", "市")
_PARENT_SUFFIX = (
    "朝鲜族自治州", "壮族自治州", "回族自治州", "哈萨克自治州", "蒙古自治州",
    "自治州", "地区", "盟", "市", "县", "区", "省",
)

# featureCode -> 现代层级桥（与 data_scripts/prep-place-coords.LEVEL_BY_FEATURE 对齐；
# 快照 level 列即由此桥归出，本脚本直接复用快照 level 列，此表仅作口径留痕）。
LEVEL_BY_FEATURE = {
    "ADM1": "province", "PPLC": "province",
    "ADM2": "city", "PPLA": "city",
    "ADM3": "county", "PPLA2": "county",
    "ADM4": "street", "PPLA3": "street", "PPLA4": "street",
    "PPL": "village", "PPLX": "village",
}

# 待解层级 -> 上级 code 截取长度（GB/T 2260 代码链：省 2 / 市 4 / 县 6 / 街道 9 / 村 12）。
PARENT_LEN = {"city": 2, "county": 4, "street": 6, "village": 9}

CAND_COLS = ["code", "name", "level", "chosen_geonameId", "lat", "lng",
             "decide_by", "remaining_count"]


def _latest_snapshot_dir() -> Path:
    """glob ``_cache/coords-geonames-cn-*`` 取字典序最新快照目录；缺件硬报错。"""
    dirs = [p for p in CACHE_DIR.glob("coords-geonames-cn-*") if p.is_dir()]
    if not dirs:
        print("RESOLVE-MODERN: FAIL 未找到 coords-geonames-cn-* 离线快照目录", file=sys.stderr)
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


def _norm_core(text: str) -> str:
    """上级地名归一：剥自治州/地区/盟/市/县/区等后缀，供父级名比对。"""
    t = (text or "").strip()
    for suf in _PARENT_SUFFIX:
        if t.endswith(suf):
            t = t[: -len(suf)]
            break
    return t


def _load_places(snapshot_dir: Path) -> dict[str, dict]:
    """读快照 places.csv，geonameId 唯一键；表头见 prep-place-coords 留痕。"""
    csv_path = snapshot_dir / "places.csv"
    if not csv_path.exists():
        print(f"RESOLVE-MODERN: FAIL 快照缺 places.csv：{csv_path}", file=sys.stderr)
        sys.exit(1)
    places: dict[str, dict] = {}
    with csv_path.open(encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            gid = (row.get("geonameId") or "").strip()
            if gid:
                places[gid] = row
    return places


def _load_shard_bridge() -> tuple[dict[str, str], dict[str, str]]:
    """读全部分片，返回 code->name 桥与省级前缀->省名桥（只读产品分片，不改动）。"""
    name_bridge: dict[str, str] = {}
    prov_bridge: dict[str, str] = {}
    for fp in sorted(SHARD_DIR.glob("*.tsv")):
        with fp.open(encoding="utf-8", newline="") as f:
            for row in csv.DictReader(f, delimiter="\t"):
                code = (row.get("code") or row.get("# code") or "").strip()
                if not code:
                    continue
                name_bridge[code] = (row.get("name") or "").strip()
                if (row.get("level") or "").strip() == "province":
                    prov_bridge[code[:2]] = name_bridge[code]
    return name_bridge, prov_bridge


def _build_bbox(places: dict[str, dict]) -> dict[tuple[str, str], tuple[float, float, float, float]]:
    """按 (省核心名, 层级) 聚合全量快照点经纬度 min/max 外包框。"""
    bbox: dict[tuple[str, str], list[float]] = {}
    for row in places.values():
        prov = _norm_province(row.get("provinceName", ""))
        level = (row.get("level") or "").strip()
        if not prov or not level:
            continue
        try:
            lat = float(row["lat"])
            lng = float(row["lng"])
        except (ValueError, KeyError):
            continue
        key = (prov, level)
        if key not in bbox:
            bbox[key] = [lat, lat, lng, lng]
        else:
            b = bbox[key]
            b[0] = min(b[0], lat)
            b[1] = max(b[1], lat)
            b[2] = min(b[2], lng)
            b[3] = max(b[3], lng)
    return {k: tuple(v) for k, v in bbox.items()}


def _parent_ok(cand: dict, parent_core: str, prov_core: str) -> bool:
    """父级比对：父级名空视为无反证保留；显式不一致剔除；直辖市父级即省名亦算相容。"""
    pn = PROVINCE_ALIAS.get((cand.get("parentName") or "").strip(),
                            (cand.get("parentName") or "").strip())
    if not pn:
        return True
    cand_core = _norm_core(pn)
    if parent_core and parent_core != "市辖" and cand_core == parent_core:
        return True
    if cand_core == prov_core:
        return True
    return False


def resolve_row(row: dict, places: dict, name_bridge: dict[str, str],
                prov_bridge: dict[str, str],
                bbox: dict[tuple[str, str], tuple[float, float, float, float]]
                ) -> tuple[dict | None, str, int]:
    """对单条待解行跑四级规则链；返回 (判决行或 None, 剩余 reason, 剩余候选数)。"""
    code = (row.get("code") or row.get("# code") or "").strip()
    name = (row.get("name") or "").strip()
    level = (row.get("level") or "").strip()
    gids = [g.strip() for g in (row.get("candidates") or "").split(";") if g.strip()]

    prov_name = prov_bridge.get(code[:2], "")
    prov_core = _norm_province(prov_name)
    p_len = PARENT_LEN.get(level, 0)
    parent_code = code[:p_len] if p_len else ""
    parent_core = _norm_core(name_bridge.get(parent_code, ""))

    cands = [places[g] for g in gids if g in places]

    # 第 1 级：省过滤
    s1 = [c for c in cands if _norm_province(c.get("provinceName", "")) == prov_core]
    # 第 2 级：层级过滤（快照 level 列即上游 featureCode 桥归出）
    s2 = [c for c in s1 if (c.get("level") or "").strip() == level]
    # 第 3 级：父级过滤
    s3 = [c for c in s2 if _parent_ok(c, parent_core, prov_core)]
    # 第 4 级：同省同层级坐标外包框
    box = bbox.get((prov_core, level))
    s4: list[dict] = []
    for c in s3:
        if box is None:
            s4.append(c)
            continue
        try:
            lat, lng = float(c["lat"]), float(c["lng"])
        except (ValueError, KeyError):
            s4.append(c)
            continue
        minlat, maxlat, minlng, maxlng = box
        if minlat <= lat <= maxlat and minlng <= lng <= maxlng:
            s4.append(c)

    n0, n1, n2, n3, n4 = len(cands), len(s1), len(s2), len(s3), len(s4)

    if n4 == 1:
        # 唯一化落在哪一级：按各级首次唯一的位置写规则链名。
        if n1 == 1:
            chain = "省"
        elif n2 == 1:
            chain = "省+层级"
        elif n3 == 1:
            chain = "省+层级+父级"
        else:
            chain = "省+层级+父级+坐标外包框"
        chosen = s4[0]
        verdict = {
            "code": code, "name": name, "level": level,
            "chosen_geonameId": chosen["geonameId"],
            "lat": chosen["lat"], "lng": chosen["lng"],
            "decide_by": chain, "remaining_count": 1,
        }
        return verdict, "", 1

    if n4 == 0:
        # 0 候选：定位第一次清零的级别。
        if n1 == 0:
            reason = "省过滤后 0 候选"
        elif n2 == 0:
            reason = "层级过滤后 0 候选"
        elif n3 == 0:
            reason = "父级过滤后 0 候选"
        else:
            reason = "坐标外包框后 0 候选"
    else:
        # 多候选：从最后一级向前定位仍剩多个的级别（前几级已收敛到 ≤1 才会进下一级）。
        if n4 > 1:
            reason = f"省+层级+父级+坐标外包框后仍 {n4} 候选"
        elif n3 > 1:
            reason = f"省+层级+父级后仍 {n3} 候选"
        elif n2 > 1:
            reason = f"省+层级后仍 {n2} 候选"
        else:
            reason = f"省过滤后仍 {n1} 候选"
    return None, reason, n4


def main() -> int:
    if not UNRESOLVED.exists():
        print(f"RESOLVE-MODERN: FAIL 待解表缺失：{UNRESOLVED}", file=sys.stderr)
        return 1
    snapshot_dir = _latest_snapshot_dir()
    places = _load_places(snapshot_dir)
    name_bridge, prov_bridge = _load_shard_bridge()
    bbox = _build_bbox(places)

    with UNRESOLVED.open(encoding="utf-8", newline="") as f:
        reader = csv.DictReader(f, delimiter="\t")
        fieldnames = reader.fieldnames or []
        rows = list(reader)

    verdicts: list[dict] = []
    verdict_rows: list[dict] = []
    after_rows: list[dict] = []
    chain_counts: dict[str, int] = {}
    reason_counts: dict[str, int] = {}

    for row in rows:
        verdict, reason, remaining = resolve_row(row, places, name_bridge,
                                                 prov_bridge, bbox)
        if verdict is not None:
            verdicts.append(verdict)
            verdict_rows.append(row)
        else:
            kept = dict(row)
            kept["reason"] = reason
            after_rows.append(kept)
            bucket = reason.split("仍")[0].split("后")[0] + "后" if "仍" in reason else reason
            reason_counts[bucket] = reason_counts.get(bucket, 0) + 1

    # 跨行一致性兜底：一个 geonameId 只对应一个地名单元；若同一快照记录被多个代码
    # 命中，说明快照缺另一单元的同级记录，四条规则无法区分，一律挂起不入选判决表。
    gid_freq: dict[str, int] = {}
    for v in verdicts:
        gid_freq[v["chosen_geonameId"]] = gid_freq.get(v["chosen_geonameId"], 0) + 1
    kept_verdicts: list[dict] = []
    for v, row in zip(verdicts, verdict_rows):
        if gid_freq[v["chosen_geonameId"]] > 1:
            kept = dict(row)
            kept["reason"] = "跨行重复候选：同一快照记录对应多个代码，存疑挂起"
            after_rows.append(kept)
            reason_counts["跨行重复候选"] = reason_counts.get("跨行重复候选", 0) + 1
        else:
            kept_verdicts.append(v)
            chain_counts[v["decide_by"]] = chain_counts.get(v["decide_by"], 0) + 1
    verdicts = kept_verdicts

    # 判决表落盘：按 code 排序，幂等、无时间戳。
    with CANDIDATE_OUT.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerow(CAND_COLS)
        for v in sorted(verdicts, key=lambda x: x["code"]):
            w.writerow([v[c] for c in CAND_COLS])

    # 剩余表：保持原 8 列，仅 reason 改写；表头原样保留首列的 ``# `` 前缀。
    with AFTER_OUT.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=fieldnames, delimiter="\t", lineterminator="\n")
        w.writeheader()
        for r in sorted(after_rows, key=lambda x: (x.get("level") or "", x.get("code") or "")):
            w.writerow(r)

    total = len(rows)
    print(f"RESOLVE-MODERN: 总条数 {total}；唯一判决 {len(verdicts)}；剩余 {len(after_rows)}")
    for chain, n in sorted(chain_counts.items()):
        print(f"  判决链 {chain}: {n}")
    for bucket, n in sorted(reason_counts.items()):
        print(f"  卡点 {bucket}: {n}")
    print(f"  快照目录：{snapshot_dir.name}；判决表 {CANDIDATE_OUT.relative_to(ROOT)}；"
          f"剩余表 {AFTER_OUT.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
