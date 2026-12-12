#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 X149：星官成员未解 / 冲突两张台账按真实星表复核（离线幂等脚本）。

背景（规格切片-26 星空天象层 209-232）：
  - `asterism_members.csv` 为活表，消费侧 `StarStoreProvider.kt` / `AsterismDao.kt` 在读；
  - `asterism_members_unresolved.tsv`（21 条）与 `asterism_members_conflicts.tsv`（原表头仅存）
    是上一轮生成 `build_asterism_members.py` 留下的台账，本轮按真实内置星表逐行复核。

口径（只认内置已有资产，不编造星名 / 归属）：
  - 星表：`stars.csv`（8,920 颗，mag ≤ 6.5 裁剪，BSC5/HYG v44）；
  - 星名互证：`star_names.csv`（zh-modern 位次名）；星官表：`asterisms.csv`（233）；
  - 并入 members 的硬条件：锚点（拜耳+星座 / 佛氏编号 / HIP / HD）在 stars.csv 唯一坐实，
    且星名表或既有成员归属无反向证据；歧义 / 超 6.5 等未收录 / 无锚点 / 同位冲突一律不硬认领。

产物：
  - 回写 `asterism_members_conflicts.tsv`（原四列 schema：starId / asterismIds / memberIndexes / reason），
    reason 内带 `status=` 裁决状态与依据；
  - 台账 `docs/研究/接线/未并入-X149.tsv`（21 条未解 + 裁决留痕，逐条回源原行号 / 原文）。

用法：
  python3 data_scripts/build-asterism-members-x149.py          # 重算并回写 conflicts.tsv 与台账
  python3 data_scripts/build-asterism-members-x149.py --check  # 只复核不写盘，不一致退出码 1
