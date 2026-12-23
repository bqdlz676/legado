#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""村域第二源探测 · 国家统计局 12 位村级区划名录（本地 2023-06-30 口径镜像）匹配抽验。

为什么要有这件
  一轮双源 8,515 条 no-second-source：GeoNames 单源多候选、NGA GNS 村/乡镇层近空。
  本脚本在**纯离线、只读**前提下，把这 8,515 条逐条对 modood 汇编镜像里的
  统计用区划代码名录（村 12 位 / 乡镇 9 位 / 区县 6 位 / 地市 4 位）做：
    1. code 在名录内是否存在；
    2. 名录名称与台账名称核心名是否一致；
    3. 名录记录的上级链（市/区县/乡镇）与 GB/T 2260 截码是否一致。
  名录本身**不含坐标**，所以本脚本不计算两源距离；坐标能否落地另判（需第三源）。

口径与纪律
  - 名录快照：``_cache/modood-admin-20261202/``（底层为国家统计局/民政部政府公开
    信息，汇编 WTFPL；数据时点 2023-06-30，2024-10 后统计局不再公开具体代码）。
  - 纯标准库；不联网；不写产品数据；不跑编译；不做 git 写操作。
  - 抽样 200 条：按 code+name 排序后等距步进，确定性可复现；另跑全量 8,515 对账。
  - 判决只落本目录产物，不回填台账。

用法（仓库根）
  python3 data_scripts/_cache/source-probe-20261205/probe_stats_dir.py
