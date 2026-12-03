#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · 星官总目生成器（规格 §四 天文域；283 官 / 1,464 星总目只读汇总层）。

职责：
  - 以仓内已登记的 ``asterisms.csv`` 为锚，聚合 ``asterism_members.csv`` 的成员键
    （starId 序列）与 ``asterism_members_unresolved.tsv`` 的未解位次名，落成总目
    ``assets/astro/asterisms_index.tsv``；
  - 追加《步天歌》《仪象考成》体系中已核名数、但尚未入仓内成员表的传统星官（SUPPLEMENT），
    成员键留空并在源注登记下一个核对库；
  - 本脚本只读既有五张表，不回写成员/星官主表；幂等，``--check`` 只比对不落盘。

口径红线：
  - 传统星数只录有公版出处的官（《步天歌》歌诀 /《仪象考成》卷一恒星总纪 / 厦大论文辑录）；
    出处未核到的留空，不凭印象填数；
  - 成员键必须能在 ``asterism_members.csv`` 中回链； supplement 行成员键一律为空，
    不编造现代星号；SIMBAD 仅作核对，不作来源；不引入 Tycho-2 派生表。

用法（仓库根）：
  python3 data_scripts/astro_build_index.py            # 重写 asterisms_index.tsv
  python3 data_scripts/astro_build_index.py --check     # 只比对不写盘
