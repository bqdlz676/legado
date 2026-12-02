#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""一次性坐标快照预处理：GeoNames CN 转储 -> ``coords-*/places.csv``。

为什么独立成脚本
  ``build-place-modern.py`` 保持离线、纯消费已归档的 ``places.csv``（预留钩子
  ``load_coord_index()`` 的接入点）；原始转储到索引表的字段抽取放在本脚本，便于
  复跑与许可审计。本脚本只读快照目录，不联网、不推算坐标、不引入 OSM/ODbL。

输入（``data_scripts/_cache/geonames-cn-20261202/_stage/``）
  - CN.zip / CN.txt：GeoNames 中国全量 gazetteer（CC BY 4.0，署名 © GeoNames）。
  - cities5000.txt：人口 ≥5000 或 PPLA 点位，作为 CN.txt 缺失时的兜底子集。
  - admin1CodesASCII.txt / admin2Codes.txt：上级区划英文名（备用核对）。

输出（``data_scripts/_cache/coords-geonames-cn-20261202/places.csv``）
  列：adminCode,name,lat,lng,level,source,parentName,provinceName,geonameId,featureCode
  - adminCode：GeoNames 无 GB/T 2260 代码，留空；代码精确匹配本轮不命中（实数登记）。
  - name：取 alternateNames 中的中文（CJK）；无中文则该行不参与匹配（不拿拼音冒充）。
  - level：由 featureCode 归类；未归类行不参与装配匹配（保守落空，不猜）。
  - parentName/provinceName：先从 ADM1/ADM2 行自建中文名桥，回填中文上级与省名，
    供构建侧「省 + 父级 + 名称」三元一致性校验。

纪律
  只做抽取、归一与归类；坐标值原样保留 WGS-84，禁止按上级质心/邻近点推算。
  纯标准库；幂等（按 geonameId 排序，两次跑出字节一致）。
