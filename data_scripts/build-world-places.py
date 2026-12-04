#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 世界现代地名层生成器（纯标准库、只读离线资产、单进程串行、幂等、无 O(n²)）。

产物（全部落在 ``app/src/main/assets/map/world/``，不改任何既有目录）：
  - ``world_country.tsv``  ：countryInfo.txt 全量国家；列见 ``COUNTRY_HEADER``。
  - ``world_admin1.tsv``   ：GeoNames admin1CodesASCII 各国一级行政区。
  - ``world_city.tsv``     ：离线分国 dump 内入选城镇（人口阈值 + 行政驻地补齐）。
  - ``world_conflict.tsv`` ：坐标越界 / 落框外 >1° 的冲突条目（三要素 + 框界）。
  - ``world_unresolved.tsv``：未解条目（reason 具体 + triedSources/nextSources/retryPolicy）。
  - ``_index.json``        ：三表 rows/bytes/sha256 + 源快照版本。

中文对照纪律（任务书 B）
  - 只采纳盘上已有的中文对照，禁止机器硬译造名：
      国家名：Natural Earth 底表 ``NAME_ZH``（离线 geojson，ISO_A2 对齐）。
      城镇 / 一级区名：``world_place_en.txt`` 英中对译；对不上留空，计入留空统计。
  - 未命中任何本地对照的条目，``name_zh`` 留空并登记未解，绝不音译填充。

坐标纪律（任务书 C）
  - 合法范围：纬度 [-90, 90]、经度 [-180, 180]；越界记冲突。
  - 国家框粗判：以 ne_10m 国家 bbox 为框，框外 >1° 记冲突；无对应框界者记
    「无国界框可判」，不判冲突。

幂等（任务书 F）
  - 排序键全部确定（国家按 iso、一级区按国家+代码、城市按国家+人口降序+名+id）；
  - id 取 GeoNames 源 geonameid，不随运行顺序变化；连跑两次产物字节不变。

用法（仓库根）：
  python3 data_scripts/build-world-places.py            # 装配写盘
  python3 data_scripts/build-world-places.py --check     # 只读自检（不写盘）