"""
from __future__ import annotations

import argparse
import csv
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASTRO = ROOT / "app" / "src" / "main" / "assets" / "astro"

ASTERISMS_CSV = ASTRO / "asterisms.csv"
MEMBERS_CSV = ASTRO / "asterism_members.csv"
UNRESOLVED_TSV = ASTRO / "asterism_members_unresolved.tsv"
INDEX_TSV = ASTRO / "asterisms_index.tsv"

COLUMNS = ["code", "name", "alias", "parentGroup", "traditionalStars",
           "memberKeys", "unresolvedMembers", "sourceNote"]

# ─────────────────────────────────────────────────────────────────────────────
# 补充星官（仓内 asterisms.csv 未收、但《步天歌》/《仪象考成》体系有明确名数）。
# 每条：(code, 官方名, 别名, 归属天区, 传统星数, 源注)。
# 传统星数出处：《仪象考成》卷一恒星总纪（四库本，国学大师/搜韵影印）或《丹元子步天歌》
# 歌诀及厦门大学学报论文辑录；成员键留空，待逐星校订后回链成员表。
# ─────────────────────────────────────────────────────────────────────────────
SUPPLEMENT: list[list[str]] = [
    # 紫微垣（《仪象考成》卷一恒星总纪；紫微垣右共三十七座）
    ["tianhuangdadi", "天皇大帝", "", "紫微垣", "1",
     "《仪象考成》卷一恒星总纪「天皇大帝一星」；《步天歌》紫微宫「天皇独在勾陈里」；成员待校订"],
    ["shangshu", "尚书", "", "紫微垣", "5",
     "《仪象考成》卷一恒星总纪「尚书五星」；《步天歌》「尚书以次其位五」；成员待校订"],
    ["tianchuang", "天床", "", "紫微垣", "6",
     "《仪象考成》卷一恒星总纪「天床六星」；《步天歌》「天床六星左枢在」；成员待校订"],
    ["liujia", "六甲", "", "紫微垣", "6",
     "《仪象考成》卷一恒星总纪「六甲六星」；《步天歌》「六甲六星勾陈前」；成员待校订"],
    ["wudineizuo2", "五帝内座", "五帝座", "紫微垣", "5",
     "《仪象考成》卷一恒星总纪「五帝内座五星」；《步天歌》「五帝内座后门是」；成员待校订"],
    ["gang", "杠", "", "紫微垣", "9",
     "《仪象考成》卷一恒星总纪「杠九星，附华盖为一座」；《步天歌》华盖并杠；成员待校订"],
    ["neichu", "内厨", "", "紫微垣", "2",
     "《仪象考成》卷一恒星总纪「内厨二星」；《步天歌》「内厨两星右枢对」；成员待校订"],
    ["beidou", "北斗", "北斗七星", "紫微垣", "7",
     "《仪象考成》卷一恒星总纪「北斗七星」；《步天歌》北斗；成员待校订"],
    ["fu2", "辅", "", "紫微垣", "1",
     "《仪象考成》卷一恒星总纪「辅一星，附北斗为一座」；成员待校订"],
    ["taiyangshou", "太阳守", "", "紫微垣", "1",
     "《仪象考成》卷一恒星总纪「太阳守一星」；《步天歌》「太阳之守四势前」；成员待校订"],
    ["taizun", "太尊", "天尊", "紫微垣", "1",
     "《仪象考成》卷一恒星总纪「太尊一星」；《步天歌》「太尊只向三公明」；成员待校订"],
    ["shi2", "势", "", "紫微垣", "4",
     "《仪象考成》卷一恒星总纪「势四星」；《步天歌》太阳守旁势四星；成员待校订"],
    ["sanshi", "三师", "", "紫微垣", "3",
     "《仪象考成》卷一恒星总纪「三师三星」；《步天歌》文昌之下曰三师；成员待校订"],
    # 太微垣（《仪象考成》卷一恒星总纪；太微垣右共二十座）
    ["wudizuo", "五帝座", "五帝内座", "太微垣", "5",
     "《仪象考成》卷一恒星总纪「五帝座五星」；《晋书·天文志》「黄帝坐在太微中…四帝星夹黄帝坐」；成员待校订"],
    ["wuzhuhou2", "五诸侯", "内五诸侯", "太微垣", "5",
     "《仪象考成》卷一恒星总纪「五诸侯五星」；《晋书·天文志》「九卿西五星曰内五诸侯」；与井宿五诸侯（wuzhuhou）别；成员待校订"],
    ["neiping3", "内屏", "屏", "太微垣", "4",
     "《仪象考成》卷一恒星总纪「内屏四星」；《晋书·天文志》「屏四星在端门之内」；成员待校订"],
    ["changchen2", "常陈", "", "太微垣", "7",
     "《仪象考成》卷一恒星总纪「常陈七星」；《晋书·天文志》「常陈七星，如毕状」；成员待校订"],
    # 天市垣（《仪象考成》卷一恒星总纪；天市垣右共十九座）
    ["dizuo", "帝座", "", "天市垣", "1",
     "《仪象考成》卷一恒星总纪「帝座一星」；《步天歌》天市垣「帝座一星常光明」；成员待校订"],
    ["hou2", "候", "", "天市垣", "1",
     "《仪象考成》卷一恒星总纪「候一星」；《步天歌》「侯星还在帝座边」；成员待校订"],
    # 东方苍龙七宿（《步天歌》歌诀；厦门大学学报《〈丹元子步天歌〉中的天文学思想评析》辑录星数）
    ["jinxian", "进贤", "", "角宿", "1",
     "《步天歌》角宿「别有一乌名进贤」；论文辑录进贤一星；成员待校订"],
    ["zhouding", "周鼎", "", "角宿", "3",
     "《步天歌》角宿「最上三星周鼎形」；论文辑录周鼎三星；成员待校订"],
    ["tianmen2", "天门", "", "角宿", "2",
     "《步天歌》角宿「角下天门左平星」；论文辑录天门二星；成员待校订"],
    ["ping3", "平", "平星", "角宿", "2",
     "《步天歌》角宿；论文辑录平二星；成员待校订"],
    ["zhewei", "折威", "七折威", "亢宿", "7",
     "《步天歌》亢宿；论文辑录折威七星；成员待校订"],
    ["dunwan", "顿顽", "", "亢宿", "2",
     "《步天歌》亢宿；论文辑录顿顽二星；成员待校订"],
    ["yangmen", "阳门", "", "亢宿", "2",
     "《步天歌》亢宿；论文辑录阳门二星；成员待校订"],
    ["tianru", "天乳", "", "氐宿", "1",
     "《步天歌》氐宿；论文辑录天乳一星；成员待校订"],
    ["genghe", "梗河", "", "氐宿", "3",
     "《步天歌》氐宿；论文辑录梗河三星；成员待校订"],
    ["dixi", "帝席", "", "氐宿", "3",
     "《步天歌》氐宿；论文辑录帝席三星；成员待校订"],
    ["kangchi", "亢池", "", "氐宿", "4",
     "《步天歌》氐宿；论文辑录亢池四星；成员待校订"],
    ["cheqi", "车骑", "", "氐宿", "3",
     "《步天歌》氐宿；论文辑录车骑三星；成员待校订"],
    ["qizhenjiangjun", "骑阵将军", "", "氐宿", "1",
     "《步天歌》氐宿；论文辑录骑阵将军一星；成员待校订"],
    ["shengong", "神宫", "", "尾宿", "1",
     "《步天歌》尾宿；论文辑录神宫一星（附尾宿）；成员待校订"],
    ["gui2", "龟", "", "尾宿", "5",
     "《步天歌》尾宿；论文辑录龟五星；成员待校订"],
]


def _read_csv(path: Path) -> list[dict]:
    if not path.exists():
        return []
    with path.open(encoding="utf-8") as f:
        return list(csv.DictReader(f))


def _read_tsv(path: Path) -> list[list[str]]:
    if not path.exists():
        return []
    out: list[list[str]] = []
    with path.open(encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\r\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            cols = line.split("\t")
            if cols[0] in ("asterismId", "id"):
                continue
            out.append(cols)
    return out


def build() -> tuple[list[dict], dict]:
    asterisms = _read_csv(ASTERISMS_CSV)
    members = _read_csv(MEMBERS_CSV)
    unresolved = _read_tsv(UNRESOLVED_TSV)

    member_keys: dict[str, list[str]] = {}
    for m in members:
        member_keys.setdefault(m["asterismId"], []).append(m["starId"])
    unresolved_names: dict[str, list[str]] = {}
    for cols in unresolved:
        if len(cols) >= 2:
            unresolved_names.setdefault(cols[0], []).append(cols[1])

    rows: list[dict] = []
    seen_names: set[str] = set()
    for a in asterisms:
        code = a["code"]
        name = a["name"]
        seen_names.add(name)
        keys = "|".join(member_keys.get(code, []))
        un = "|".join(unresolved_names.get(code, []))
        rows.append({
            "code": code, "name": name, "alias": "",
            "parentGroup": a["parentGroup"], "traditionalStars": "",
            "memberKeys": keys, "unresolvedMembers": un,
            "sourceNote": a["source"],
        })

    # 补充官：按官名去重，仓内已收的不重复入目。
    added = 0
    for code, name, alias, group, stars, note in SUPPLEMENT:
        if name in seen_names:
            continue
        rows.append({
            "code": code, "name": name, "alias": alias,
            "parentGroup": group, "traditionalStars": stars,
            "memberKeys": "", "unresolvedMembers": "", "sourceNote": note,
        })
        seen_names.add(name)
        added += 1

    stats = {
        "asterism_rows": len(rows),
        "supplement_added": added,
        "with_member_key": sum(1 for r in rows if r["memberKeys"]),
        "member_star_rows": len(members),
        "unresolved_members": len(unresolved),
    }

    # 官号唯一性：总目内 code 不得重号。
    seen_codes: set[str] = set()
    for r in rows:
        if r["code"] in seen_codes:
            stats.setdefault("duplicate_codes", []).append(r["code"])
        seen_codes.add(r["code"])
    return rows, stats


def write_index(rows: list[dict]) -> None:
    tmp = INDEX_TSV.with_suffix(".tsv.tmp")
    with tmp.open("w", encoding="utf-8", newline="") as f:
        f.write("# asterisms_index.tsv — 星官总目（astro_build_index.py 生成；"
                "列：code 官号 / name 官方名 / alias 别名 / parentGroup 三垣二十八宿归属 / "
                "traditionalStars 传统星数 / memberKeys 成员星号 starId 序列 / "
                "unresolvedMembers 未解位次名 / sourceNote 源注）\n")
        f.write("\t".join(COLUMNS) + "\n")
        for r in rows:
            f.write("\t".join(r[c] for c in COLUMNS) + "\n")
    tmp.replace(INDEX_TSV)


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="星官总目生成器")
    ap.add_argument("--check", action="store_true", help="只比对不写盘")
    args = ap.parse_args(argv)

    rows, stats = build()

    # 孤儿键自检：成员键必须全部落在成员表 starId 集合内。
    members = _read_csv(MEMBERS_CSV)
    star_ids = {m["starId"] for m in members}
    orphan: list[str] = []
    for r in rows:
        for k in r["memberKeys"].split("|"):
            if k and k not in star_ids:
                orphan.append(f"{r['code']}:{k}")
    dup = stats.get("duplicate_codes", [])
    if orphan or dup:
        if orphan:
            print("FAIL: 总目成员键悬空：" + ", ".join(orphan))
        if dup:
            print("FAIL: 总目官号重号：" + ", ".join(dup))
        return 1
    print(f"[自检] 官号重号 0；孤儿成员键 {len(orphan)}；"
          f"成员键回链成员表 starId 集合 {len(star_ids)} 颗")

    existing = ""
    if INDEX_TSV.exists():
        existing = INDEX_TSV.read_text(encoding="utf-8")
    new_lines = ["\t".join(COLUMNS)]
    for r in rows:
        new_lines.append("\t".join(r[c] for c in COLUMNS))
    current = [ln for ln in existing.splitlines() if ln.strip()
               and not ln.startswith("#") and ln != "\t".join(COLUMNS)]
    if args.check:
        if current != new_lines[1:]:
            print("FAIL: 总目与脚本产物不一致（需重跑 astro_build_index.py）")
            return 1
        print("PASS: 总目与脚本产物一致")
    else:
        write_index(rows)
        print(f"ASTRO-INDEX: 写入 {stats['asterism_rows']} 官"
              f"（补充 {stats['supplement_added']}；"
              f"有成员键 {stats['with_member_key']}；"
              f"成员星 {stats['member_star_rows']}；"
              f"未解位次 {stats['unresolved_members']}）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
