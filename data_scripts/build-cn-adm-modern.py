#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 现代中国省—市—县三级行政区全量 + 古今同名对照（离线，只读本地 shard）。

为什么是这段
  规格要求补现代侧最基础一层：中国三级行政区全量（带中心坐标与行政编码），并做与古地名
  同名的对照。全部数据只从本地 ``map/modern/shards/CN-*.tsv`` 挖，不联网、不碰 books/
  与 dz 缓存；古表只读（ancient_places / terrain_places / village_places），不改其一行。

口径
  - 抽取层级：shard 内 level ∈ {province, city, county}；street / village 不进本表。
  - 编码：沿用 shard 的 GB 前缀码（省 2 位 / 市 4 位 / 县 6 位）；取不到编码留空并降档。
  - 父子链：city.parent_code → province；county.parent_code → city；父名由代码桥解析。
  - 坐标：coord 列 ``lon,lat``；落在中国外包框外（lon 73–135 / lat 3–54）记坐标越界。
  - 同名对照：只做 exact（逐字相等）/ normalized（去私用码与空白后相等）/
    suffix-stripped（去「县/州/府/郡」等行政后缀后核心相等）三档，不做模糊与编辑距离。
  - 一个古名命中多个跨省今地 → 不硬选，进 cn_same_name_unresolved（同名异地多候选）。

性能（降载令）
  - 单进程、纯标准库、禁并行；shard 全量只扫一遍，内存里建一次「名 → 条目」索引，
    古表逐条查内存索引，不对每条古地名重扫 shard（避免平方级）。
  - 输出行排序确定、无时间戳、无随机序；两次连跑四张表字节一致（幂等）。

用法（仓库根）
  nice -n 10 python3 data_scripts/build-cn-adm-modern.py            # 生成四张表
  nice -n 10 python3 data_scripts/build-cn-adm-modern.py --selfcheck # 附 10 县归属自检
  nice -n 10 python3 data_scripts/build-cn-adm-modern.py --sha256    # 只对四张表现有文件算哈希
