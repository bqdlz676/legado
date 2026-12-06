#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 战役 sectors 三批分账台账（N1 口径 A7 / B9 / D72 / C66，2026-12-06）。

口径（《N1战役sectors供给口径-20261206.md》）:
  - A 批 7 场：兵力包络派生，成面资格确认；待阵营分组复核后落码。
  - B 批 9 场：机扫 ≥3 顶点候选；待朝代地域校验 + 阵营分组，不过则回落 D/C。
  - D 批 72 场：待补锚点（别名归并 / 朝代校验 / 世界地名层回补），各阵营 ≥3 点后升 B。
  - C 批 66 场：0 可解析坐标顶点；``sectors=[]`` + unresolved 登记，域外 10 场转世界层另盘。

红线:
  - 本脚本只落分账台账，**不生成任何 sectors 多边形**；机扫候选未过闸门不得出面。
  - 纯标准库、幂等；不联网；不碰 Kotlin；不凭印象补顶点 / 兵力。
  - 台账为数据产物，只由本脚本写盘。

产物: ``app/src/main/assets/map/campaigns/sectors_batches.tsv``
"""

from __future__ import annotations

import argparse
import json
import os
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CAMPAIGN_DIR = ROOT / "app" / "src" / "main" / "assets" / "map" / "campaigns"
LEDGER = CAMPAIGN_DIR / "sectors_batches.tsv"

# A 批 · 兵力包络派生（7）
BATCH_A = [
    "changping", "chibi", "feishui", "gaixia", "muye", "poyang", "sanjia",
]

# B 批 · 锚点候选 ≥3 顶点（9；hulao 预估稳成面，其余 8 场待人工核定）
BATCH_B = [
    "hulao", "caishi", "guiling", "handan", "hefeixincheng",
    "henandi", "hongdu", "huangtiandang", "wancheng",
]

# D 批 · 待补锚点（72 = P-D2 17 + P-D1 55）
BATCH_D = [
    # P-D2 两顶点 17
    "chentaoxie", "danyang", "gaoping", "hexi", "huoyi", "jimo", "longwan",
    "lukuan", "mangshan", "mie_shu", "miewu", "pengcheng", "qigouguan", "quyue",
    "taizhou_ming", "xiaoyaojin", "yancheng",
    # P-D1 一顶点 55
    "baideng", "baijiangkou", "bi", "changshe", "chanzhou", "chenggao",
    "dafeichuan", "dingchuan", "fanxiang", "fengtian", "fuling", "fuping",
    "gaolianghe", "guandu", "hanzhong", "hesanguan", "heyang", "hongshui",
    "hulubei", "jieting", "jiluoshan", "jingxing", "julu", "junjishan",
    "kunyang", "lantian", "lize", "miechen", "mingtiao", "nanjun", "pingjiang",
    "salamis", "sanfengshan", "shouchun", "shuiyuan", "sujun", "suyang",
    "taiyuan_ming", "taoxi", "thermopylae", "tongguan", "weishui", "xiangyang",
    "xianrenguan", "xiao", "xincheng", "xuge", "yanmen", "yashan", "yehuling",
    "yique", "yubi", "zhaogao", "zhongli", "zhuxianzhen",
]

# C 批 · 无锚留空（66 = 域外 10 + 中文 / 未标域 56）
BATCH_C = [
    # 域外 10（转 map/world 层另盘）
    "actium", "gaugamela", "hastings", "hattin", "manzikert", "marathon",
    "plataea", "teutoburg", "waterloo", "zama",
    # 中文 / 未标域 56
    "baima", "baixiang", "beijing", "bibi", "bitiguan", "boju", "buyuerhai",
    "caizhou", "canhepi", "changshao", "chencang", "chengpu", "chenqingzhi",
    "chenxia", "duangu", "fangtou", "gaochang", "guangzong", "guling",
    "haoshuichuan", "heqiao", "huayang", "jiana", "jieqiao", "jinzhai",
    "jixia", "liangtianpi", "liaoshen", "lueyang", "luoshui", "mayiyi",
    "mling", "mobei", "ningyuan", "pingrang", "ruxu", "saerhu", "sanchuankou",
    "sashui", "shayuan", "shiting", "shiyuan", "songjin", "talusi", "tumubao",
    "wancheng_wan", "xiling", "xiuyu", "yangren", "yanjin", "yanling",
    "yanyu", "yijing", "yiling", "yinshan", "zhuolu",
]

BATCH_META = {
    "A": ("qualified-candidate", "兵力包络派生；待阵营分组复核（多阵营逐方 ≥3 点）后落码；派生面标 "
          "geometryMethod=approx-force-envelope / confidence=medium，推演部署不得标 high"),
    "B": ("pending-gate", "机扫候选；待朝代地域校验 + 别名归并 + 人名/泛词剔除 + 阵营分组；"
          "各方 ≥3 个可回源点方可成面，不过回落 D/C"),
    "D": ("pending-source", "待补锚点：别名归并回表、朝代区间校验、世界地名层回补；"
          "补齐各阵营 ≥3 点后升 B；补不上落 C 登记 unresolved"),
    "C": ("empty", "0 可解析坐标顶点；sectors=[] + battle_unresolved.tsv 登记 missingFields=sectors；"
          "域外 10 场待世界地名层盘点后转层"),
}


def _title(cid: str) -> str:
    path = CAMPAIGN_DIR / f"{cid}.json"
    if not path.exists():
        return ""
    try:
        return json.loads(path.read_text(encoding="utf-8")).get("title", "")
    except (OSError, json.JSONDecodeError):
        return ""


def main() -> int:
    ap = argparse.ArgumentParser(description="战役 sectors 三批分账台账")
    ap.add_argument("--check", action="store_true", help="只校验重算与磁盘一致")
    args = ap.parse_args()

    batches = [("A", BATCH_A), ("B", BATCH_B), ("D", BATCH_D), ("C", BATCH_C)]
    rows: list[str] = ["# batch\tid\ttitle\tgate_status\tblockers"]
    seen: list[str] = []
    for tag, ids in batches:
        status, blockers = BATCH_META[tag]
        for cid in ids:
            rows.append("\t".join([tag, cid, _title(cid), status, blockers]))
            seen.append(cid)

    # 覆盖校验：台账合计须与磁盘战役场数一致；重复 / 遗漏即报错。
    on_disk = {p.stem for p in CAMPAIGN_DIR.glob("*.json")}
    dup = [x for x in seen if seen.count(x) > 1]
    missing = sorted(on_disk - set(seen))
    extra = sorted(set(seen) - on_disk)
    if len(seen) != 154 or dup or missing or extra:
        print(f"LEDGER: FAIL（台账 {len(seen)} / 磁盘 {len(on_disk)} / 重复 {len(set(dup))} / "
              f"缺 {len(missing)} / 多 {len(extra)}）")
        if missing:
            print("  缺场: " + ", ".join(missing))
        if extra:
            print("  多场: " + ", ".join(extra))
        return 1

    text = "\n".join(rows) + "\n"
    if args.check:
        if not LEDGER.exists() or LEDGER.read_text(encoding="utf-8") != text:
            print("[check] sectors 分账台账与重算不一致")
            return 1
        print(f"[check] sectors 分账台账一致（A{len(BATCH_A)} / B{len(BATCH_B)} / "
              f"D{len(BATCH_D)} / C{len(BATCH_C)} = {len(seen)}）")
        return 0

    LEDGER.write_text(text, encoding="utf-8")
    print(f"SECTORS-LEDGER: OK（A{len(BATCH_A)} / B{len(BATCH_B)} / D{len(BATCH_D)} / "
          f"C{len(BATCH_C)} = {len(seen)}；未生成任何 sectors 多边形）")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