"""

from __future__ import annotations

import csv
import json
import re
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
STAGE = ROOT / "data_scripts" / "_cache" / "geonames-cn-20261202"
OUT_DIR = ROOT / "data_scripts" / "_cache" / "coords-geonames-cn-20261202"
OUT_CSV = OUT_DIR / "places.csv"
GNS_DIR = ROOT / "data_scripts" / "_cache" / "gns-derived-20261202"
GNS_OUT_DIR = ROOT / "data_scripts" / "_cache" / "coords-nga-gns-20261202"

SOURCE_TAG = "geonames-cn"
GNS_TAG = "nga-gns"

# GNS 名录层级 -> modern 层级。
GNS_LEVEL = {"province": "province", "prefecture": "city", "county": "county"}
CJK = re.compile(r"[\u4e00-\u9fff]")

# GeoNames featureCode -> modern 层级（与 build-place-modern.LEVEL_META 对齐）。
# ADM* 为区划本体行；PPLA2/3/4 为对应层级驻地；PPL/PPLX 归村级，参与村级保守匹配。
LEVEL_BY_FEATURE = {
    "ADM1": "province", "PPLC": "province",
    "ADM2": "city", "PPLA": "city",
    "ADM3": "county", "PPLA2": "county",
    "ADM4": "street", "PPLA3": "street",
    "PPLA4": "street", "PPL": "village", "PPLX": "village",
}


def _read_dump() -> list[dict]:
    """优先解包 CN.zip；缺包/损坏时回退 cities5000.txt（子集，覆盖率更低）。"""
    rows: list[dict] = []
    cn_zip = STAGE / "CN.zip"
    cn_txt = STAGE / "CN.txt"
    raw_lines: list[str] = []
    if cn_zip.exists():
        try:
            with zipfile.ZipFile(cn_zip) as zf:
                raw_lines = zf.read("CN.txt").decode("utf-8").splitlines()
        except (zipfile.BadZipFile, OSError, KeyError):
            raw_lines = []
    if not raw_lines and cn_txt.exists():
        raw_lines = cn_txt.read_text(encoding="utf-8").splitlines()
    if not raw_lines:
        c5k_zip = STAGE / "cities5000.zip"
        if c5k_zip.exists():
            try:
                with zipfile.ZipFile(c5k_zip) as zf:
                    raw_lines = zf.read("cities5000.txt").decode("utf-8").splitlines()
            except (zipfile.BadZipFile, OSError, KeyError):
                raw_lines = []
        c5k = STAGE / "cities5000.txt"
        if not raw_lines and c5k.exists():
            raw_lines = c5k.read_text(encoding="utf-8").splitlines()
    for ln in raw_lines:
        f = ln.split("\t")
        if len(f) < 15 or f[8] != "CN":
            continue
        rows.append({
            "geonameId": f[0], "name": f[1].strip(), "ascii": f[2].strip(),
            "alt": f[3], "lat": f[4], "lng": f[5],
            "fclass": f[6], "fcode": f[7],
            "admin1": f[10], "admin2": f[11], "admin3": f[12], "admin4": f[13],
        })
    return rows


def _zh_name(alt: str) -> str:
    """取 alternateNames 中最长的 CJK 词（全称优先于简称/缩写）；无中文返回空串。"""
    cand = ""
    for token in alt.split(","):
        token = token.strip()
        if CJK.search(token) and len(token) > len(cand):
            cand = token
    return cand


def main() -> int:
    rows = _read_dump()

    # 第一遍：ADM1/ADM2 行自建中文名桥（admin1 -> 省名；admin1+admin2 -> 地市名）。
    admin1_zh: dict[str, str] = {}
    admin2_zh: dict[tuple[str, str], str] = {}
    for r in rows:
        zh = _zh_name(r["alt"])
        if r["fcode"] == "ADM1" and zh:
            admin1_zh[r["admin1"]] = zh
        elif r["fcode"] == "ADM2" and zh:
            admin2_zh[(r["admin1"], r["admin2"])] = zh

    out: list[dict] = []
    skipped_no_cjk = 0
    for r in rows:
        level = LEVEL_BY_FEATURE.get(r["fcode"], "")
        if not level:
            continue  # 未归类 featureCode 不参与匹配，保守落空
        zh = _zh_name(r["alt"]) or _zh_name(r["name"])
        if not zh:
            skipped_no_cjk += 1
            continue
        try:
            lat, lng = float(r["lat"]), float(r["lng"])
        except ValueError:
            continue
        if not (-90 <= lat <= 90 and -180 <= lng <= 180):
            continue
        prov = admin1_zh.get(r["admin1"], "")
        if level == "city":
            parent = prov
        elif level == "county":
            parent = admin2_zh.get((r["admin1"], r["admin2"]), "")
        else:
            parent = ""
        out.append({
            "adminCode": "", "name": zh, "lat": "%.6f" % lat, "lng": "%.6f" % lng,
            "level": level, "source": SOURCE_TAG, "parentName": parent,
            "provinceName": prov, "geonameId": r["geonameId"],
            "featureCode": r["fcode"],
        })

    out.sort(key=lambda x: int(x["geonameId"]))
    _write_places(out, OUT_CSV)
    print("PREP-COORDS: GeoNames 输出 %d 行（无中文跳过 %d）-> %s" % (
        len(out), skipped_no_cjk, OUT_CSV.relative_to(ROOT)))

    gns_out = _prep_gns()
    print("PREP-COORDS: NGA/GNS 派生输出 %d 行 -> %s" % (
        len(gns_out), (GNS_OUT_DIR / "places.csv").relative_to(ROOT)))
    return 0


def _write_places(out: list[dict], path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    cols = ["adminCode", "name", "lat", "lng", "level", "source",
            "parentName", "provinceName", "geonameId", "featureCode"]
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols, lineterminator="\n")
        w.writeheader()
        w.writerows(out)


def _prep_gns() -> list[dict]:
    """NGA GNS 派生快照（公有领域坐标 + MIT 镜像名录）-> 第二份 places.csv。

    adm 表带 GB 6 位代码，走代码精确匹配；locations 表无代码，走名称+同省唯一匹配。
    坐标原生 WGS-84，不做 GCJ-02/BD-09 偏移。
    """
    out: list[dict] = []
    adm_p = GNS_DIR / "administrative-divisions.json"
    if adm_p.exists():
        for a in json.loads(adm_p.read_text(encoding="utf-8")):
            loc = a.get("location") or {}
            try:
                lat, lng = float(loc["latitude"]), float(loc["longitude"])
            except (KeyError, TypeError, ValueError):
                continue
            if not (-90 <= lat <= 90 and -180 <= lng <= 180):
                continue
            out.append({
                "adminCode": (a.get("code") or "").strip(),
                "name": (a.get("name") or "").strip(),
                "lat": "%.6f" % lat, "lng": "%.6f" % lng,
                "level": GNS_LEVEL.get(a.get("level"), ""),
                "source": GNS_TAG, "parentName": "",
                "provinceName": (loc.get("province") or "").strip(),
                "geonameId": "", "featureCode": "GNS-ADM",
            })
    loc_p = GNS_DIR / "locations.json"
    if loc_p.exists():
        for l in json.loads(loc_p.read_text(encoding="utf-8")):
            try:
                lat, lng = float(l["latitude"]), float(l["longitude"])
            except (KeyError, TypeError, ValueError):
                continue
            if not (-90 <= lat <= 90 and -180 <= lng <= 180):
                continue
            out.append({
                "adminCode": "", "name": (l.get("name") or "").strip(),
                "lat": "%.6f" % lat, "lng": "%.6f" % lng,
                "level": "", "source": GNS_TAG, "parentName": "",
                "provinceName": (l.get("province") or "").strip(),
                "geonameId": "", "featureCode": "GNS-LOC",
            })
    out.sort(key=lambda x: (x["adminCode"], x["name"]))
    _write_places(out, GNS_OUT_DIR / "places.csv")
    return out


if __name__ == "__main__":
    raise SystemExit(main())