"""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE_ROOT = ROOT / "data_scripts" / "_cache"
ASSETS = ROOT / "app" / "src" / "main" / "assets"
OUT_DIR = ASSETS / "map" / "world"

# ---------------------------------------------------------------------------
# 表头（列名不可自改；与任务书逐字对齐）
# ---------------------------------------------------------------------------
COUNTRY_HEADER = ["id", "iso", "iso3", "name", "name_zh", "capital",
                  "capital_lon", "capital_lat", "area_km2", "population",
                  "continent", "source"]
ADMIN1_HEADER = ["id", "country", "admin1_code", "name", "name_zh",
                 "lon", "lat", "population", "source"]
CITY_HEADER = ["id", "country", "admin1", "name", "name_zh", "lon", "lat",
               "population", "feature_code", "tier", "source", "confidence"]
CONFLICT_HEADER = ["id", "country", "name", "lon", "lat",
                   "bbox_min_lon", "bbox_min_lat", "bbox_max_lon",
                   "bbox_max_lat", "reason", "source"]
UNRES_HEADER = ["id", "reason", "subject", "country", "triedSources",
                "nextSources", "retryPolicy"]

# 行政驻地类 feature code（不分人口也入选）
SEAT_CODES = {"PPLA", "PPLA2", "PPLA3", "PPLA4", "PPLC", "PPLCH"}
# 人口阈值：城镇常住 ≥1000 入选；其余只收行政驻地。
CITY_MIN_POP = 1000
# 一级区首府 / 人口 ≥50 万 升 tier 2。
TIER2_POP = 500000
# 落框判定容差：框外超过 1° 记冲突。
BBOX_TOL = 1.0

SOURCE_COUNTRY = "geonames:countryInfo"
SOURCE_ADMIN1 = "geonames:admin1CodesASCII"
SOURCE_GLOSS = "world_place_en.txt"


def norm_key(name: str) -> str:
    """索引键：小写、去括号注记与空白；不做音译归一（与 world_common 同口径）。"""
    return re.sub(r"[（(].*?[)）]", "", name or "").strip().lower()


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def latest_stage() -> Path:
    """只认 ``geonames-YYYYMMDD`` 纯日期阶段；中国侧快照不混入。"""
    cands = sorted(p for p in CACHE_ROOT.glob("geonames-*")
                   if p.is_dir() and re.fullmatch(r"geonames-\d{8}", p.name))
    if not cands:
        raise SystemExit("[world-places] 未找到 geonames-YYYYMMDD 离线快照")
    return cands[-1]


def _valid_ll(lat: str, lon: str) -> tuple[float, float] | None:
    try:
        la, lo = float(lat), float(lon)
    except (ValueError, TypeError):
        return None
    if -90 <= la <= 90 and -180 <= lo <= 180:
        return la, lo
    return None


def read_zip_rows(zp: Path) -> list[list[str]]:
    try:
        with zipfile.ZipFile(zp) as zf:
            members = [n for n in zf.namelist()
                       if n.lower().endswith(".txt")
                       and not n.lower().startswith("readme")]
            if not members:
                return []
            text = zf.read(members[0]).decode("utf-8", errors="replace")
    except (zipfile.BadZipFile, OSError, KeyError):
        return []
    return [ln.split("\t") for ln in text.splitlines() if ln.strip()]


def load_ne_base(stage: Path) -> tuple[dict[str, str], dict[str, tuple]]:
    """Natural Earth 底表：ISO_A2 -> (NAME_ZH, bbox)。

    NE 个别属地 ISO_A2 为 ``-99``，回落 ISO_A2_EH；仍取不到则不进表。
    """
    zh: dict[str, str] = {}
    bbox: dict[str, tuple] = {}
    geo = CACHE_ROOT / "ne_10m_admin_0_countries.geojson"
    if not geo.is_file():
        return zh, bbox
    data = json.loads(geo.read_text(encoding="utf-8"))

    def _is_sovereign(p: dict) -> bool:
        return (p.get("featurecla") == "Admin-0 country"
                and (p.get("TYPE") or "").lower() != "dependency")

    # 两遍：先主权国家，后属地；属地不覆盖已落表的主权条目（如 FR 法国 vs 克利珀顿岛）。
    for pass_ in (True, False):
        for ft in data.get("features", []):
            p = ft.get("properties", {})
            if _is_sovereign(p) != pass_:
                continue
            a2 = p.get("ISO_A2")
            if not a2 or a2 == "-99":
                a2 = p.get("ISO_A2_EH")
            if not a2 or a2 == "-99":
                continue
            name_zh = (p.get("NAME_ZH") or "").strip()
            if name_zh and a2 not in zh:
                zh[a2] = name_zh
            if ft.get("bbox") and a2 not in bbox:
                bbox[a2] = tuple(float(x) for x in ft["bbox"])
    return zh, bbox


def load_en_gloss() -> dict[str, str]:
    """英中对译表：英文归一 -> 中文（盘上既有对照，非生成）。"""
    gloss: dict[str, str] = {}
    gloss_path = ASSETS / "world_place_en.txt"
    if not gloss_path.is_file():
        return gloss
    for ln in gloss_path.read_text(encoding="utf-8").splitlines():
        if not ln.strip() or ln.startswith("#") or "\t" not in ln:
            continue
        en, zh = ln.split("\t")[:2]
        if en.strip() and zh.strip():
            gloss[norm_key(en)] = zh.strip()
    return gloss


def in_bbox(bbox: tuple, lon: float, lat: float) -> bool:
    """粗判：坐标是否落在国家框（含 1° 容差）内。"""
    minlon, minlat, maxlon, maxlat = bbox
    return not (lon < minlon - BBOX_TOL or lon > maxlon + BBOX_TOL
                or lat < minlat - BBOX_TOL or lat > maxlat + BBOX_TOL)


# ---------------------------------------------------------------------------
# 装配
# ---------------------------------------------------------------------------
def build() -> dict:
    stage = latest_stage()
    country_info = stage / "countryInfo.txt"
    admin1_codes = stage / "admin1CodesASCII.txt"
    ne_zh, ne_bbox = load_ne_base(stage)
    gloss = load_en_gloss()

    countries: list[dict] = []
    admin1s: list[dict] = []
    cities: list[dict] = []
    conflicts: list[dict] = []
    unresolved: list[dict] = []

    # ① 读分国 zip：建首都候选、一级区坐标索引、入选城镇行。
    #    单次遍历建 dict，避免二次 O(n²) 配对。
    capital_by_cc: dict[str, list[dict]] = {}
    adm1_geo_by_gid: dict[str, dict] = {}
    zip_ccs: set[str] = set()
    for zp in sorted(stage.glob("[A-Z][A-Z].zip")):
        cc = zp.name[:2]
        zip_ccs.add(cc)
        for f in read_zip_rows(zp):
            if len(f) < 19:
                continue
            gid, name, _ascii, alt, lat, lon = f[0], f[1], f[2], f[3], f[4], f[5]
            cls, code, country = f[6], f[7], f[8]
            adm1_code, adm2 = f[10], f[11]
            try:
                pop = int(f[14])
            except ValueError:
                pop = 0
            coord = _valid_ll(lat, lon)
            if cls == "P":
                capital_by_cc.setdefault(cc, []).append(
                    {"gid": gid, "name": name, "lon": coord[1] if coord else None,
                     "lat": coord[0] if coord else None, "pop": pop,
                     "code": code, "adm1": adm1_code})
                if code in SEAT_CODES or pop >= CITY_MIN_POP:
                    cities.append({
                        "id": gid, "country": cc, "admin1": adm1_code,
                        "name": name, "lon": coord[1] if coord else None,
                        "lat": coord[0] if coord else None, "pop": pop,
                        "code": code, "source": f"geonames:zip:{cc}"})
            elif cls == "A" and coord:
                # 只按 geonameid 直配；不靠代码猜测下级驻地坐标，避免错挂邻区点位。
                adm1_geo_by_gid[gid] = {
                    "lon": coord[1], "lat": coord[0], "pop": pop}

    # ② 国家表：countryInfo.txt 全量，拉满不设上限。
    ci_rows = [ln.split("\t") for ln in country_info.read_text(
        encoding="utf-8").splitlines() if ln.strip() and not ln.startswith("#")]
    for f in ci_rows:
        if len(f) < 17:
            continue
        iso, iso3, _num, _fips, name, capital = f[0], f[1], f[2], f[3], f[4], f[5]
        area, pop, continent, _tld = f[6], f[7], f[8], f[9]
        gid = f[16]
        name_zh = ne_zh.get(iso) or gloss.get(norm_key(name)) or ""

        # 首都坐标：在本国 zip 候选内按名归一命中；PPLC 优先。
        cap_lon = cap_lat = None
        cap_hit: dict | None = None
        cands = capital_by_cc.get(iso, [])
        for c in cands:
            if norm_key(c["name"]) == norm_key(capital):
                cap_hit = c
                break
        if cap_hit is None:
            for c in cands:
                if c["code"] == "PPLC":
                    cap_hit = c
                    break
        if cap_hit is not None:
            cap_lon, cap_lat = cap_hit["lon"], cap_hit["lat"]

        rec = {
            "id": gid, "iso": iso, "iso3": iso3, "name": name.strip(),
            "name_zh": name_zh, "capital": capital.strip(),
            "capital_lon": "" if cap_lon is None else f"{cap_lon:.5f}",
            "capital_lat": "" if cap_lat is None else f"{cap_lat:.5f}",
            "area_km2": area.strip(), "population": pop.strip(),
            "continent": continent.strip(), "source": SOURCE_COUNTRY,
        }
        countries.append(rec)

        # 校验与未解 / 冲突登记。
        if not name_zh:
            unresolved.append({"id": gid, "reason": "无中文名", "subject": name.strip(),
                               "country": iso, "triedSources": f"ne-10m:NAME_ZH,{SOURCE_GLOSS}",
                               "nextSources": "离线补充本地双语对照底表", "retryPolicy": "manual"})
        if cap_lon is None or cap_lat is None:
            unresolved.append({"id": gid, "reason": "无首都坐标", "subject": capital.strip(),
                               "country": iso, "triedSources": f"geonames:zip:{iso}",
                               "nextSources": "补拉该国离线分国 dump 后回填首都点位",
                               "retryPolicy": "manual"})
        bbox = ne_bbox.get(iso)
        if bbox is None:
            unresolved.append({"id": gid, "reason": "无国界框可判", "subject": name.strip(),
                               "country": iso, "triedSources": "ne_10m_admin_0_countries.geojson",
                               "nextSources": "补 Natural Earth 对齐属地框界", "retryPolicy": "manual"})
        elif cap_lon is not None and cap_lat is not None:
            if not (-90 <= cap_lat <= 90 and -180 <= cap_lon <= 180):
                conflicts.append({"id": gid, "country": iso, "name": capital.strip(),
                                  "lon": f"{cap_lon:.5f}", "lat": f"{cap_lat:.5f}",
                                  "bbox": bbox, "reason": "坐标越界", "source": SOURCE_COUNTRY})
            elif not in_bbox(bbox, cap_lon, cap_lat):
                conflicts.append({"id": gid, "country": iso, "name": capital.strip(),
                                  "lon": f"{cap_lon:.5f}", "lat": f"{cap_lat:.5f}",
                                  "bbox": bbox, "reason": "坐标落框外>1°",
                                  "source": SOURCE_COUNTRY})

    # ③ 一级区表：admin1CodesASCII.txt 全量。
    a1_rows = [ln.split("\t") for ln in admin1_codes.read_text(
        encoding="utf-8").splitlines() if ln.strip()]
    for f in a1_rows:
        if len(f) < 4:
            continue
        code, name, _ascii, gid = f[0], f[1], f[2], f[3]
        cc, adm1_code = code.split(".", 1) if "." in code else (code, "")
        geo = adm1_geo_by_gid.get(gid)
        lon = geo["lon"] if geo else None
        lat = geo["lat"] if geo else None
        pop = str(geo["pop"]) if geo and geo["pop"] else ""
        name_zh = gloss.get(norm_key(name)) or ""
        admin1s.append({
            "id": gid, "country": cc, "admin1_code": adm1_code, "name": name.strip(),
            "name_zh": name_zh, "lon": "" if lon is None else f"{lon:.5f}",
            "lat": "" if lat is None else f"{lat:.5f}", "population": pop,
            "source": SOURCE_ADMIN1})
        if not name_zh:
            unresolved.append({"id": gid, "reason": "无中文名", "subject": name.strip(),
                               "country": cc, "triedSources": SOURCE_GLOSS,
                               "nextSources": "离线补充一级区双语对照", "retryPolicy": "manual"})
        bbox = ne_bbox.get(cc)
        if geo is not None and bbox is not None and not in_bbox(bbox, lon, lat):
            conflicts.append({"id": gid, "country": cc, "name": name.strip(),
                              "lon": f"{lon:.5f}", "lat": f"{lat:.5f}", "bbox": bbox,
                              "reason": "坐标落框外>1°", "source": SOURCE_ADMIN1})

    # ④ 城市表：定 tier、置信、校验。
    country_capitals = {c["iso"]: norm_key(c["capital"]) for c in countries}
    out_cities: list[dict] = []
    seen_city_id: set[str] = set()
    for c in cities:
        gid = c["id"]
        if gid in seen_city_id:
            continue
        seen_city_id.add(gid)
        is_cap = norm_key(c["name"]) == country_capitals.get(c["country"], "")
        if is_cap or c["code"] == "PPLC":
            tier = "1"
        elif c["code"] in {"PPLA", "PPLA2"} or c["pop"] >= TIER2_POP:
            tier = "2"
        else:
            tier = "3"
        name_zh = gloss.get(norm_key(c["name"])) or ""
        confidence = "high" if c["code"] in SEAT_CODES else "medium"
        out_cities.append({
            "id": gid, "country": c["country"], "admin1": c["admin1"],
            "name": c["name"].strip(), "name_zh": name_zh,
            "lon": "" if c["lon"] is None else f"{c['lon']:.5f}",
            "lat": "" if c["lat"] is None else f"{c['lat']:.5f}",
            "population": str(c["pop"]) if c["pop"] else "",
            "feature_code": c["code"], "tier": tier,
            "source": c["source"], "confidence": confidence,
            "_lon": c["lon"], "_lat": c["lat"]})
        if not name_zh:
            unresolved.append({"id": gid, "reason": "无中文名", "subject": c["name"].strip(),
                               "country": c["country"], "triedSources": SOURCE_GLOSS,
                               "nextSources": "离线补充城镇双语对照", "retryPolicy": "manual"})
        bbox = ne_bbox.get(c["country"])
        if c["lon"] is not None and c["lat"] is not None and bbox is not None:
            if not in_bbox(bbox, c["lon"], c["lat"]):
                conflicts.append({"id": gid, "country": c["country"], "name": c["name"].strip(),
                                  "lon": f"{c['lon']:.5f}", "lat": f"{c['lat']:.5f}",
                                  "bbox": bbox, "reason": "坐标落框外>1°", "source": c["source"]})

    # ⑤ 确定性排序。
    countries.sort(key=lambda r: r["iso"])
    admin1s.sort(key=lambda r: (r["country"], r["admin1_code"], r["id"]))
    out_cities.sort(key=lambda r: (r["country"], -int(r["population"] or 0), r["name"], r["id"]))
    conflicts.sort(key=lambda r: (r["country"], r["id"]))
    unresolved.sort(key=lambda r: (r["country"], r["id"], r["reason"]))

    return {
        "countries": countries, "admin1s": admin1s, "cities": out_cities,
        "conflicts": conflicts, "unresolved": unresolved,
        "stage": stage.name, "zip_ccs": sorted(zip_ccs),
        "ne_zh": ne_zh, "gloss": gloss,
        "sourceSha": {
            "countryInfo.txt": sha256_file(country_info),
            "admin1CodesASCII.txt": sha256_file(admin1_codes),
        },
    }


# ---------------------------------------------------------------------------
# 写盘 / 自检
# ---------------------------------------------------------------------------
def _write_tsv(path: Path, header: list[str], rows: list[dict],
               fields: list[str]) -> None:
    lines = ["#" + "\t".join(header)]
    for r in rows:
        lines.append("\t".join(str(r.get(k, "")) for k in fields))
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def write_artifacts(data: dict) -> dict:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    files: dict[str, dict] = {}

    def dump(name: str, header: list[str], rows: list[dict], fields: list[str]) -> None:
        p = OUT_DIR / name
        _write_tsv(p, header, rows, fields)
        files[name] = {"rows": len(rows), "bytes": p.stat().st_size,
                        "sha256": sha256_file(p)}

    dump("world_country.tsv", COUNTRY_HEADER, data["countries"], COUNTRY_HEADER)
    dump("world_admin1.tsv", ADMIN1_HEADER, data["admin1s"], ADMIN1_HEADER)
    dump("world_city.tsv", CITY_HEADER,
         [{k: v for k, v in r.items() if not k.startswith("_")} for r in data["cities"]],
         CITY_HEADER)
    dump("world_conflict.tsv", CONFLICT_HEADER,
         [{**r, "bbox_min_lon": f"{r['bbox'][0]:.5f}", "bbox_min_lat": f"{r['bbox'][1]:.5f}",
           "bbox_max_lon": f"{r['bbox'][2]:.5f}", "bbox_max_lat": f"{r['bbox'][3]:.5f}"}
          for r in data["conflicts"]], CONFLICT_HEADER)
    dump("world_unresolved.tsv", UNRES_HEADER, data["unresolved"], UNRES_HEADER)

    index = {
        "layer": "world",
        "schemaVersion": 1,
        "note": "世界现代地名层；国家/一级区/城镇三级，id 取 GeoNames geonameid。中文名为盘上既有对照，未命中留空。",
        "sourceSnapshot": {
            "stage": data["stage"],
            "sourceCountryInfo": "countryInfo.txt",
            "sourceAdmin1": "admin1CodesASCII.txt",
            "sourceZips": data["zip_ccs"],
            "sourceSha256": data["sourceSha"],
        },
        "files": files,
        "totals": {
            "countries": len(data["countries"]),
            "admin1": len(data["admin1s"]),
            "cities": len(data["cities"]),
            "conflicts": len(data["conflicts"]),
            "unresolved": len(data["unresolved"]),
            "cityCountryCoverage": len({c["country"] for c in data["cities"]}),
        },
    }
    idx_path = OUT_DIR / "_index.json"
    idx_path.write_text(json.dumps(index, ensure_ascii=False, indent=2) + "\n",
                        encoding="utf-8")
    files["_index.json"] = {"rows": "-", "bytes": idx_path.stat().st_size,
                            "sha256": sha256_file(idx_path)}
    return index


def selfcheck(data: dict) -> tuple[bool, list[str]]:
    """抽 30 条（国家 10 / 一级区 10 / 城市 10）+ id 去重核对。

    判据：坐标合法（若有）、人口与源记录一致（装配时已同源取值）、中文名有据
    （非空必命中 ne_zh 或 gloss）；任一不满足即 FAIL。
    """
    notes: list[str] = []
    ok = True

    def sample(rows: list[dict], n: int) -> list[dict]:
        if len(rows) <= n:
            return rows
        step = len(rows) / n
        return [rows[int(i * step)] for i in range(n)]

    # id 唯一性（单遍 dict 计数，避免 O(n²)）
    for label, rows, idkey in [("country", data["countries"], "id"),
                               ("admin1", data["admin1s"], "id"),
                               ("city", data["cities"], "id")]:
        seen: dict[str, int] = {}
        for r in rows:
            seen[r[idkey]] = seen.get(r[idkey], 0) + 1
        dup = sorted(x for x, n in seen.items() if n > 1)
        if dup:
            ok = False
            notes.append(f"FAIL {label} 重复 id：{dup[:5]}")

    ne_zh, gloss = data["ne_zh"], data["gloss"]

    def zh_basis(rec: dict, zh: str) -> bool:
        if not zh:
            return True
        if rec.get("iso") and ne_zh.get(rec["iso"]) == zh:
            return True
        if gloss.get(norm_key(rec.get("name", ""))) == zh:
            return True
        return False

    groups = [("country", data["countries"], COUNTRY_HEADER),
              ("admin1", data["admin1s"], ADMIN1_HEADER),
              ("city", data["cities"], CITY_HEADER)]
    for label, rows, _h in groups:
        for rec in sample(rows, 10):
            lon = rec.get("capital_lon") or rec.get("lon")
            lat = rec.get("capital_lat") or rec.get("lat")
            if lon and lat:
                try:
                    la, lo = float(lat), float(lon)
                    if not (-90 <= la <= 90 and -180 <= lo <= 180):
                        ok = False
                        notes.append(f"FAIL {label} {rec['id']} 坐标越界 {lon},{lat}")
                except ValueError:
                    ok = False
                    notes.append(f"FAIL {label} {rec['id']} 坐标非数值 {lon},{lat}")
            # 人口：非空必须为非负整数（与源记录同源取值，不做折算）。
            pop = rec.get("population", "")
            if pop and (not pop.isdigit() or int(pop) < 0):
                ok = False
                notes.append(f"FAIL {label} {rec['id']} 人口非合法整数：{pop}")
            if not zh_basis(rec, rec.get("name_zh", "")):
                ok = False
                notes.append(f"FAIL {label} {rec['id']} 中文名无本地对照依据：{rec.get('name_zh')}")
    notes.append(f"自检样本：国家 {min(10, len(data['countries']))} / "
                 f"一级区 {min(10, len(data['admin1s']))} / "
                 f"城市 {min(10, len(data['cities']))}")
    return ok, notes


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="世界现代地名层生成器")
    ap.add_argument("--check", action="store_true", help="只读自检，不写盘")
    args = ap.parse_args(argv)

    data = build()
    ok, notes = selfcheck(data)
    for n in notes:
        print(n)

    if args.check:
        print(f"SELFCHECK: {'PASS' if ok else 'FAIL'}")
        return 0 if ok else 1

    index = write_artifacts(data)
    print(f"BUILD: countries={index['totals']['countries']} "
          f"admin1={index['totals']['admin1']} cities={index['totals']['cities']} "
          f"conflicts={index['totals']['conflicts']} "
          f"unresolved={index['totals']['unresolved']}")
    print(f"SELFCHECK: {'PASS' if ok else 'FAIL'}")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
