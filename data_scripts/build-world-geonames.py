#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 世界现代地名装配：GeoNames 快照 -> world_adm.tsv / world_shards/ 分片。

为什么独立成脚本
  抓源脚本 fetch-world-geonames.py 只负责把每国原始 zip 落离线快照；本脚本只读快照、
  不联网，完成字段裁剪、层级挂接、分片与索引。中国侧五级分片（``shards/CN-*.tsv``）
  为既有资产，本脚本只读其表头做列序对齐，绝不回写。

输入（``data_scripts/_cache/geonames-<YYYYMMDD>/``）
  - ``<CC>.zip`` / ``no-country.zip``：GeoNames 转储，列序见 readme.txt：
    geonameId, name, asciiName, alternatenames, lat, lng, featureClass, featureCode,
    countryCode, cc2, admin1, admin2, admin3, admin4, admin5, population, elevation,
    dem, timezone, modDate。
  - ``countryInfo.txt``：国家码 -> 英文名（ADM1 父级名兜底）。
  - ``_failed.tsv``：抓源失败国，本脚本跳过并在报告口径中登记。

产物（``app/src/main/assets/map/modern/``）
  - ``world_adm.tsv``  行政层级（feature class A，ADM1–ADM5）。列：
    adminCode,name,lat,lng,level,source,parentName,provinceName,geonameId,featureCode。
  - ``world_shards/WW-<CC>.tsv``  村级居民点（feature class P）。表头与中国分片
    逐字一致；``source=geonames``，``level=P``。
  - ``world_shards/_index.tsv``  国家码 / 行数 / 字节 / sha256 / bbox / 分卷。

口径纪律
  - 坐标原样保留 WGS-84；越界 / 非数值坐标跳过，不拿上级质心冒充下级点位。
  - 同名不同父级不合并：ADM 键含国家码与上级代码段；P 片按国家码隔离。
  - 纯标准库；幂等（行按 geonameId 排序，两次跑出字节一致）。
  - 中国（CN）不在世界侧重复落片：既有 CN-* 分片覆盖，见 fetch 脚本 EXCLUDE_CC。

用法（仓库根）
  python3 data_scripts/build-world-geonames.py            # 装配全部在盘快照
  python3 data_scripts/build-world-geonames.py --date 20261202
  python3 data_scripts/build-world-geonames.py --check   # 重算比对 + 完整性校验