"""

from __future__ import annotations

import csv
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent.parent
CACHE = ROOT / "data_scripts" / "_cache"
ROUND1 = CACHE / "place-round1-dual-src-20261204.tsv"
MOD = CACHE / "modood-admin-20261202"
OUT_DIR = CACHE / "source-probe-20261205"

SAMPLE_N = 200

# 行政/村居后缀，剥两侧后比核心名；民族族尾（X族）再剥一层。
_SUFFIXES = (
    "自治州", "自治县", "自治旗", "地区", "盟",
    "街道办事处", "街道", "社区居委会", "村委会", "居委会",
    "镇", "乡", "区", "市", "县", "旗", "社区", "村",
)
_ETHNIC_TAIL = re.compile(r"[一-鿿]{1,4}族$")


def core_name(text: str) -> str:
    """剥行政后缀与民族族尾，返回核心名；空串视为无反证。"""
    t = (text or "").strip()
    for _ in range(4):
        for suf in _SUFFIXES:
            if t.endswith(suf):
                t = t[: -len(suf)]
                break
        t2 = _ETHNIC_TAIL.sub("", t)
        if t2 == t:
            break
        t = t2
    return t


def load_modood() -> dict:
    provinces = {x["code"]: x["name"] for x in
                 json.loads((MOD / "provinces.json").read_text(encoding="utf-8"))}
    cities = {x["code"]: x for x in
              json.loads((MOD / "cities.json").read_text(encoding="utf-8"))}
    areas = {x["code"]: x for x in
             json.loads((MOD / "areas.json").read_text(encoding="utf-8"))}
    streets: dict[str, dict] = {}
    with (MOD / "streets.csv").open(encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            streets[row["code"].strip()] = row
    villages: dict[str, dict] = {}
    with (MOD / "villages.csv").open(encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            villages[row["code"].strip()] = row
    return {"provinces": provinces, "cities": cities, "areas": areas,
            "streets": streets, "villages": villages}


def lookup(level: str, code: str, mod: dict) -> tuple[dict | None, str]:
    """按层级取名录记录；返回 (记录, 表名)。"""
    if level == "village":
        return mod["villages"].get(code), "villages"
    if level == "street":
        return mod["streets"].get(code), "streets"
    if level == "county":
        return mod["areas"].get(code), "areas"
    if level == "city":
        rec = mod["cities"].get(code)
        if rec is None and code[:2] in mod["provinces"]:
            return {"name": mod["provinces"][code[:2]]}, "provinces"
        return rec, "cities"
    return None, "?"


def parent_ok(level: str, code: str, rec: dict) -> bool:
    """名录记录上级链与截码一致性校验；缺字段视为无反证（保守通过）。"""
    if level == "village":
        return (rec.get("streetCode", "") == code[:9]
                and rec.get("areaCode", "") == code[:6]
                and rec.get("cityCode", "") == code[:4]
                and rec.get("provinceCode", "") == code[:2])
    if level == "street":
        return (rec.get("areaCode", "") == code[:6]
                and rec.get("cityCode", "") == code[:4])
    if level == "county":
        return (rec.get("cityCode", "") == code[:4]
                and rec.get("provinceCode", "") == code[:2])
    if level == "city":
        prov = rec.get("provinceCode") or ""
        return prov == "" or prov == code[:2]
    return True


def load_round1() -> list[dict]:
    """读一轮双源表，聚合到 code+name 一条；只留 no-second-source。"""
    agg: dict[tuple[str, str], dict] = {}
    with ROUND1.open(encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f, delimiter="\t"):
            if row["verdict"].strip() != "no-second-source":
                continue
            key = (row["code"].strip(), row["name"].strip())
            entry = agg.setdefault(key, {
                "code": row["code"].strip(),
                "name": row["name"].strip(),
                "level": row["level"].strip(),
                "gn": [],
            })
            if row["gn_id"].strip():
                entry["gn"].append({
                    "id": row["gn_id"].strip(),
                    "name": row["gn_name"].strip(),
                    "lat": row["gn_lat"].strip(),
                    "lng": row["gn_lng"].strip(),
                })
    return sorted(agg.values(), key=lambda e: (e["code"], e["name"]))


def evaluate(entry: dict, mod: dict) -> dict:
    rec, table = lookup(entry["level"], entry["code"], mod)
    out = dict(entry)
    out["dir_table"] = table
    if rec is None:
        out["dir_found"] = 0
        out["dir_name"] = ""
        out["name_match"] = 0
        out["parent_match"] = 0
        out["verdict"] = "dir-missing"
        return out
    dir_name = rec.get("name", "")
    name_match = core_name(dir_name) == core_name(entry["name"])
    p_ok = parent_ok(entry["level"], entry["code"], rec)
    out["dir_found"] = 1
    out["dir_name"] = dir_name
    out["name_match"] = int(name_match)
    out["parent_match"] = int(p_ok)
    if name_match and p_ok:
        out["verdict"] = "dir-name-parent-ok"
    elif name_match:
        out["verdict"] = "dir-name-only"
    else:
        out["verdict"] = "dir-name-mismatch"
    return out


def main() -> int:
    mod = load_modood()
    entries = load_round1()
    results = [evaluate(e, mod) for e in entries]

    # 等距抽 200 条（确定性，分数索引保证恰好 200）。
    n = len(results)
    sample = [results[round(i * (n - 1) / (SAMPLE_N - 1))] for i in range(SAMPLE_N)]

    def tally(rows: list[dict]) -> dict[str, int]:
        t = {"n": len(rows), "dir_found": 0, "name_match": 0,
             "parent_match": 0, "ok": 0, "dir_missing": 0,
             "name_only": 0, "name_mismatch": 0}
        for r in rows:
            t["dir_found"] += r["dir_found"]
            t["name_match"] += r["name_match"]
            t["parent_match"] += r["parent_match"]
            if r["verdict"] == "dir-name-parent-ok":
                t["ok"] += 1
            elif r["verdict"] == "dir-missing":
                t["dir_missing"] += 1
            elif r["verdict"] == "dir-name-only":
                t["name_only"] += 1
            else:
                t["name_mismatch"] += 1
        return t

    full = tally(results)
    samp = tally(sample)

    cols = ["code", "name", "level", "dir_table", "dir_found", "dir_name",
            "name_match", "parent_match", "verdict", "gn"]
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    with (OUT_DIR / "sample200-stats-dir.tsv").open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols, delimiter="\t", lineterminator="\n")
        w.writeheader()
        for r in sample:
            w.writerow({k: (";".join(g["id"] for g in r["gn"]) if k == "gn" else r.get(k, "")) for k in cols})

    with (OUT_DIR / "probe-stats-dir-summary.txt").open("w", encoding="utf-8") as f:
        f.write("国家统计局村级区划名录（本地 2023-06-30 口径镜像）匹配探测\n")
        f.write(f"全量 no-second-source：{full['n']} 条\n")
        f.write(f"  名录在表：{full['dir_found']}  名称一致：{full['name_match']}  "
                 f"上级链一致：{full['parent_match']}\n")
        f.write(f"  名称+链全过：{full['ok']}  仅名称：{full['name_only']}  "
                 f"名称不符：{full['name_mismatch']}  名录缺件：{full['dir_missing']}\n")
        f.write(f"抽验样本：{samp['n']} 条（排序后分数索引等距抽取）\n")
        f.write(f"  名录在表：{samp['dir_found']}  名称一致：{samp['name_match']}  "
                 f"上级链一致：{samp['parent_match']}\n")
        f.write(f"  名称+链全过：{samp['ok']}  仅名称：{samp['name_only']}  "
                 f"名称不符：{samp['name_mismatch']}  名录缺件：{samp['dir_missing']}\n")
        f.write("\n注：名录不含坐标；本探测不计算两源距离，坐标落地需另接第三源。\n")

    print("PROBE-STATS-DIR: 全量", full)
    print("PROBE-STATS-DIR: 样本", samp)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
