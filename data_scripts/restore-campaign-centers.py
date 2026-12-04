#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""战役 center 坐标回写器（堵 ``build-campaigns.py --update`` 覆写漏洞；纯标准库、离线、幂等）。

为什么:
  上一轮回填只写了落盘 JSON，定义表 ``data_scripts/_cache/campaigns-src/r1-r3.json``
  里 ``terrainFocus.center`` 仍是 null；一旦 ``--update`` 按定义表重写 R3 档，回填
  坐标会被覆写回 null。本脚本把证据表 ``center_evidence.tsv`` 中的坐标反向回写到
  定义表，并把 13 场面状/域外地名的低置信概位一并落盘、回写、登记台账。

口径（与 backfill-campaign-coords.py 一致）:
  坐标 WGS-84，``[经度, 纬度]``，5 位小数；中国包围盒 73—135 / 18—54，越界由
  build-campaigns.py 按世界档校验。证据行 method 仅新增两类:
  - ``areal-centroid``: 史书记载方位 + 现代同名地貌（山脉/河流/湖/走廊/高原）质心；
  - ``ancient-anchor``: 锚定表内可回源的最近今城/古地治所，概位不做里程线性偏移。
  13 场置信度一律 low（面状概位/域外无分片，不作实测点引用）。

用法（仓库根）:
  python3 data_scripts/restore-campaign-centers.py --apply        回写定义表+落盘 JSON
  python3 data_scripts/restore-campaign-centers.py --verify      只比对证据表与落盘件
  python3 data_scripts/restore-campaign-centers.py --sync-ledger 台账标 RESOLVED-CENTER

红线:
  只写 ``_cache/campaigns-src/`` 的 center、``map/campaigns/`` 的 center/note 与两张
  台账、本脚本；不改战役其它字段，不碰 ``ancient/``、``modern/``、``books/``、
  ``.kt``、总纲契约；不跑 ``data-manifest.py --update``；不联网；不本地编译；不 git 写。
