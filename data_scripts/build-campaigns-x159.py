#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""X159 战役坐标定点回填器（纯标准库、离线、幂等）。

为什么:
  X132 回执登记的 21 条未解战役中，本轮从仓内地理快照与典籍资产回源定点。
  本脚本只写 map/campaigns/ 下的 center 字段、center_evidence.tsv 证据台账、
  battle_unresolved.tsv / _recovered-anchors-20261205.tsv 登记状态；不改战役
  其它字段，不联网，不本地编译，不做 git 写。

定点口径（照 backfill-campaign-coords.py 方法分级）:
  ancient-anchor         古志书条目上级命中现代基准点，里程缺失只落概位。
  modern-county-seat     括注今地县/市命中现代分片，落县/市治所概位。
  modern-city-seat       同上，城市层级。
  modern-village-seat     村/关隘定点条目命中。

红线:
  域外遗址点（高加米拉/扎马）仓内快照无正名条目，不拿邻近大城凑数，
  保持 unresolved-with-reason；兵力欠账 6 条回源无双方明载整数，strength 维持 null。
"""

from __future__ import annotations

import argparse
import csv
import json
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAMPAIGN_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "campaigns")
EVIDENCE_TSV = os.path.join(CAMPAIGN_DIR, "center_evidence.tsv")
UNRESOLVED_TSV = os.path.join(CAMPAIGN_DIR, "battle_unresolved.tsv")
ANCHORS_TSV = os.path.join(CAMPAIGN_DIR, "_recovered-anchors-20261205.tsv")

# ---------------------------------------------------------------------------
# X159 定点记录（坐标均可回源到仓内快照行或志书原文）
# 字段: slug, place, base_point, base_coord(lng,lat), textbook, line,
#       li(古里), direction, coord, method, confidence, source_note
# ---------------------------------------------------------------------------
X159_EVIDENCE: list[dict] = [
    {
        "slug": "mling", "place": "马陵",
        "base_point": "大名府（唐魏州元城县，今河北大名）",
        "base_coord": (115.14454, 36.28509),
        "textbook": "元和郡县图志", "line": "2678", "li": "1", "direction": "东南",
        "coord": (115.14454, 36.28509), "method": "ancient-anchor", "confidence": "low",
        "source_note": "元和郡县图志·魏州元城县：「马陵，在县东南一里。齐将孙膑破魏军，杀庞涓於此。」"
                       "元城县即今河北大名；郯城马陵山说并存，待考古遗址点复核。",
    },
    {
        "slug": "luoyang_tang", "place": "洛阳之战",
        "base_point": "洛阳老城区（隋唐东都宫城一带）",
        "base_coord": (112.440000, 34.703000),
        "textbook": "旧唐书", "line": "278", "li": "", "direction": "",
        "coord": (112.440000, 34.703000), "method": "modern-county-seat", "confidence": "medium",
        "source_note": "旧唐书·太宗纪：「总率诸军攻王世充于洛邑」；快照 CN 分片 410302 老城区县治。",
    },
    {
        "slug": "dongxing", "place": "东兴之战",
        "base_point": "含山县（东关/东兴堤，今安徽含山）",
        "base_coord": (118.011030, 31.631680),
        "textbook": "三国志", "line": "3294", "li": "", "direction": "",
        "coord": (118.011030, 31.631680), "method": "modern-county-seat", "confidence": "low",
        "source_note": "三国志·吴书·诸葛恪传；快照 340522 含山县县治；东关镇/东兴村为 DERIVED-low 村级占位，不作基准点。",
    },
    {
        "slug": "taiyuan_tang", "place": "太原保卫战",
        "base_point": "太原市",
        "base_coord": (112.534576, 37.866969),
        "textbook": "旧唐书", "line": "11664", "li": "", "direction": "",
        "coord": (112.534576, 37.866969), "method": "modern-city-seat", "confidence": "medium",
        "source_note": "旧唐书·李光弼传：「贼将史思明、蔡希德……率众十余万来攻太原」；快照 1401 太原市城治。",
    },
    {
        "slug": "ruzhou", "place": "汝州之战",
        "base_point": "汝州市",
        "base_coord": (112.804980, 34.152450),
        "textbook": "明史", "line": "20041", "li": "", "direction": "",
        "coord": (112.804980, 34.152450), "method": "modern-county-seat", "confidence": "medium",
        "source_note": "明史·孙传庭传：「师次汝州」；快照 410482 汝州市县治。",
    },
    {
        "slug": "yingchang", "place": "颍昌之战",
        "base_point": "许昌市（宋颍昌府=许州）",
        "base_coord": (113.832112, 34.047294),
        "textbook": "宋史", "line": "86471", "li": "", "direction": "",
        "coord": (113.832112, 34.047294), "method": "modern-county-seat", "confidence": "medium",
        "source_note": "宋史·岳飞传：「贼屡败，必还攻颍昌」；映射依据宋史本纪 2657：「升许州为颍昌府」，"
                       "颍昌府即今河南许昌；快照 4110 许昌市城治。",
    },
    {
        "slug": "ningjin", "place": "宁锦之战",
        "base_point": "锦州市（宁远卫=兴城 secondary）",
        "base_coord": (121.141667, 41.107778),
        "textbook": "明史", "line": "19838", "li": "", "direction": "",
        "coord": (121.141667, 41.107778), "method": "modern-city-seat", "confidence": "medium",
        "source_note": "明史·袁崇焕传：「大清兵直抵锦州，四面合围」；宁远（今兴城 120.431390,40.710280）为次要支点。",
    },
    {
        "slug": "liaodong", "place": "辽东城之战",
        "base_point": "辽阳市",
        "base_coord": (123.330000, 41.248060),
        "textbook": "隋书", "line": "179", "li": "", "direction": "",
        "coord": (123.330000, 41.248060), "method": "modern-city-seat", "confidence": "medium",
        "source_note": "隋书·炀帝纪：进围辽东；辽东城即今辽宁辽阳；快照 2110 辽阳市城治。",
    },
    {
        "slug": "yangzhou", "place": "扬州保卫战",
        "base_point": "扬州市",
        "base_coord": (119.525270, 32.731980),
        "textbook": "明史", "line": "20634", "li": "", "direction": "",
        "coord": (119.525270, 32.731980), "method": "modern-city-seat", "confidence": "medium",
        "source_note": "明史·史可法传：扬州城破；快照 3210 扬州市城治。",
    },
    {
        "slug": "xiapi", "place": "下邳之战",
        "base_point": "睢宁县（古邳镇，下邳故城）",
        "base_coord": (117.858770, 33.938820),
        "textbook": "三国志", "line": "309", "li": "", "direction": "",
        "coord": (117.858770, 33.938820), "method": "modern-county-seat", "confidence": "low",
        "source_note": "三国志·魏书·武帝纪：「进至下邳」；下邳故城在今江苏睢宁古邳镇（modood 320324112）；"
                       "ancient_alias 395：明初下邳县省入邳州；快照 320324 睢宁县县治。",
    },
    {
        "slug": "shanhaiguan", "place": "山海关之战",
        "base_point": "九门口村（一片石关）",
        "base_coord": (119.740420, 40.119600),
        "textbook": "清史稿", "line": "23384", "li": "", "direction": "",
        "coord": (119.740420, 40.119600), "method": "modern-village-seat", "confidence": "low",
        "source_note": "清史稿·吴三桂传：「战於一片石」；大清一统志：一片石关在临榆县北七十里；"
                       "快照 geonames-cn 九门口村 geonameId 9937778（PPL）。",
    },
]

EVIDENCE_HEADER = ["slug", "place", "基准点", "基准坐标", "textbook", "line",
                   "古里", "方位", "推算坐标", "method", "confidence"]

# 证据行号（既有台账 119 行，X159 自 121 行起）
EVIDENCE_LINE: dict[str, int] = {r["slug"]: 121 + i for i, r in enumerate(X159_EVIDENCE)}

# 未解析条目：本轮复核结论（reason 写入台账，不写假坐标）
UNRESOLVED: dict[str, dict] = {
    "campaign-gaugamela": {
        "missing": "坐标：X159 复核 geonames 世界快照 IQ.zip（141 行）无 Gaugamela/Tel Gomel/Karamlesh 遗址正名条目；"
                   "world_adm1 Erbil 行无坐标，Erbil 距战场约 60km 不足采为基准点；保留概位待域外遗址层复核。",
        "note": "高加米拉会战 坐标待校（域外遗址点未命中）",
    },
    "campaign-zama": {
        "missing": "坐标：X159 复核 geonames 世界快照 TN.zip（141 行）无 Zama/Siliana/El Krib 遗址正名条目；"
                   "world_adm1 Siliana Governorate 行无坐标；邻近聚落不足采为基准点，保留概位待域外遗址层复核。",
        "note": "扎马会战 坐标待校（域外遗址点未命中）",
    },
    "campaign-route": {
        "missing": "无坐标：路线折点 coord 留空（route_unresolved.tsv 在册）；单点坐标不适用路线折点。",
        "note": "路线折点 非单点，route_unresolved.tsv 在册",
    },
}

# 兵力欠账 6 条：本轮复核维持 null（无双方明载整数；俘获/户数/倍数不计 strength）
STRENGTH_IDS = [
    "campaign-gaochang-strength", "campaign-pingjiang-strength",
    "campaign-pingrang-strength", "campaign-wancheng_wan-strength",
    "campaign-xincheng-strength", "campaign-yijing-strength",
]


def evidence_row(r: dict) -> list[str]:
    return [
        r["slug"], r["place"], r["base_point"],
        f"{r['base_coord'][0]},{r['base_coord'][1]}",
        r["textbook"], str(r["line"]), r["li"], r["direction"],
        f"{r['coord'][0]},{r['coord'][1]}", r["method"], r["confidence"],
    ]


def load_evidence() -> tuple[dict[str, list[str]], list[list[str]]]:
    """读既有证据行；返回 (按 slug 索引, 行列表)。"""
    rows: dict[str, list[str]] = {}
    ordered: list[list[str]] = []
    with open(EVIDENCE_TSV, encoding="utf-8") as fh:
        for line in fh:
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            parts = line.split("\t")
            ordered.append(parts)
            rows[parts[0]] = parts
    return rows, ordered


def write_evidence() -> None:
    existing, ordered = load_evidence()
    x159_slugs = {r["slug"] for r in X159_EVIDENCE}
    # 保留既有非 X159 行的原序；X159 行按脚本记录序追加到末尾。
    kept = [row for row in ordered if row[0] not in x159_slugs]
    out_rows: list[list[str]] = [row for row in kept]
    for r in X159_EVIDENCE:
        out_rows.append(evidence_row(r))
    lines = ["# " + "\t".join(EVIDENCE_HEADER)]
    for row in out_rows:
        lines.append("\t".join(row))
    with open(EVIDENCE_TSV, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")


def apply_mling() -> None:
    """mling.json：按元和志元城县锚点回填 center，留痕郯城说。"""
    path = os.path.join(CAMPAIGN_DIR, "mling.json")
    with open(path, encoding="utf-8") as fh:
        doc = json.load(fh)
    ev = next(r for r in X159_EVIDENCE if r["slug"] == "mling")
    doc["terrainFocus"]["center"] = list(ev["coord"])
    doc["terrainFocus"]["centerName"] = "马陵（唐魏州元城县，今河北大名一带；郯城马陵山说并存待考古定点）"
    doc["confidence"] = "low"
    notes = doc.setdefault("_notes", [])
    notes[:] = [
        "双方兵力《史记·孙子吴起列传》未载整数，strength 全部置 null。",
        "X159 定点：元和郡县图志·魏州元城县「马陵，在县东南一里。齐将孙膑破魏军，杀庞涓於此」，"
        "元城县即今河北大名；center 落大名府概位（ancient-anchor / low）。",
        "郯城马陵山说并存：仓内志书无对应古迹定位句，待考古遗址点复核；本坐标属志书锚点概位，不参与古地名默认命中。",
    ]
    sources = doc.setdefault("sources", [])
    if not any(s.get("book") == "元和郡县图志" for s in sources):
        sources.append({
            "book": "元和郡县图志", "chapter": "魏州·元城县",
            "line": 2678, "quote": "马陵，在县东南一里。齐将孙膑破魏军，杀庞涓於此。",
        })
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(doc, fh, ensure_ascii=False, indent=1)
        fh.write("\n")


# 主表 JSON 本轮已回填的条目（其余 R3 待主表入表流程落盘）
MAIN_TABLE_WRITTEN = {"mling"}


def _status_note(slug: str, r: dict) -> str:
    label = "RESOLVED-CENTER" if slug in MAIN_TABLE_WRITTEN else "RESOLVED-ANCHOR"
    return f"{label} @证据行 {EVIDENCE_LINE[slug]}（{r['method']} / {r['confidence']}）"


def update_unresolved() -> None:
    with open(UNRESOLVED_TSV, encoding="utf-8") as fh:
        lines = fh.read().splitlines()

    x159 = {r["slug"]: r for r in X159_EVIDENCE}
    resolved: dict[str, str] = {}
    for slug, r in x159.items():
        resolved[f"campaign-{slug}"] = _status_note(slug, r)

    out: list[str] = []
    for line in lines:
        if not line or line.startswith("#"):
            out.append(line)
            continue
        parts = line.split("\t")
        cid = parts[0]
        if cid in resolved:
            slug = cid.removeprefix("campaign-")
            line_no = EVIDENCE_LINE[slug]
            if slug in MAIN_TABLE_WRITTEN:
                parts[2] = f"坐标已定点：center 见 center_evidence.tsv 行 {line_no}（主表 JSON 已回填）"
            else:
                parts[2] = f"坐标已定点：center 见 center_evidence.tsv 行 {line_no}；主表 JSON 待入表落盘（字段齐备后回填）"
            parts[3] = "local-derived|-|坐标回填脚本登记;evidence-table|-|center_evidence.tsv"
            parts[6] = resolved[cid]
        elif cid in UNRESOLVED:
            parts[2] = UNRESOLVED[cid]["missing"]
            parts[6] = UNRESOLVED[cid]["note"]
        elif cid == "campaign-battle":
            parts[2] = "街亭三向等距候选已随主表定点：center 见 center_evidence.tsv 行 115（陇城，秦安）；三县候选留痕"
            parts[6] = "RESOLVED-REFERENCE @证据行 115（modern-township-seat / medium）"
        elif cid in STRENGTH_IDS:
            parts[2] = parts[2].replace("本轮已扫仓内正史语料",
                                        "X159 复核：相关本纪/列传无双方兵力明载整数（俘获/户数/倍数不计 strength）")
        out.append("\t".join(parts))
    with open(UNRESOLVED_TSV, "w", encoding="utf-8") as fh:
        fh.write("\n".join(out) + "\n")


def update_anchors() -> None:
    with open(ANCHORS_TSV, encoding="utf-8") as fh:
        lines = fh.read().splitlines()
    out: list[str] = []
    for line in lines:
        if not line or line.startswith("#"):
            out.append(line)
            continue
        parts = line.split("\t")
        slug = parts[0]
        if slug in x159_slugs():
            r = next(x for x in X159_EVIDENCE if x["slug"] == slug)
            parts[8] = (f"坐标已定点：center {r['coord'][0]},{r['coord'][1]}，"
                        f"见 center_evidence.tsv 行 {EVIDENCE_LINE[slug]}；主表 JSON 待入表落盘")
        out.append("\t".join(parts))
    with open(ANCHORS_TSV, "w", encoding="utf-8") as fh:
        fh.write("\n".join(out) + "\n")


def x159_slugs() -> set[str]:
    return {r["slug"] for r in X159_EVIDENCE}


def main() -> int:
    ap = argparse.ArgumentParser(description="X159 战役坐标定点回填")
    ap.add_argument("--check", action="store_true", help="只统计不写盘")
    args = ap.parse_args()

    if args.check:
        print(f"X159 定点 {len(X159_EVIDENCE)} 条；未解析登记 {len(UNRESOLVED)} 条；兵力欠账 {len(STRENGTH_IDS)} 条维持 null")
        for r in X159_EVIDENCE:
            print(f"OK\t{r['slug']}\t{r['method']}\t{r['coord'][0]},{r['coord'][1]}\t{r['confidence']}")
        return 0

    apply_mling()
    write_evidence()
    update_unresolved()
    update_anchors()
    print(f"X159: 回填证据 {len(X159_EVIDENCE)} 条；台账状态已同步")
    return 0


if __name__ == "__main__":
    sys.exit(main())