"""
from __future__ import annotations

import argparse
import glob
import hashlib
import os
import random
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
MODERN = os.path.join(ASSETS, "map", "modern")
SHARD_DIR = os.path.join(MODERN, "shards")
ANCIENT_DIR = os.path.join(ASSETS, "map", "ancient")

ADM_FILE = os.path.join(MODERN, "cn_adm.tsv")
SAME_FILE = os.path.join(MODERN, "cn_same_name.tsv")
ADM_UNRESOLVED = os.path.join(MODERN, "cn_adm_unresolved.tsv")
SAME_UNRESOLVED = os.path.join(MODERN, "cn_same_name_unresolved.tsv")

# 中国外包框（含南海诸岛）；越界记坐标越界，不拿邻区质心冒充。
LON_MIN, LON_MAX = 73.0, 135.0
LAT_MIN, LAT_MAX = 3.0, 54.0

# 行政后缀：古今两侧统一去后缀再比核心。任务限定 县/州/府/郡；今地常见 市/区/旗/盟 一并
# 剥离仅用于取核心名，匹配档仍记 suffix-stripped，不引入任何模糊相似度。
OLD_SUFFIX = ("府", "州", "郡", "县")
NEW_SUFFIX = ("市", "区", "县", "旗", "盟", "州", "府", "郡")

# 快照未含的港澳台省级单元（GB 71/81/82）；shard 缺层级，逐条登记进未解账。
MISSING_PROVINCES = [
    ("71", "台湾省", "shard缺层级"),
    ("81", "香港特别行政区", "shard缺层级"),
    ("82", "澳门特别行政区", "shard缺层级"),
]

# 私用区码（U+E000–F8FF）：古籍缺字落在私用区，归一化时剔除再比对。
PRIVATE_USE = re.compile(r"[\ue000-\uf8ff]")

LEVEL_ORDER = {"province": 0, "city": 1, "county": 2}


# --------------------------------------------------------------------------- #
# 归一化与后缀
# --------------------------------------------------------------------------- #

def norm(text: str) -> str:
    """去私用码、去空白，保留汉字与数字字母；归一后用于相等比较。"""
    text = PRIVATE_USE.sub("", text or "")
    return "".join(text.split()).strip()


def core(text: str, suffixes: tuple[str, ...]) -> str:
    """剥一层行政后缀取核心；单字不剥，避免「县」「州」这类单字互相碰撞。"""
    if len(text) <= 1:
        return text
    for suf in suffixes:
        if text.endswith(suf):
            return text[: -len(suf)]
    return text


def parse_coord(coord: str) -> tuple[str, str]:
    if not coord:
        return "", ""
    parts = coord.split(",")
    if len(parts) != 2:
        return "", ""
    lon, lat = parts[0].strip(), parts[1].strip()
    return lon, lat


def coord_in_china(lon: str, lat: str) -> bool:
    if not lon or not lat:
        return False
    try:
        lo, la = float(lon), float(lat)
    except ValueError:
        return False
    return LON_MIN <= lo <= LON_MAX and LAT_MIN <= la <= LAT_MAX


# --------------------------------------------------------------------------- #
# 第一遍：扫一遍 shard，建内存索引与三级名录
# --------------------------------------------------------------------------- #

def load_shards():
    """扫描 CN shard 一遍，返回三级名录、代码桥、名称索引。

    名称索引只建一次：``exact_idx`` 归一全名 → 条目列表；``core_idx`` 核心名 → 条目列表。
    古表后续只查这两个内存字典，不再回扫 shard。
    """
    provinces: dict[str, dict] = {}
    cities: dict[str, dict] = {}
    counties: dict[str, dict] = {}
    exact_idx: dict[str, list[dict]] = {}
    core_idx: dict[str, list[dict]] = {}

    pattern = os.path.join(SHARD_DIR, "CN-*.tsv")
    for path in sorted(glob.glob(pattern)):
        with open(path, encoding="utf-8") as fh:
            for line in fh:
                line = line.rstrip("\n").rstrip("\r")
                if not line or line.startswith("#"):
                    continue
                p = line.split("\t")
                if len(p) < 12:
                    continue
                code, name, coord, level, parent_code = p[0], p[1], p[3], p[10], p[11]
                if level not in LEVEL_ORDER:
                    continue
                lon, lat = parse_coord(coord)
                row = {
                    "code": code.strip(),
                    "name": name.strip(),
                    "level": level,
                    "parent_code": parent_code.strip(),
                    "lon": lon,
                    "lat": lat,
                    "source": "shard",
                    "confidence": p[9].strip() or "medium",
                }
                if level == "province":
                    provinces[code] = row
                elif level == "city":
                    cities[code] = row
                else:
                    counties[code] = row

                n = norm(name)
                if n:
                    exact_idx.setdefault(n, []).append(row)
                    c = core(n, NEW_SUFFIX)
                    if c:
                        core_idx.setdefault(c, []).append(row)

    # 解析父名（代码桥），不改动原始坐标。
    for city in cities.values():
        city["parent_name"] = provinces.get(city["parent_code"], {}).get("name", "")
    for county in counties.values():
        county["parent_name"] = cities.get(county["parent_code"], {}).get("name", "")

    return provinces, cities, counties, exact_idx, core_idx


# --------------------------------------------------------------------------- #
# 组装 cn_adm 主表 + 未解账
# --------------------------------------------------------------------------- #

def build_adm(provinces, cities, counties):
    adm_rows: list[list[str]] = []
    unresolved: list[list[str]] = []

    # 各省城市坐标成框，用于检出「省中心落在本省城市框外」的异常坐标。
    province_boxes: dict[str, list[list[float]]] = {}
    for city in cities.values():
        if not coord_in_china(city["lon"], city["lat"]):
            continue
        try:
            lo, la = float(city["lon"]), float(city["lat"])
        except ValueError:
            continue
        box = province_boxes.setdefault(city["parent_code"], [[lo, la, lo, la]])
        box[0][0] = min(box[0][0], lo)
        box[0][1] = min(box[0][1], la)
        box[0][2] = max(box[0][2], lo)
        box[0][3] = max(box[0][3], la)

    def emit(row: dict, parent_name: str):
        conf = row["confidence"]
        if not row["lon"] or not row["lat"]:
            conf = "low"
        adm_rows.append([
            row["code"], row["level"], row["name"], parent_name,
            row["lon"], row["lat"], row["source"], conf,
        ])

    for prov in provinces.values():
        bad_coord = not coord_in_china(prov["lon"], prov["lat"])
        if not bad_coord and prov["code"] in province_boxes:
            lo, la = float(prov["lon"]), float(prov["lat"])
            x0, y0, x1, y1 = province_boxes[prov["code"]][0]
            pad = 1.0
            if not (x0 - pad <= lo <= x1 + pad and y0 - pad <= la <= y1 + pad):
                bad_coord = True
        if bad_coord:
            unresolved.append([prov["code"], prov["name"], "province",
                               "坐标越界", "shard", "low"])
        emit(prov, "")

    for city in cities.values():
        if not coord_in_china(city["lon"], city["lat"]):
            unresolved.append([city["code"], city["name"], "city",
                               "坐标越界", "shard", "low"])
        emit(city, city["parent_name"])

    for county in counties.values():
        if not coord_in_china(county["lon"], county["lat"]):
            unresolved.append([county["code"], county["name"], "county",
                               "坐标越界", "shard", "low"])
        emit(county, county["parent_name"])

    # 快照未含的港澳台省级单元：shard 缺层级，登记未解账，不编造坐标。
    for code, name, reason in MISSING_PROVINCES:
        unresolved.append([code, name, "province", reason, "shard", "low"])

    adm_rows.sort(key=lambda r: (LEVEL_ORDER[r[1]], r[0], r[2]))
    unresolved.sort(key=lambda r: (r[3], r[0], r[1]))
    return adm_rows, unresolved


# --------------------------------------------------------------------------- #
# 古表读取（只读）
# --------------------------------------------------------------------------- #

def iter_ancient():
    """产出 (ancient_name, book, line, source_tag)；三份古表列位各自对齐。"""
    specs = [
        ("ancient_places.tsv", 4, 2, 3),   # place 名 / book / line
        ("terrain_places.tsv", 0, 4, 5),
        ("village_places.tsv", 0, 4, 5),
    ]
    for fn, name_col, book_col, line_col in specs:
        path = os.path.join(ANCIENT_DIR, fn)
        if not os.path.exists(path):
            continue
        with open(path, encoding="utf-8") as fh:
            for line in fh:
                line = line.rstrip("\n").rstrip("\r")
                if not line or line.startswith("#"):
                    continue
                p = line.split("\t")
                if len(p) <= max(name_col, book_col, line_col):
                    continue
                yield (p[name_col].strip(), p[book_col].strip(),
                       p[line_col].strip(), fn)


def match_ancient(exact_idx, core_idx):
    """古名逐条查内存索引；返回 (对照行, 未对照行)。"""
    matched: dict[tuple, list[str]] = {}
    unresolved: list[list[str]] = []
    seen_refs: set[tuple[str, str, str]] = set()

    for raw_name, book, line, _fn in iter_ancient():
        a = norm(raw_name)
        if not a or len(a) < 2:
            continue
        anchor = "%s:%s" % (book, line) if book and line else ""

        hits: list[dict] = []
        match_kind = ""
        if a in exact_idx:
            hits = exact_idx[a]
            # 逐字与归一都相等记 exact；仅归一后相等记 normalized。
            match_kind = "exact" if any(h["name"] == raw_name for h in hits) else "normalized"
        else:
            ca = core(a, OLD_SUFFIX)
            if ca and ca in core_idx:
                hits = core_idx[ca]
                match_kind = "suffix-stripped"

        if not hits:
            continue

        # 同名跨省多候选：条目代码去重后仍多于一个，不硬选。
        uniq = {h["code"]: h for h in hits}
        if len(uniq) > 1:
            if not anchor:
                unresolved.append([a, "", str(len(uniq)), "古表无锚行", "", "low"])
            else:
                cand = ";".join(sorted(uniq.keys()))
                unresolved.append([a, "", str(len(uniq)), "同名异地多候选", anchor, "low"])
            continue

        modern = next(iter(uniq.values()))
        if not anchor:
            unresolved.append([a, modern["name"], "1", "古表无锚行", "", "low"])
            continue

        ref_key = (a, modern["code"], anchor)
        if ref_key in seen_refs:
            continue
        seen_refs.add(ref_key)

        conf = {"exact": "high", "normalized": "medium",
                "suffix-stripped": "low"}[match_kind]
        key = (a, modern["code"], anchor)
        matched[key] = [
            raw_name, modern["name"], modern["level"],
            modern["lon"], modern["lat"], match_kind, anchor, conf,
        ]

    same_rows = sorted(matched.values(),
                       key=lambda r: (r[0], r[1], r[6]))
    unresolved.sort(key=lambda r: (r[3], r[0], r[4]))
    return same_rows, unresolved


# --------------------------------------------------------------------------- #
# 落盘 / 哈希 / 自检
# --------------------------------------------------------------------------- #

def write_table(path: str, header: str, rows: list[list[str]]) -> None:
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        fh.write(header + "\n")
        for r in rows:
            fh.write("\t".join("" if v is None else str(v) for v in r) + "\n")


def sha256_of(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def selfcheck(cities, counties, sample_size: int = 10) -> list[str]:
    """随机取 10 个县：核对所属市可解析、县坐标落在本市各县坐标框内。"""
    rng = random.Random(20261203)
    pool = [c for c in counties.values()
            if c["parent_code"] in cities and c["lon"] and c["lat"]]
    rng.shuffle(pool)
    sample = pool[:sample_size]

    # 本市各县坐标成框。
    city_box: dict[str, list[float]] = {}
    for c in pool:
        box = city_box.setdefault(c["parent_code"], [180.0, 90.0, -180.0, -90.0])
        lo, la = float(c["lon"]), float(c["lat"])
        box[0] = min(box[0], lo); box[1] = min(box[1], la)
        box[2] = max(box[2], lo); box[3] = max(box[3], la)

    results = []
    passed = 0
    for county in sample:
        city = cities[county["parent_code"]]
        lo, la = float(county["lon"]), float(county["lat"])
        box = city_box[county["parent_code"]]
        pad = 0.5
        in_box = (box[0] - pad <= lo <= box[2] + pad
                  and box[1] - pad <= la <= box[3] + pad)
        parent_ok = bool(county["parent_name"]) and county["parent_name"] == city["name"]
        ok = in_box and parent_ok
        passed += int(ok)
        results.append(
            "%s %s → %s | 坐标 %s,%s | 市内框 %s | 归属%s | %s"
            % (county["code"], county["name"], city["name"],
               county["lon"], county["lat"],
               "内" if in_box else "外",
               "对" if parent_ok else "错",
               "PASS" if ok else "FAIL"))
    results.append("自检合计：%d/%d 通过" % (passed, len(sample)))
    return results


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="现代中国三级行政区 + 古今同名对照（离线）")
    ap.add_argument("--selfcheck", action="store_true", help="打印 10 县归属自检结果")
    ap.add_argument("--sha256", action="store_true", help="只对四张表现有文件算哈希，不重建")
    args = ap.parse_args(argv)

    if args.sha256:
        for path in (ADM_FILE, SAME_FILE, ADM_UNRESOLVED, SAME_UNRESOLVED):
            if os.path.exists(path):
                print("%s  %s" % (sha256_of(path), os.path.basename(path)))
            else:
                print("MISSING  %s" % os.path.basename(path))
        return 0

    provinces, cities, counties, exact_idx, core_idx = load_shards()
    adm_rows, adm_unresolved = build_adm(provinces, cities, counties)
    same_rows, same_unresolved = match_ancient(exact_idx, core_idx)

    write_table(ADM_FILE,
                "# code\tlevel\tname\tparent_name\tlon\tlat\tsource\tconfidence",
                adm_rows)
    write_table(SAME_FILE,
                "# ancient_name\tmodern_name\tlevel\tlon\tlat\tmatch\t"
                "ancient_ref\tconfidence", same_rows)
    write_table(ADM_UNRESOLVED,
                "# code\tname\tlevel\treason\tsource\tconfidence",
                adm_unresolved)
    write_table(SAME_UNRESOLVED,
                "# ancient_name\tmodern_name\tcandidates\treason\t"
                "ancient_ref\tconfidence", same_unresolved)

    n_prov = sum(1 for r in adm_rows if r[1] == "province")
    n_city = sum(1 for r in adm_rows if r[1] == "city")
    n_county = sum(1 for r in adm_rows if r[1] == "county")
    match_dist: dict[str, int] = {}
    for r in same_rows:
        match_dist[r[5]] = match_dist.get(r[5], 0) + 1

    print("cn_adm: 省 %d / 市 %d / 县 %d" % (n_prov, n_city, n_county))
    print("cn_same_name: %d（%s）" % (len(same_rows),
          ", ".join("%s %d" % (k, v) for k, v in sorted(match_dist.items()))))
    print("cn_adm_unresolved: %d；cn_same_name_unresolved: %d"
          % (len(adm_unresolved), len(same_unresolved)))

    if args.selfcheck:
        print("-- selfcheck --")
        for line in selfcheck(cities, counties):
            print(line)

    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