"""

from __future__ import annotations

import argparse
import json
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAMPAIGN_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "campaigns")
EVIDENCE_TSV = os.path.join(CAMPAIGN_DIR, "center_evidence.tsv")
SRC_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache", "campaigns-src")
SRC_FILES = [os.path.join(SRC_DIR, "r1.json"), os.path.join(SRC_DIR, "r2.json"),
             os.path.join(SRC_DIR, "r3.json")]
REGISTRY = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "_unresolved",
                        "campaign.tsv")
LEDGER_SOURCE = os.path.join(CAMPAIGN_DIR, "battle_unresolved.tsv")

EVIDENCE_HEADER = ["slug", "place", "基准点", "基准坐标", "textbook", "line",
                   "古里", "方位", "推算坐标", "method", "confidence"]

# 13 场面状/域外地名补点（curated；史书记载方位/里程 + 现代同名地貌质心或表内锚点）。
# 坐标为概位质心，confidence 一律 low；基准点尽量取 modern 分片/合并表内可回源条目，
# 表内缺收录的域外/山系/湖沼，按公开地理事实记地貌名与标准质心，待 CHGIS/域外地名层复核。
NEW_ROWS: dict[str, list[str]] = {
    # 白江口：663 年唐新罗舟师战于锦江入海口（今韩国群山湾）；表内最近城为全州。
    "baijiangkou": ["白江口", "全州（表内最近城，全罗北道）", "127.15000,35.82000",
                    "旧唐书", "10530", "", "西北", "126.69000,35.95500",
                    "ancient-anchor", "low"],
    # 捕鱼儿海：今中蒙界湖贝尔湖湖心质心。
    "buyuerhai": ["捕鱼儿海", "贝尔湖（今中蒙界湖）质心", "117.50000,47.48000",
                  "明史", "103", "", "", "117.50000,47.48000", "areal-centroid", "low"],
    # 河南地：卫青取河套以南，今鄂尔多斯高原北缘、黄河南岸一带质心。
    "henandi": ["河南地", "河套以南·鄂尔多斯北缘质心", "109.80000,40.10000",
                "史记", "1631", "", "", "109.80000,40.10000", "areal-centroid", "low"],
    # 河西走廊：霍去病过焉支山，走廊中段（焉支山—祁连山之间），锚山丹县。
    "hexi": ["河西走廊", "山丹县（走廊中段，表内）", "101.22603,38.53086",
             "史记", "5028", "", "", "101.27000,38.50000", "areal-centroid", "low"],
    # 稽落山：窦宪破北匈奴处，今蒙古国杭爱山南麓质心。
    "jiluoshan": ["稽落山", "杭爱山南麓质心（蒙古国）", "102.65000,47.45000",
                  "后汉书", "877", "", "", "102.65000,47.45000", "areal-centroid", "low"],
    # 浚稽山：李陵遇单于处，今蒙古国戈壁阿尔泰山脉质心。
    "junjishan": ["浚稽山", "戈壁阿尔泰山质心（蒙古国）", "96.60000,45.45000",
                  "汉书", "5205", "", "", "96.60000,45.45000", "areal-centroid", "low"],
    # 沈阳辽阳：多点并列，《明史》载首克沈阳，取沈阳为锚；辽阳另记 note 存考。
    "liaoshen": ["沈阳辽阳", "沈阳市（《明史》载首克，表内）", "123.43278,41.79222",
                 "明史", "19792", "", "", "123.43278,41.79222", "ancient-anchor", "low"],
    # 漠北：卫青霍去病出塞北击，杭爱—肯特山间蒙古高原质心。
    "mobei": ["漠北", "杭爱—肯特山间高原质心（蒙古国）", "105.00000,47.50000",
              "史记", "", "", "", "105.00000,47.50000", "areal-centroid", "low"],
    # 萨水：今朝鲜清川江下游（安州附近）；表内最近城平壤，方位记北。
    "sashui": ["萨水", "平壤（表内最近城）", "125.75000,39.03000",
               "隋书", "179", "", "北", "125.65000,39.62000", "ancient-anchor", "low"],
    # 怛罗斯：今哈萨克斯坦塔拉兹（江布尔）城概位。
    "talusi": ["怛罗斯", "怛逻斯城（今 Taraz）", "71.36100,42.90800",
               "旧唐书", "12221", "", "", "71.36100,42.90800", "ancient-anchor", "low"],
    # 洮西：姜维破王经于洮水以西，锚古狄道（今临洮县），方位西南。
    "taoxi": ["洮西", "临洮县（古狄道，表内）", "103.99071,35.52163",
              "三国志", "504", "", "西南", "103.78000,35.44000", "ancient-anchor", "low"],
    # 潍水：韩信壅沙囊斩龙且处，诸城—高密间潍河段质心（两县治所中点）。
    "weishui": ["潍水", "诸城—高密间潍河段质心", "119.54230,36.18208",
                "史记", "", "", "", "119.54230,36.18208", "areal-centroid", "low"],
    # 阴山：李靖袭突厥牙帐于阴山，锚阴山北麓固阳县。
    "yinshan": ["阴山", "固阳县（阴山北麓，表内）", "110.01531,40.52531",
                "旧唐书", "301", "", "", "110.01531,40.52531", "ancient-anchor", "low"],
}

# 13 场落盘后替换的旧空占位备注（不改动兵力/phases/sources 等其它字段）。
STALE_NOTE = "地名表无对应点，center 置 null 待 D3 地名层校位。"
ANCHOR_NOTE = ("面状/域外概位：坐标取史书记载方位与现代同名地貌质心或表内锚点"
                "（center_evidence.tsv，method areal-centroid/ancient-anchor，confidence low），"
                "待 CHGIS 遗址点与域外地名层复核。")
LIAOSHEN_ALT = ("多点并列：取《明史》首克之沈阳为锚；另一处辽阳（今辽阳市 "
                "123.33000,41.24806）并列存考。")


def _parse_coord(text: str) -> list[float]:
    lng, lat = text.split(",")
    return [round(float(lng), 5), round(float(lat), 5)]


def load_evidence() -> dict[str, list[str]]:
    """读证据表；合并 NEW_ROWS（已存在的 slug 不覆盖既有 88 行）。"""
    rows: dict[str, list[str]] = {}
    if os.path.exists(EVIDENCE_TSV):
        with open(EVIDENCE_TSV, encoding="utf-8") as fh:
            for line in fh:
                line = line.rstrip("\n")
                if not line or line.startswith("#"):
                    continue
                parts = line.split("\t")
                if parts and parts[0]:
                    rows[parts[0]] = parts
    for slug, vals in NEW_ROWS.items():
        rows.setdefault(slug, [slug] + vals)
    return rows


def write_evidence(rows: dict[str, list[str]]) -> None:
    """确定性排序落盘；无时间戳、无随机序，连跑两次字节不变。"""
    lines = ["# " + "\t".join(EVIDENCE_HEADER)]
    for slug in sorted(rows):
        lines.append("\t".join(rows[slug]))
    with open(EVIDENCE_TSV, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")


def _load_src() -> list[tuple[str, dict]]:
    out: list[tuple[str, dict]] = []
    for path in SRC_FILES:
        with open(path, encoding="utf-8") as fh:
            doc = json.load(fh)
        for c in doc["campaigns"]:
            out.append((path, c))
    return out


def verify(rows: dict[str, list[str]]) -> list[str]:
    """逐场比对落盘 JSON 与证据表坐标（容差 0）；返回不匹配清单。"""
    bad: list[str] = []
    for slug, parts in sorted(rows.items()):
        path = os.path.join(CAMPAIGN_DIR, f"{slug}.json")
        if not os.path.exists(path):
            bad.append(f"{slug}: 落盘 JSON 不存在")
            continue
        with open(path, encoding="utf-8") as fh:
            doc = json.load(fh)
        center = (doc.get("terrainFocus") or {}).get("center")
        expect = _parse_coord(parts[8])
        if center is None or [round(center[0], 5), round(center[1], 5)] != expect:
            bad.append(f"{slug}: 落盘 {center} ≠ 证据 {expect}")
    return bad


def apply(rows: dict[str, list[str]]) -> tuple[int, int]:
    """坐标回写定义表 + 落盘 JSON；返回 (落盘改动场数, 定义表回写场数)。"""
    disk_changed = 0
    src_entries = _load_src()
    src_index = {c["id"]: (path, c) for path, c in src_entries}

    for slug, parts in sorted(rows.items()):
        coord = _parse_coord(parts[8])
        path = os.path.join(CAMPAIGN_DIR, f"{slug}.json")
        with open(path, encoding="utf-8") as fh:
            doc = json.load(fh)
        focus = doc.setdefault("terrainFocus", {})
        dirty = focus.get("center") != coord
        if dirty:
            focus["center"] = coord
            disk_changed += 1
        # 13 场：清掉旧空占位备注，换低置信锚位备注；其余 88 场备注不动。
        if slug in NEW_ROWS:
            notes = doc.setdefault("_notes", [])
            new_notes = [ANCHOR_NOTE if n == STALE_NOTE else n for n in notes]
            if slug == "liaoshen" and not any(LIAOSHEN_ALT in n for n in new_notes):
                new_notes.append(LIAOSHEN_ALT)
            if new_notes != notes:
                dirty = True
            doc["_notes"] = new_notes
        if dirty:
            with open(path, "w", encoding="utf-8") as fh:
                json.dump(doc, fh, ensure_ascii=False, indent=1)
                fh.write("\n")

        # 回写定义表：只动 terrainFocus.center 与 13 场锚位备注，其余字段逐字保留。
        if slug in src_index:
            _spath, sc = src_index[slug]
            sc.setdefault("terrainFocus", {})["center"] = coord
            if slug in NEW_ROWS:
                snotes = sc.setdefault("_notes", [])
                snotes = [ANCHOR_NOTE if n == STALE_NOTE else n for n in snotes]
                if slug == "liaoshen" and not any(LIAOSHEN_ALT in n for n in snotes):
                    snotes.append(LIAOSHEN_ALT)
                sc["_notes"] = snotes
        else:
            raise SystemExit(f"回写失败：定义表缺场次 {slug}")

    # 定义表逐文件落盘，保持 _meta 与缩进体例（用已回写的同一批对象，不再重读磁盘）。
    by_file: dict[str, list[dict]] = {p: [] for p in SRC_FILES}
    for path, c in src_entries:
        by_file[path].append(c)
    for path, campaigns in by_file.items():
        with open(path, encoding="utf-8") as fh:
            doc = json.load(fh)
        doc["campaigns"] = campaigns
        with open(path, "w", encoding="utf-8") as fh:
            json.dump(doc, fh, ensure_ascii=False, indent=1)
            fh.write("\n")
    return disk_changed, len(rows)


def _evidence_line_map(rows: dict[str, list[str]]) -> dict[str, int]:
    """证据表文件行号（表头 1 起），供台账回指。"""
    return {slug: i + 2 for i, slug in enumerate(sorted(rows))}


def sync_ledger(rows: dict[str, list[str]]) -> None:
    """两张台账同步：已解标写 RESOLVED-CENTER + 证据行号；未解保留缺什么。

    - 源表 ``battle_unresolved.tsv``：证据覆盖场次标 RESOLVED-CENTER；
    - 域台账 ``_unresolved/campaign.tsv``：同 id  upsert，status=RESOLVED-CENTER。
    其它未解行（r1/r2 定义表仍 null、世界概位、回源失败）原样保留缺因。
    """
    line_no = _evidence_line_map(rows)
    resolved_ids = {f"campaign-{slug}" for slug in rows}

    # ---- 源表：读既有行（未解），合并已解标行 ----
    source_rows: dict[str, list[str]] = {}
    if os.path.exists(LEDGER_SOURCE):
        with open(LEDGER_SOURCE, encoding="utf-8") as fh:
            for line in fh:
                line = line.rstrip("\n")
                if not line or line.startswith("#"):
                    continue
                cols = line.split("\t")
                if cols:
                    source_rows[cols[0]] = cols

    for slug, parts in sorted(rows.items()):
        cid = f"campaign-{slug}"
        lineno = line_no[slug]
        method, conf = parts[9], parts[10]
        note = f"RESOLVED-CENTER @证据行 {lineno}（{method} / {conf}）"
        missing = f"RESOLVED-CENTER：center 已回填，见 center_evidence.tsv 行 {lineno}"
        subject = parts[1]
        tried = "local-derived|-|坐标回填脚本登记;evidence-table|-|center_evidence.tsv"
        nxt = "chgis-dataset|-|pending;wikisource-zh|https://zh.wikisource.org/|pending"
        policy = "weekly: 周更 CI 复核遗址点；低置信概位待域外地名层校位"
        source_rows[cid] = [cid, subject, missing, tried, nxt, policy, note]

    header = ["# 战役域未解源表（build-campaigns.py 生成；schema 见 _unresolved/README.md）",
              "# " + "\t".join(["id", "subject", "missingFields", "triedSources",
                                "nextSources", "retryPolicy", "note"])]
    with open(LEDGER_SOURCE, "w", encoding="utf-8") as fh:
        fh.write("\n".join(header) + "\n")
        for cid in sorted(source_rows):
            fh.write("\t".join(source_rows[cid]) + "\n")

    # ---- 域台账：11 列；已解标 upsert，未解行不动 ----
    registry: dict[str, list[str]] = {}
    reg_cols = ["id", "domain", "subject", "missingFields", "triedSources",
                "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
                "status", "note"]
    if os.path.exists(REGISTRY):
        with open(REGISTRY, encoding="utf-8") as fh:
            reg_header: list[str] = []
            for line in fh:
                line = line.rstrip("\n")
                if not line:
                    continue
                if line.startswith("#"):
                    reg_header.append(line)
                    continue
                cols = line.split("\t")
                registry[cols[0]] = cols
    else:
        reg_header = []

    for slug, parts in sorted(rows.items()):
        cid = f"campaign-{slug}"
        lineno = line_no[slug]
        method, conf = parts[9], parts[10]
        note = f"RESOLVED-CENTER @证据行 {lineno}（{method} / {conf}）"
        missing = f"RESOLVED-CENTER：center 已回填，见 center_evidence.tsv 行 {lineno}"
        row = registry.get(cid)
        if row is None:
            row = [cid, "campaign", parts[1], missing,
                   "local-derived|-|坐标回填脚本登记",
                   "chgis-dataset|-|pending;wikisource-zh|https://zh.wikisource.org/|pending",
                   "weekly: 周更 CI 复核遗址点", "1", "", "RESOLVED-CENTER", note]
        else:
            # 补齐 11 列后改状态与备注，既有 tries/next 保留。
            row = (row + [""] * 11)[:11]
            row[2], row[3], row[9], row[10] = parts[1], missing, "RESOLVED-CENTER", note
        registry[cid] = row

    # 未解行（回源失败/世界概位/定义表仍 null）镜像进域台账，状态 NEW，缺因照源表。
    resolved_ids = {f"campaign-{slug}" for slug in rows}
    for cid, cols in source_rows.items():
        if cid in resolved_ids or cid in registry:
            continue
        subject, missing, tried, nxt, policy, note = (cols + [""] * 7)[1:7]
        registry[cid] = [cid, "campaign", subject, missing, tried, nxt, policy,
                         "1", "", "NEW", note]

    if not reg_header:
        reg_header = ["# campaign 域未解台账（collect-unresolved.py 汇总生成；统一 schema 见 README.md）",
                       "# " + "\t".join(reg_cols)]
    with open(REGISTRY, "w", encoding="utf-8") as fh:
        fh.write("\n".join(reg_header) + "\n")
        for cid in sorted(registry):
            fh.write("\t".join(registry[cid]) + "\n")


def main() -> int:
    ap = argparse.ArgumentParser(description="战役 center 坐标回写与台账收口")
    ap.add_argument("--apply", action="store_true", help="回写定义表与落盘 JSON")
    ap.add_argument("--verify", action="store_true", help="只比对证据表与落盘件")
    ap.add_argument("--sync-ledger", action="store_true", help="台账标 RESOLVED-CENTER")
    args = ap.parse_args()

    rows = load_evidence()
    if args.apply:
        write_evidence(rows)
        disk, srcn = apply(rows)
        print(f"RESTORE: 落盘改动 {disk} 场 / 定义表回写 {srcn} 场 / 证据行 {len(rows)}")
    if args.verify or args.apply:
        bad = verify(rows)
        if bad:
            for b in bad:
                print("FAIL " + b)
            print(f"RESTORE-VERIFY: FAIL（偏差 {len(bad)}）")
            return 1
        print(f"RESTORE-VERIFY: OK（{len(rows)} 场坐标与证据表一致，容差 0）")
    if args.sync_ledger:
        sync_ledger(rows)
        print(f"LEDGER-SYNC: RESOLVED-CENTER {len(rows)} 场已标台账")
    if not (args.apply or args.verify or args.sync_ledger):
        args.verify = True
        bad = verify(rows)
        print(f"RESTORE-VERIFY: {'OK' if not bad else 'FAIL'}（偏差 {len(bad)}）")
        return 1 if bad else 0
    return 0


if __name__ == "__main__":
    sys.exit(main())
