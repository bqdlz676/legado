#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""战役打包注册表 `map/campaigns.js`（window.CAMPAIGNS）生成与校验脚本。

为什么:
  壳（map/battle.html）只读 `campaigns.js` 里的 `window.CAMPAIGNS`，不直接遍历
  `map/campaigns/*.json`；JSON 是全量考据库（154 场），注册表是进演示包的选单。
  规格备案：中国战役 30 场。本脚本从已过 `build-campaigns.py --check` 的 JSON 本体
  收口选单，产物只由本脚本写，不手改 campaigns.js。

布阵口径（诚实标注）:
  JSON 里缺阵位的军队 `initialPos`、缺实数的兵力 `strength`、缺目标的 `target`
  一律保持 null / 缺省，不在注册表里预烤过程化坐标。阵位与默认兵力由引擎
  （`map/engine.js`）运行时兜底：缺坐标按阵营分侧、靠近战场中心布点
  （`fallbackCoord`），缺兵力取默认相对值 `DEFAULT_STRENGTH`，缺目标则追击最近
  敌对军。脚本不猜中心、不补兵力实数、不替军队落阵位；中心坐标（地望锚）仍取
  JSON 已回填值。

用法:
  python3 data_scripts/build-campaign-registry.py --update   # 重写 campaigns.js
  python3 data_scripts/build-campaign-registry.py --check    # 只校验不写文件
"""
import argparse
import json
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAMPAIGN_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "campaigns")
REGISTRY_JS = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "campaigns.js")

HEADER = "// ★ 落文·地理数据资产（见 docs/落文-地理数据资产.md）— 勿删、勿改结构"

# 规格备案中国战役 30 场选单（前 4 场为既有打包档，余 26 场从三锚齐的 cn 合法坐标档补入）。
SELECTION = [
    # 既有打包档
    "changping", "feishui", "gaixia", "sanjia",
    # 补入 26 场（high 置信优先，次取名战）
    "beijing", "caizhou", "canhepi", "chibi", "guandu", "handan", "hanzhong",
    "huangtiandang", "julu", "kunyang", "poyang", "shayuan", "songjin", "tumubao",
    "wancheng", "xiao", "yanling", "yashan", "bi", "chengpu", "guiling", "hulao",
    "jingxing", "mling", "muye", "yiling",
]

REG_KEYS = ["id", "title", "era", "context", "terrainFocus", "duration",
            "victory", "sides", "diplomacy", "armies", "events", "phases", "terrain"]

PROC_TERRAIN = {
    "ridges": [{"x": 0.25, "y": 0.3, "h": 0.7, "w": 0.25}],
    "rivers": [{"pts": [[0.1, 0.55], [0.5, 0.6], [0.9, 0.58]]}],
    "procedural": True,
}

# 军队随 JSON 原样保留的字段；其余运行时派生字段不进注册表。
ARMY_KEYS = ["id", "name", "side", "initialPos", "strength", "type", "fatigue",
             "morale", "intent", "target", "srcNote"]


def _load(cid: str) -> dict:
    path = os.path.join(CAMPAIGN_DIR, f"{cid}.json")
    with open(path, encoding="utf-8") as fh:
        return json.load(fh)


def _army(doc: dict) -> list:
    """军队随 JSON 原样投影；null 阵位/兵力/目标保留，交引擎运行时兜底。"""
    out = []
    for a in doc.get("armies", []):
        out.append({k: a[k] for k in ARMY_KEYS if k in a})
    return out


def build_registry() -> dict:
    registry = {}
    missing = []
    for cid in SELECTION:
        try:
            doc = _load(cid)
        except FileNotFoundError:
            missing.append(cid)
            continue
        if not doc.get("terrain"):
            doc["terrain"] = PROC_TERRAIN
        entry = {k: doc[k] for k in REG_KEYS if k in doc}
        entry["armies"] = _army(doc)
        registry[cid] = entry
    if missing:
        raise SystemExit("注册表选单缺 JSON：%s" % ", ".join(missing))
    return registry


def write_registry(registry: dict) -> None:
    body = json.dumps(registry, ensure_ascii=False, separators=(",", ":"))
    with open(REGISTRY_JS, "w", encoding="utf-8") as fh:
        fh.write(HEADER + "\n")
        fh.write("window.CAMPAIGNS = " + body + ";\n")


def read_registry() -> dict:
    with open(REGISTRY_JS, encoding="utf-8") as fh:
        text = fh.read()
    marker = "window.CAMPAIGNS = "
    start = text.index(marker) + len(marker)
    return json.loads(text[start:].rstrip().rstrip(";"))


def cmd_check() -> int:
    errs = []
    expected = build_registry()
    if not os.path.exists(REGISTRY_JS):
        print("REGISTRY: FAIL（campaigns.js 不存在）")
        return 1
    current = read_registry()
    if list(current.keys()) != SELECTION:
        errs.append("注册表选单与规格不一致：%s" % list(current.keys()))
    for cid, doc in expected.items():
        cur = current.get(cid)
        if cur is None:
            errs.append("%s：注册表缺场" % cid)
            continue
        if not cur.get("sides") or not cur.get("phases"):
            errs.append("%s：sides/phases 缺失" % cid)
        exp_armies = {a["id"]: a for a in doc.get("armies", [])}
        cur_armies = {a.get("id"): a for a in cur.get("armies", [])}
        if set(exp_armies) != set(cur_armies):
            errs.append("%s：军队名册与 JSON 不一致" % cid)
            continue
        for aid, ea in exp_armies.items():
            ca = cur_armies[aid]
            if ca.get("proceduralDeploy") is not None:
                errs.append("%s：军 %s 残留预烤布阵标记" % (cid, aid))
            # 阵位/兵力/目标为 null 属正常（引擎运行时兜底），不报错；
            # 仅核对已回填值与 JSON 一致，防止注册表被手改偏移。
            for k in ("initialPos", "strength", "target"):
                if ea.get(k) is not None and ea.get(k) != ca.get(k):
                    errs.append("%s：军 %s 的 %s 与 JSON 不一致" % (cid, aid, k))
    if errs:
        for e in errs:
            print("  ✗ " + e)
        print("REGISTRY: FAIL（场次 %d / 问题 %d）" % (len(current), len(errs)))
        return 1
    print("REGISTRY: OK（场次 %d / 阵位兵力 null 交引擎兜底）" % len(current))
    return 0


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--update", action="store_true")
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    if args.update:
        write_registry(build_registry())
        print("REGISTRY: UPDATED（%d 场）" % len(SELECTION))
    if args.check or not args.update:
        return cmd_check()
    return 0


if __name__ == "__main__":
    sys.exit(main())
