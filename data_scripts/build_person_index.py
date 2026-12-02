#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · D-02R2 人物接消费：三向索引 + 多 id 归并（可重跑，幂等，离线）

输入（只读）：
  app/src/main/assets/people/person_l1.txt       L1 人物主表（id/本名/aliases/生/卒/身份/国别/source/confidence）
  app/src/main/assets/people/person_l1_map.tsv   l1_id -> main_id 映射（match_type/confidence）

输出（本单独占，均在 app/src/main/assets/people/ 下）：
  person_l1_index.tsv        三向索引：# dim  key  l1_id  本名  confidence
                             dim ∈ dynasty（国别）/ identity（身份，按／拆分）/ century（生卒世纪）
  person_id_merge.tsv        归并表（多 l1 id -> 同一 main_id）：
                             # main_id  l1_ids  count  match_types  min_confidence
  person_alias_conflicts.tsv 别名撞车判决表（同名别名但判定为不同人，禁止合并）：
                             # alias  l1_a  l1_b  judgement  reason

用法：
  python3 data_scripts/build_person_index.py            # 构建并写盘
  python3 data_scripts/build_person_index.py --check    # 只校验，不写盘
"""

import sys
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PEOPLE = ROOT / "app" / "src" / "main" / "assets" / "people"

L1 = PEOPLE / "person_l1.txt"
MAP = PEOPLE / "person_l1_map.tsv"
OUT_INDEX = PEOPLE / "person_l1_index.tsv"
OUT_MERGE = PEOPLE / "person_id_merge.tsv"
OUT_CONFLICT = PEOPLE / "person_alias_conflicts.tsv"

# 5 组别名撞车（2026-12-02 人工核过：生卒/国别/身份互斥，判不同人）
ALIAS_CONFLICTS = [
    ("夷吾", "l1-0027", "l1-0057", "晋惠公（晋君）与管仲（齐相），国别与身份互斥"),
    ("平仲", "l1-0059", "l1-0252", "晏婴（齐相，前6世纪）与寇准（宋宰相，961—1023）"),
    ("长卿", "l1-0069", "l1-0142", "孙武（吴将）与司马相如（汉辞赋家，前179—前118）"),
    ("文长", "l1-0172", "l1-0318", "魏延（蜀将，卒234）与徐渭（明文学家，1521—1593）"),
    ("子敬", "l1-0178", "l1-0199", "鲁肃（吴，172—217）与王献之（晋书法家，344—386）"),
]


def read_l1(path=L1):
    rows = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            p = line.rstrip("\n").split("\t")
            while len(p) < 9:
                p.append("")
            rows.append({
                "id": p[0], "name": p[1], "aliases": p[2], "birth": p[3], "death": p[4],
                "identity": p[5], "dynasty": p[6], "source": p[7], "confidence": p[8],
            })
    return rows


def read_map(path=MAP):
    out = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            p = line.rstrip("\n").split("\t")
            while len(p) < 4:
                p.append("")
            out.append({"l1_id": p[0], "main_id": p[1], "match_type": p[2], "confidence": p[3]})
    return out


def parse_year(s):
    s = (s or "").strip()
    if not s:
        return None
    s = s.replace("公元前", "-").replace("前", "-").replace("年", "")
    try:
        return int(s)
    except ValueError:
        return None


def century_label(year):
    """-551 -> 前6世纪；172 -> 2世纪。世纪按 1..100 为第1世纪。"""
    if year is None:
        return None
    if year < 0:
        return "前%d世纪" % ((abs(year) - 1) // 100 + 1)
    return "%d世纪" % ((year - 1) // 100 + 1)


def build_index(rows):
    out = []
    for r in rows:
        dynasty = r["dynasty"].strip() or "未知"
        out.append(("dynasty", dynasty, r["id"], r["name"], r["confidence"]))
        idents = [x.strip() for x in r["identity"].replace("/", "／").split("／") if x.strip()]
        for ident in (idents or ["未知"]):
            out.append(("identity", ident, r["id"], r["name"], r["confidence"]))
        year = parse_year(r["birth"])
        if year is None:
            year = parse_year(r["death"])
        label = century_label(year) or "未知"
        out.append(("century", label, r["id"], r["name"], r["confidence"]))
    out.sort(key=lambda x: (x[0], x[1], x[2]))
    return out


def build_merge(maps):
    groups = defaultdict(list)
    for m in maps:
        if m["main_id"].strip():
            groups[m["main_id"].strip()].append(m)
    out = []
    for main_id, items in groups.items():
        conf_rank = {"high": 0, "medium": 1, "low": 2}
        min_conf = min((i["confidence"] for i in items), key=lambda c: conf_rank.get(c, 3))
        out.append({
            "main_id": main_id,
            "l1_ids": ",".join(sorted(i["l1_id"] for i in items)),
            "count": len(items),
            "match_types": ",".join(sorted({i["match_type"] for i in items})),
            "min_confidence": min_conf,
        })
    out.sort(key=lambda x: (-x["count"], x["main_id"]))
    return out


def write_tsv(path, header, rows):
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(header + "\n")
        for r in rows:
            f.write("\t".join(str(x) for x in r) + "\n")


def main():
    if not L1.exists() or not MAP.exists():
        print("INPUT-MISSING: %s / %s" % (L1, MAP))
        return 2
    rows = read_l1()
    maps = read_map()
    index = build_index(rows)
    merge = build_merge(maps)
    stats = defaultdict(int)
    for dim, key, _pid, _n, _c in index:
        stats[dim] += 1
    if "--check" in sys.argv:
        print("CHECK: people=%d index=%d merge_main=%d" % (len(rows), len(index), len(merge)))
        return 0
    write_tsv(OUT_INDEX, "# dim\tkey\tl1_id\tname\tconfidence", index)
    write_tsv(OUT_MERGE, "# main_id\tl1_ids\tcount\tmatch_types\tmin_confidence",
              [(m["main_id"], m["l1_ids"], m["count"], m["match_types"], m["min_confidence"]) for m in merge])
    write_tsv(OUT_CONFLICT, "# alias\tl1_a\tl1_b\tjudgement\treason",
              [(a, b, c, "distinct", reason) for a, b, c, reason in ALIAS_CONFLICTS])
    print("PEOPLE: %d" % len(rows))
    print("INDEX: dynasty=%d identity=%d century=%d total=%d" %
          (stats["dynasty"], stats["identity"], stats["century"], len(index)))
    print("MERGE: main_ids=%d covered_l1=%d" % (len(merge), sum(m["count"] for m in merge)))
    print("CONFLICT: %d" % len(ALIAS_CONFLICTS))
    return 0


if __name__ == "__main__":
    sys.exit(main())
