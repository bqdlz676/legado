#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""六场 capture 型战役兵力缺口登记（2026-12-06 单）。

背景：跨线引擎推演定位 gaochang / pingjiang / pingrang / wancheng_wan /
xincheng / yijing 六场双方 ``strength=null``（引擎回落占位 100，导致 capture 判不出）。

回源结论（本轮在仓内公版正史语料逐条检索）：
- 六场双方兵力在对应本纪/列传中均未载明可入库的整数兵力数字；
- 按仓内红线「取不到的兵力保持 null，脚本不补相对值/估算值」，JSON 维持 null；
- 缺口登记进战役源表 ``battle_unresolved.tsv``（collect-unresolved 对账到域台账
  ``_unresolved/campaign.tsv``），标注已试来源与待核方向。

口径：幂等按整行去重；不写任何 JSON 产物；不改既有坐标行；纯标准库、不联网。
"""
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BATTLE_UNRESOLVED = os.path.join(
    REPO_ROOT, "app", "src", "main", "assets", "map", "campaigns",
    "battle_unresolved.tsv")

# id → (标题, 已试正史来源册)
GAPS = {
    "gaochang": ("高昌之战", "《旧唐书·契苾何力传》;《新唐书·侯君集传》"),
    "pingjiang": ("平江之战", "《明史·太祖纪》;《明史·张士诚传》"),
    "pingrang": ("平壤之战", "《明史·李如松传》;《明史·日本传》"),
    "wancheng_wan": ("皖城之战", "《三国志·吴书·吴主传》"),
    "xincheng": ("新城之战", "《晋书·宣帝纪》"),
    "yijing": ("易京之战", "《三国志·魏书·公孙瓒传》"),
}

RETRY = "weekly: 周更 CI 重试；连续三轮仍缺转人工核源"
NEXT = ("wikisource-zh|https://zh.wikisource.org/|pending;"
        "other-edition|-|别本/校字复核;modern-military-history|-|待权威兵史多源交叉")


def main() -> int:
    with open(BATTLE_UNRESOLVED, encoding="utf-8") as fh:
        lines = fh.read().splitlines()
    existing = {ln for ln in lines if ln.strip() and not ln.startswith("#")}
    added = 0
    for cid, (title, src) in GAPS.items():
        missing = ("兵力：双方 strength 回源未得明载整数，置 null；"
                   "引擎侧占位 100 不代表真实兵力，数据位不填估算/相对值")
        tried = (f"{src}|-|本纪/列传未载双方整数兵力;"
                 "local-pd-histories|-|本轮已扫仓内正史语料")
        note = f"{title} 双方兵力待权威兵史/别本核到明载数字后补录"
        row = "\t".join([
            f"campaign-{cid}-strength", title, missing, tried, NEXT, RETRY, note,
        ])
        if row not in existing:
            lines.append(row)
            existing.add(row)
            added += 1
    with open(BATTLE_UNRESOLVED, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")
    print(f"STRENGTH-GAP: 登记 {added} 行（六场中已存在则跳过）；"
          f"源表 {BATTLE_UNRESOLVED}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