"""

import argparse
import csv
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASTRO = ROOT / "app/src/main/assets/astro"
DOCS = ROOT / "docs/研究/接线"

STARS_CSV = ASTRO / "stars.csv"
ASTERISMS_CSV = ASTRO / "asterisms.csv"
NAMES_CSV = ASTRO / "star_names.csv"
MEMBERS_CSV = ASTRO / "asterism_members.csv"
UNRESOLVED_TSV = ASTRO / "asterism_members_unresolved.tsv"
CONFLICTS_TSV = ASTRO / "asterism_members_conflicts.tsv"
LEDGER_TSV = DOCS / "未并入-X149.tsv"

MEMBER_HEADER = ["asterismId", "memberIndex", "starId", "linkToNext", "source", "confidence"]
CONFLICT_HEADER = ["starId", "asterismIds", "memberIndexes", "reason"]
UNRESOLVED_HEADER = ["asterismId", "memberIndex", "anchor", "reason", "source", "confidence"]
LEDGER_HEADER = ["原行号", "asterismId", "memberIndex", "桶", "判定理由", "可对上的列与依据", "原始行"]

MAG_LIMIT = 6.5  # 内置裁剪上限（含）；与 build_asterism_members.py 同口径

# ─────────────────────────────────────────────────────────────────────────────
# 复核结论（依据 stars.csv / star_names.csv / asterism_members.csv 实测行号固化）。
# 桶键：
#   magLimitExcluded 星表无此星（超 6.5 等裁剪或缺录），锚点各列在内置表全空；
#   anchorAmbiguous  锚点坐实到密近双星双组件，星名表无互证，无依据挑组件；
#   asterismConflict 锚点唯一指向已被另一星官认领的星，跨星官同位冲突；
#   noAnchor         仅给星座名，无拜耳 / 佛氏编号 / HIP / HD 任一可反查键，键列不足。
# ─────────────────────────────────────────────────────────────────────────────
VERDICTS = [
    # (unresolved 行号, 桶, 结论说明, 可对上的列与依据)
    (2, "anchorAmbiguous",
     "ψ¹ Psc 密近双星，内置表拆为 5121 / 5122 两组件；星名表对两组件均无中文名登记，无位距证据不硬认领。",
     "stars.csv 行334/335：id 5121/5122，(constellation=bayer Psc/Psi-1)、(constellation/flamsteed Psc/74)、HIP 5131/5132、HD 6456/6457 双组件全中；mag 5.330/5.550 均 ≤6.5。"),
    (3, "magLimitExcluded",
     "25 Hya 星等 7.07，超 6.5 等裁剪上限，内置表未收录；非锚点歧义。",
     "stars.csv 反查：flamsteed 25 Hya 空、HIP 45588 空、HD 80105 空，三列全缺席；Hya 佛氏编号序列自 24 直跳 26（stars.csv 行3616=26 Hya、行3619=27 Hya）。"),
    (4, "asterismConflict",
     "31 Hya=τ¹ Hya 四锚点唯一指向 46376，已归 xing/星宿二；星名表无中文名登记，无法凭名称消歧，保留冲突不重复认领。",
     "stars.csv 行3669：id 46376，bayer Tau-1、flam 31、HIP 46509、HD 81997、Hya、mag 4.590；members.csv 行124 xing/星宿二/46376/medium；star_names.csv 无 46376 条目。"),
    (5, "asterismConflict",
     "30 Hya=α Hya 唯一指向 46259，已归 xing/星宿一；星名表互证「星宿一」，张宿五认领无星名表支持，裁决留痕不并入。",
     "stars.csv 行3659：id 46259，bayer Alp、flam 30、HIP 46390、HD 81797、Hya、mag 1.990；names.csv 行232 zh-modern「星宿一」；members.csv 行123 xing/星宿一/46259/high。"),
    (6, "magLimitExcluded",
     "29 Hya 星等 6.53，超 6.5 等裁剪上限，内置表未收录。",
     "stars.csv 反查：flamsteed 29 Hya 空、HIP 46365 空、HD 81728 空，三列全缺席；Hya 佛氏序列 28（46088，行3648）之后直跳 30（46259，行3659）。"),
    (7, "noAnchor", "翼宿位次星仅给星座 Crt，无拜耳/佛氏编号/HIP/HD 任一可反查键，内置表无法唯一定位。", "无列可对：stars.csv 无星座单键唯一定位列；Crt 33 星中 21 颗无拜耳/佛氏锚点。"),
    (8, "noAnchor", "翼宿位次星仅给星座 Crt，无可用锚点。", "无列可对：同上，Crt 无锚点星 21 颗。"),
    (9, "noAnchor", "翼宿位次星仅给星座 Hya，无可用锚点。", "无列可对：Hya 243 星中 181 颗无拜耳/佛氏锚点。"),
    (10, "noAnchor", "翼宿位次星仅给星座 Hya，无可用锚点。", "无列可对：同上。"),
    (11, "noAnchor", "翼宿位次星仅给星座 Crt，无可用锚点。", "无列可对：同上。"),
    (12, "noAnchor", "翼宿位次星仅给星座 Crt，无可用锚点。", "无列可对：同上。"),
    (13, "noAnchor", "翼宿位次星仅给星座 Hya，无可用锚点。", "无列可对：同上。"),
    (14, "noAnchor", "翼宿位次星仅给星座 Hya，无可用锚点。", "无列可对：同上。"),
    (15, "noAnchor", "翼宿位次星仅给星座 Crt，无可用锚点。", "无列可对：同上。"),
    (16, "noAnchor", "翼宿位次星仅给星座 Crt，无可用锚点。", "无列可对：同上。"),
    (17, "noAnchor", "翼宿位次星仅给星座 Hya，无可用锚点。", "无列可对：同上。"),
    (18, "noAnchor", "翼宿位次星仅给星座 Hya，无可用锚点。", "无列可对：同上。"),
    (19, "noAnchor", "翼宿位次星仅给星座 Crt，无可用锚点。", "无列可对：同上。"),
    (20, "noAnchor", "翼宿位次星仅给星座 Hya，无可用锚点。", "无列可对：同上。"),
    (21, "noAnchor", "翼宿位次星仅给星座 Hya，无可用锚点。", "无列可对：同上。"),
    (22, "noAnchor", "翼宿位次星仅给星座 Hya，无可用锚点。", "无列可对：同上。"),
]

# 冲突裁决（回写 conflicts.tsv）。status 取值：
#   adjudicated       已裁决，winner 列写明胜方；loser 方 conflict-lost 留痕待古籍复核；
#   retained-dual     层级重复挂载（垣级 vs 星官级），非身份竞争，保留双挂；
#   conflict-retained  证据不足，保留冲突，不硬覆盖。
CONFLICT_ROWS = [
    {
        "starId": "49528",
        "asterismIds": "shangxiang|xuanyuan",
        "memberIndexes": "东上相|轩辕十四",
        "reason": ("status=adjudicated; winner=xuanyuan/轩辕十四; "
                    "basis=star_names.csv 行245 互证「轩辕十四」（49528 无「东上相」中文名登记；"
                    "members.csv 行172 shangxiang 自称互证「东上相」与星名表不符）；α Leo=Regulus，"
                    "BSC5/HYG v44 交叉核对; loser=shangxiang/东上相 conflict-lost，"
                    "待《晋书·天文志》《步天歌》上相星官逐星复核，本轮不硬删"),
    },
    {
        "starId": "76035",
        "asterismIds": "tianshi|guansuo",
        "memberIndexes": "贯索四|贯索四",
        "reason": ("status=retained-dual; type=层级重复挂载（tianshi 天市垣垣级轮廓 vs guansuo 贯索星官级）; "
                    "同一星同一位次名，star_names.csv 行364 互证「贯索四」；非身份竞争；"
                    "若收口星官级单一挂载，以 guansuo 为准"),
    },
    {
        "starId": "85436",
        "asterismIds": "wei|fuyue",
        "memberIndexes": "尾宿九|傅说",
        "reason": ("status=adjudicated; winner=wei/尾宿九; "
                    "basis=star_names.csv 行415 互证「尾宿九」；fuyue/傅说 行为 medium「现代复原定位，位次待校」，"
                    "无星名表互证; loser=fuyue/傅说 conflict-lost，待古籍逐星校订，本轮不硬删"),
    },
    {
        "starId": "46376",
        "asterismIds": "xing|zhang",
        "memberIndexes": "星宿二|张宿四",
        "reason": ("status=conflict-retained; anchor=τ¹ Hya（Tau-1 31 Hya，HIP 46509，HD 81997，stars.csv 行3669）; "
                    "星名表无中文名登记，无法凭名称消歧；两造均 medium；保留冲突，张宿四不重复认领，"
                    "待《仪象考成》卷十三张宿位次复核"),
    },
    {
        "starId": "46259",
        "asterismIds": "xing|zhang",
        "memberIndexes": "星宿一|张宿五",
        "reason": ("status=adjudicated; winner=xing/星宿一; "
                    "basis=star_names.csv 行232 互证「星宿一」（α Hya=Alphard）；zhang/张宿五 认领无星名表支持; "
                    "loser=zhang/张宿五 conflict-lost，不并入 members"),
    },
]


def _read(path: Path, delim: str) -> list[dict]:
    with path.open(encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f, delimiter=delim))


def _rows(path: Path, delim: str):
    if not path.exists():
        return []
    with path.open(encoding="utf-8", newline="") as f:
        return list(csv.reader(f, delimiter=delim))


def load_indexes():
    stars = _read(STARS_CSV, ",")
    names = _read(NAMES_CSV, ",")
    members = _read(MEMBERS_CSV, ",")
    by_id = {s["id"]: s for s in stars}
    return stars, by_id, members


def verify() -> list[str]:
    """复核全部资产一致性；返回问题清单（空 = 通过）。"""
    problems: list[str] = []
    stars, by_id, members = load_indexes()

    # 1) members.csv 悬空引用 + 行计数
    member_lines = _rows(MEMBERS_CSV, ",")
    if len(member_lines) != 768:
        problems.append(f"members.csv 物理行 {len(member_lines)} ≠ 768（1 表头 + 767 成员）")
    for m in members:
        if m["starId"] not in by_id:
            problems.append(f"members.csv 悬空 starId={m['starId']}（{m['asterismId']}/{m['memberIndex']}）")

    # 2) unresolved.tsv 21 行，逐行结论与真实反查一致
    unres = _read(UNRESOLVED_TSV, "\t")
    if len(unres) != 21:
        problems.append(f"unresolved.tsv 数据行 {len(unres)} ≠ 21")
    verdict_by_line = {v[0]: v for v in VERDICTS}
    if len(verdict_by_line) != 21:
        problems.append(f"VERDICTS 条数 {len(verdict_by_line)} ≠ 21")
    for i, u in enumerate(unres, start=2):
        v = verdict_by_line.get(i)
        if v is None:
            problems.append(f"unresolved 行{i} 缺结论")
            continue
        if u["asterismId"] not in ("kui", "xing", "zhang", "yi"):
            problems.append(f"行{i} asterismId 异常: {u['asterismId']}")
        # 真实反查：锚点内 HIP/HD 若在内置表存在，必须与结论桶一致
        anchor = u["anchor"]
        hip = re.search(r"HIP\s*(\d+)", anchor)
        hd = re.search(r"HD\s*(\d+)", anchor)
        hit_hip = any(s["hip"] == hip.group(1) for s in stars) if hip else False
        hit_hd = any(s["hd"] == hd.group(1) for s in stars) if hd else False
        bucket = v[1]
        if bucket == "magLimitExcluded" and (hit_hip or hit_hd):
            problems.append(f"行{i} 判 magLimitExcluded 但 HIP/HD 在内置表命中")
        if bucket == "anchorAmbiguous":
            pool = [s for s in stars if s["constellation"] == "Psc" and s["flamsteed"] == "74"]
            if len(pool) != 2:
                problems.append(f"行{i} Psc/74 组件数 {len(pool)} ≠ 2")
        if bucket == "asterismConflict":
            if not (hit_hip or hit_hd):
                problems.append(f"行{i} 判 asterismConflict 但锚点 HIP/HD 未坐实")

    # 3) conflicts.tsv 与 CONFLICT_ROWS 一致
    conflicts = _read(CONFLICTS_TSV, "\t")
    if len(conflicts) != len(CONFLICT_ROWS):
        problems.append(f"conflicts.tsv 数据行 {len(conflicts)} ≠ {len(CONFLICT_ROWS)}")
    for row, expect in zip(conflicts, CONFLICT_ROWS):
        for k in CONFLICT_HEADER:
            if row[k] != expect[k]:
                problems.append(f"conflicts.tsv 列 {k} 不一致: {row[k]!r} ≠ {expect[k]!r}")
        if expect["starId"] not in by_id:
            problems.append(f"conflict starId={expect['starId']} 不在 stars.csv")

    # 4) 台账 21 条，与 unresolved 原行一一对应
    ledger = _rows(LEDGER_TSV, "\t")
    if len(ledger) - 1 != 21:
        problems.append(f"台账数据行 {len(ledger) - 1} ≠ 21")
    ledger_orig = {r[0]: r for r in ledger[1:]}
    for i, u in enumerate(unres, start=2):
        if str(i) not in ledger_orig:
            problems.append(f"台账缺原行号 {i}")
    return problems


def render_conflicts() -> list[list[str]]:
    rows = [CONFLICT_HEADER]
    for c in CONFLICT_ROWS:
        rows.append([c[k] for k in CONFLICT_HEADER])
    return rows


def render_ledger(unres: list[dict]) -> list[list[str]]:
    verdict_by_line = {v[0]: v for v in VERDICTS}
    rows = [LEDGER_HEADER]
    for i, u in enumerate(unres, start=2):
        _, bucket, reason, evidence = verdict_by_line[i]
        raw = "\t".join([u[k] for k in UNRESOLVED_HEADER])
        rows.append([str(i), u["asterismId"], u["memberIndex"], bucket, reason, evidence, raw])
    return rows


def write_outputs() -> None:
    unres = _read(UNRESOLVED_TSV, "\t")
    # conflicts.tsv：保持生成器原口径（csv 模块 CRLF 行尾）
    with CONFLICTS_TSV.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\r\n")
        w.writerows(render_conflicts())
    # 台账：LF 行尾（docs 文本台账）
    with LEDGER_TSV.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerows(render_ledger(unres))


def main() -> int:
    ap = argparse.ArgumentParser(description="X149 星官成员未解/冲突复核")
    ap.add_argument("--check", action="store_true", help="只复核不写盘")
    args = ap.parse_args()

    if args.check:
        problems = verify()
        if problems:
            for p in problems:
                print(f"FAIL {p}")
            print("X149: CHECK FAIL")
            return 1
        print("X149: CHECK OK（members 768 行 / 未解 21 / 冲突 5 / 台账 21）")
        return 0

    write_outputs()
    problems = verify()
    if problems:
        for p in problems:
            print(f"FAIL {p}")
        print("X149: WRITE FAIL")
        return 1
    print("X149: OK（conflicts.tsv 5 条 / 台账 21 条；members.csv 未增删）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