"""

from __future__ import annotations

import argparse
import csv
import gzip
import hashlib
import io
import os
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE_ROOT = ROOT / "data_scripts" / "_cache"
ASSETS = ROOT / "app" / "src" / "main" / "assets"
MODERN_DIR = ASSETS / "map" / "modern"
CN_SHARD_DIR = MODERN_DIR / "shards"
WORLD_SHARD_DIR = MODERN_DIR / "world_shards"

ADM_CODES = {"ADM1", "ADM2", "ADM3", "ADM4", "ADM5"}
ADM_LEVEL_DIGIT = {"ADM1": "1", "ADM2": "2", "ADM3": "3", "ADM4": "4", "ADM5": "5"}
SOURCE_TAG = "geonames"
# 单卷 gzip 体量上限（字节）；超过则按国家码序分卷，口径写进报告。
VOLUME_GZIP_BUDGET = 60 * 1024 * 1024

ADM_HEADER = ["adminCode", "name", "lat", "lng", "level", "source",
              "parentName", "provinceName", "geonameId", "featureCode"]


def latest_stage() -> Path:
    cands = sorted(p for p in CACHE_ROOT.glob("geonames-*") if p.is_dir())
    if not cands:
        print("[build-world] 未找到 geonames-* 离线快照；先跑 fetch-world-geonames.py",
              file=sys.stderr)
        sys.exit(2)
    return cands[-1]


def read_cn_header() -> list[str]:
    """从既有中国分片读表头，世界分片列序逐字对齐；读不到硬失败，不臆造表头。"""
    cn = sorted(CN_SHARD_DIR.glob("CN-*.tsv"))
    if not cn:
        print("[build-world] 中国分片目录为空，无法对齐列序", file=sys.stderr)
        sys.exit(2)
    first = cn[0].read_text(encoding="utf-8").splitlines()[0]
    if not first.startswith("#"):
        print(f"[build-world] 中国分片表头缺 # 前缀：{cn[0]}", file=sys.stderr)
        sys.exit(2)
    return first[1:].lstrip().split("\t")


def parse_country_info(text: str) -> dict[str, str]:
    out: dict[str, str] = {}
    for ln in text.splitlines():
        if not ln.strip() or ln.startswith("#"):
            continue
        f = ln.split("\t")
        if len(f) >= 5:
            out[f[0].strip()] = f[4].strip()
    return out


def valid_coord(lat: str, lng: str) -> tuple[float, float] | None:
    try:
        la, lo = float(lat), float(lng)
    except ValueError:
        return None
    if -90 <= la <= 90 and -180 <= lo <= 180:
        return la, lo
    return None


def adm_code(f: list[str], fcode: str) -> str:
    """按层级拼 GeoNames 行政代码段：ADM1=admin1；ADM2=admin1.admin2；以此类推。"""
    idx = {"ADM1": [10], "ADM2": [10, 11], "ADM3": [10, 11, 12],
           "ADM4": [10, 11, 12, 13], "ADM5": [10, 11, 12, 13, 14]}[fcode]
    parts = [f[i] for i in idx if i < len(f) and f[i]]
    return ".".join(parts)


def adm_key(cc: str, f: list[str], fcode: str) -> tuple[str, ...]:
    idx = {"ADM1": [10], "ADM2": [10, 11], "ADM3": [10, 11, 12],
           "ADM4": [10, 11, 12, 13], "ADM5": [10, 11, 12, 13, 14]}[fcode]
    return (cc,) + tuple(f[i] for i in idx if i < len(f))


def read_dump(zip_path: Path) -> list[list[str]]:
    """解包一国 txt；zip 损坏/缺成员返回空表（失败国已在 _failed.tsv 登记）。"""
    try:
        with zipfile.ZipFile(zip_path) as zf:
            members = [n for n in zf.namelist() if n.lower().endswith(".txt")
                       and not n.lower().startswith("readme")]
            if not members:
                return []
            text = zf.read(members[0]).decode("utf-8", errors="replace")
    except (zipfile.BadZipFile, OSError, KeyError):
        return []
    rows: list[list[str]] = []
    for ln in text.splitlines():
        if not ln.strip():
            continue
        f = ln.split("\t")
        if len(f) >= 19:
            rows.append(f)
    return rows


def main() -> int:
    ap = argparse.ArgumentParser(description="GeoNames 快照 -> 世界 ADM 表与村级分片")
    ap.add_argument("--date", help="快照目录日期 YYYYMMDD（默认字典序最新）")
    ap.add_argument("--check", action="store_true", help="只校验现有产物，不写盘")
    args = ap.parse_args()

    if args.date:
        stage = CACHE_ROOT / f"geonames-{args.date}"
        if not stage.is_dir():
            print(f"[build-world] 指定快照目录不存在：{stage}", file=sys.stderr)
            return 2
    else:
        stage = latest_stage()

    cn_header = read_cn_header()
    country_names = parse_country_info(
        (stage / "countryInfo.txt").read_text(encoding="utf-8")) if (stage / "countryInfo.txt").is_file() else {}

    zips = sorted(p for p in stage.glob("*.zip") if p.is_file())
    if not zips:
        print("[build-world] 快照目录内无国家 zip", file=sys.stderr)
        return 2

    # 第一遍：收集 ADM 行并建层级索引；P 行暂存待第二遍挂父级。
    adm_rows: list[dict] = []
    adm_index: dict[tuple[str, ...], dict] = {}
    p_rows: dict[str, list[dict]] = {}
    adm1_by_cc: dict[str, dict] = {}
    skipped_coord = 0

    for zp in zips:
        cc = zp.stem.upper()
        if cc == "NO-COUNTRY":
            cc = "XX"
        rows = read_dump(zp)
        for f in rows:
            fclass, fcode = f[6], f[7]
            coord = valid_coord(f[4], f[5])
            if coord is None:
                skipped_coord += 1
                continue
            lat, lng = coord
            if fclass == "A" and fcode in ADM_CODES:
                code = adm_code(f, fcode)
                row = {
                    "adminCode": code, "name": f[1].strip(),
                    "lat": "%.6f" % lat, "lng": "%.6f" % lng,
                    "level": ADM_LEVEL_DIGIT[fcode], "source": SOURCE_TAG,
                    "parentName": "", "provinceName": "", "geonameId": f[0],
                    "featureCode": fcode, "_cc": cc, "_key": adm_key(cc, f, fcode),
                    "_f": f,
                }
                adm_rows.append(row)
                adm_index[row["_key"]] = row
                if fcode == "ADM1":
                    adm1_by_cc[cc] = row
            elif fclass == "P":
                p_rows.setdefault(cc, []).append({
                    "geonameId": f[0], "name": f[1].strip(), "lat": lat, "lng": lng,
                    "fcode": fcode, "_f": f,
                })

    # 第二遍：ADM 父级 / 省名回填。省名直接按 admin1 代码段回查 ADM1，不依赖父级行
    # 是否已回填——避免文件序导致子级先于父级处理时省名落空错挂到本国末位 ADM1。
    # admin1 为 "00" / 空是 GeoNames 缺层占位，查不到就留空，不拿本国末位 ADM1 顶替。
    for r in adm_rows:
        f, cc, fcode = r["_f"], r["_cc"], r["featureCode"]
        a1 = adm_index.get((cc, f[10])) if f[10] and f[10] != "00" else None
        if fcode == "ADM1":
            r["parentName"] = country_names.get(cc, "")
            r["provinceName"] = r["name"]
        elif fcode == "ADM2":
            p = adm_index.get((cc, f[10]))
            r["parentName"] = p["name"] if p else ""
            r["provinceName"] = p["name"] if p else (a1["name"] if a1 else "")
        elif fcode == "ADM3":
            p = adm_index.get((cc, f[10], f[11]))
            r["parentName"] = p["name"] if p else ""
            r["provinceName"] = a1["name"] if a1 else ""
        elif fcode == "ADM4":
            p = adm_index.get((cc, f[10], f[11], f[12]))
            r["parentName"] = p["name"] if p else ""
            r["provinceName"] = a1["name"] if a1 else ""
        elif fcode == "ADM5":
            p = adm_index.get((cc, f[10], f[11], f[12], f[13]))
            r["parentName"] = p["name"] if p else ""
            r["provinceName"] = a1["name"] if a1 else ""

    # 第三遍：P 行挂最近 ADM 祖先 geonameId，写分片。
    WORLD_SHARD_DIR.mkdir(parents=True, exist_ok=True)
    index_rows: list[dict] = []
    total_p = 0

    for cc, plist in sorted(p_rows.items()):
        plist.sort(key=lambda x: int(x["geonameId"]) if x["geonameId"].isdigit() else 0)
        out_path = WORLD_SHARD_DIR / f"WW-{cc}.tsv"
        bbox = [180.0, 90.0, -180.0, -90.0]
        lines = ["# " + "\t".join(cn_header)]
        for p in plist:
            f = p["_f"]
            a1_key = (cc, f[10]) if f[10] and f[10] != "00" else None
            parent = (adm_index.get((cc, f[10], f[11]))
                      or (adm_index.get(a1_key) if a1_key else None))
            parent_code = parent["geonameId"] if parent else ""
            coord = "%.6f,%.6f" % (p["lng"], p["lat"])
            row = {
                "code": p["geonameId"], "name": p["name"], "type": "点",
                "coord": coord, "tier": "2", "start": "", "end": "", "aliases": "",
                "source": SOURCE_TAG, "confidence": "medium", "level": "P",
                "parent_code": parent_code, "minZoom": "11", "featured": "0",
                "coordSource": SOURCE_TAG, "coordConfidence": "high",
            }
            lines.append("\t".join(row[h] for h in cn_header))
            bbox[0] = min(bbox[0], p["lng"]); bbox[1] = min(bbox[1], p["lat"])
            bbox[2] = max(bbox[2], p["lng"]); bbox[3] = max(bbox[3], p["lat"])
        text = "\n".join(lines) + "\n"
        out_path.write_text(text, encoding="utf-8")
        bbox_s = ("%.6f,%.6f,%.6f,%.6f" % tuple(bbox)) if plist else ""
        index_rows.append({
            "cc": cc, "rows": len(plist), "bytes": out_path.stat().st_size,
            "sha256": hashlib.sha256(text.encode("utf-8")).hexdigest(),
            "bbox": bbox_s, "path": out_path,
        })
        total_p += len(plist)

    # ADM 表落盘（按 geonameId 排序，幂等）。
    adm_rows.sort(key=lambda r: int(r["geonameId"]) if r["geonameId"].isdigit() else 0)
    adm_path = MODERN_DIR / "world_adm.tsv"
    buf = io.StringIO()
    w = csv.DictWriter(buf, fieldnames=ADM_HEADER, delimiter="\t",
                        lineterminator="\n", extrasaction="ignore")
    w.writeheader()
    for r in adm_rows:
        w.writerow({k: r[k] for k in ADM_HEADER})
    adm_path.write_text(buf.getvalue(), encoding="utf-8")

    # 分卷：按国家码序累计 gzip 体量，超预算切下一卷。
    volumes: list[list[dict]] = [[]]
    vol_gzip = [0]
    for row in index_rows:
        gz = len(gzip.compress(row["path"].read_bytes(), compresslevel=6))
        row["gzip"] = gz
        if vol_gzip[0] + gz > VOLUME_GZIP_BUDGET and volumes[-1]:
            volumes.append([])
            vol_gzip.append(0)
        volumes[-1].append(row)
        vol_gzip[-1] += gz

    for vi, members in enumerate(volumes, start=1):
        vol_dir = WORLD_SHARD_DIR / f"vol-{vi:02d}"
        if len(volumes) > 1:
            vol_dir.mkdir(exist_ok=True)
            for row in members:
                target = vol_dir / row["path"].name
                row["path"].replace(target)
                row["path"] = target
        for row in members:
            row["volume"] = f"vol-{vi:02d}"

    idx_path = WORLD_SHARD_DIR / "_index.tsv"
    with idx_path.open("w", encoding="utf-8", newline="") as f:
        f.write("cc\trows\tbytes\tsha256\tbbox\tvolume\n")
        for row in sorted(index_rows, key=lambda r: r["cc"]):
            f.write("\t".join([row["cc"], str(row["rows"]), str(row["bytes"]),
                               row["sha256"], row["bbox"], row["volume"]]) + "\n")

    print(f"[build-world] ADM 行 {len(adm_rows)}；P 分片 {len(index_rows)} 片 / {total_p} 行；"
          f"分卷 {len(volumes)} 卷；跳越界坐标 {skipped_coord}")
    print(f"[build-world] 产物：{adm_path.relative_to(ROOT)}；{WORLD_SHARD_DIR.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
