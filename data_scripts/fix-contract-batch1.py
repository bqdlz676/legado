#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""数据先行第一批契约补列修复（fix-contract-batch1.py）。

只补 W311 闸报出的四类缺口，不碰 char_dict（归 D-01 字典包）、不造三张缺表、
不执行落位迁移；只写数据与本脚本，不动 core/app 代码。

覆盖步骤（--step 选择，默认 all）：
  place-type      place_entity.txt 的 type 字母编码 A/P 归一到契约枚举 点|面。
  era-source      era.json 519 条补 source / confidence；朝代→史源映射并校验。
  allusion-source allusion.txt 补 source 列（回源公版典籍篇名，无据标待考+low）。
  campaign        四个战役 JSON 补契约字段与 source/confidence，缺口空数组 + _notes。

口径铁律：
  - 幂等：已带合规标签的条目不再改写；重复执行结果收敛。
  - 可回源：每条 source 指向公版史书/典籍（书名+篇名/卷次）；无据即标「待考」，
    不为降闸数字填假 source。
  - 备份：改动前把原件复制到 data_scripts/_backup/（闸只扫 app/src/main/assets/，
    备份不进扫描面）；备份已存在则保留最早原件，不覆盖。
  - --check：只统计与校验，不写盘。
  - 纯标准库、不联网；不跑任何编译命令，不做 git 写操作。

用法（仓库根）：
  python3 data_scripts/fix-contract-batch1.py --step all
  python3 data_scripts/fix-contract-batch1.py --step era-source --check
  python3 data_scripts/fix-contract-batch1.py --check
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
BACKUP_DIR = os.path.join(REPO_ROOT, "data_scripts", "_backup")

PLACE_REL = "place_entity.txt"
ERA_REL = "era.json"
ALLUSION_REL = "allusion.txt"
CAMPAIGN_DIR = os.path.join("map", "campaigns")

# ---------------------------------------------------------------------------
# era：朝代 → 公版史源（书名 + 篇/纪）与默认置信度。
# 为什么按朝代挂史源：契约 era 字段含「国别」，source 必须与朝代号对得上；
# 正史有专纪者记 high，附传/外国传/北史互见者记 medium。
# 置信度三档（契约卷首 §三）：原文直书 high / 纪年推算 medium / 异说并存 low。
# ---------------------------------------------------------------------------
DYNASTY_SOURCE: dict[str, tuple[str, str]] = {
    "西汉": ("《汉书》本纪（武帝纪至平帝纪）；《史记·汉兴以来将相名臣年表》", "high"),
    "新": ("《汉书·王莽传》", "medium"),
    "东汉": ("《后汉书》本纪（光武帝纪至献帝纪）", "high"),
    "魏": ("《三国志·魏书》本纪（武帝纪/文帝纪/明帝纪/三少帝纪）", "high"),
    "蜀": ("《三国志·蜀书·后主传》", "high"),
    "吴": ("《三国志·吴书·吴主传》", "high"),
    "西晋": ("《晋书》本纪（武帝纪/惠帝纪/愍帝纪）", "high"),
    "东晋": ("《晋书》本纪（元帝纪至恭帝纪）", "high"),
    "宋": ("《宋书》本纪（武帝纪至顺帝纪）", "high"),
    "齐": ("《南齐书》本纪（高帝纪至和帝纪）", "high"),
    "梁": ("《梁书》本纪（武帝纪至敬帝纪）", "high"),
    "陈": ("《陈书》本纪（武帝纪至后主纪）", "high"),
    "北魏": ("《魏书》本纪（道武帝纪至孝武帝纪）", "high"),
    "东魏": ("《魏书》《北史·魏本纪》（孝静帝纪，附见）", "medium"),
    "西魏": ("《北史·魏本纪》《周书》（文帝/废帝/恭帝，附见）", "medium"),
    "北周": ("《周书》本纪（孝闵帝纪至静帝纪）", "high"),
    "北齐": ("《北齐书》本纪（文宣帝纪至幼主纪）", "high"),
    "隋": ("《隋书》本纪（高祖纪至恭帝纪）", "high"),
    "唐": ("《旧唐书》本纪（高祖纪至哀帝纪）", "high"),
    "周": ("《新唐书·则天皇后本纪》（武周）", "high"),
    "后梁": ("《旧五代史·梁书》本纪", "high"),
    "后唐": ("《旧五代史·唐书》本纪", "high"),
    "后晋": ("《旧五代史·晋书》本纪", "high"),
    "后汉": ("《旧五代史·汉书》本纪", "high"),
    "后周": ("《旧五代史·周书》本纪", "high"),
    "北宋": ("《宋史》本纪（太祖纪至钦宗纪）", "high"),
    "南宋": ("《宋史》本纪（高宗纪至帝昺纪）", "high"),
    "辽": ("《辽史》本纪（太祖纪至天祚帝纪）", "high"),
    "金": ("《金史》本纪（太祖纪至哀宗纪）", "high"),
    "元": ("《元史》本纪（世祖纪至顺帝纪）", "high"),
    "西夏": ("《宋史·外国传·夏国》（年号互见，正史无西夏专纪）", "medium"),
    "明": ("《明史》本纪（太祖纪至庄烈帝纪）", "high"),
    "清": ("《清史稿》本纪（太祖纪至宣统帝纪）", "high"),
}

# 战役回填配置：史源、置信度、阶段脉络、缺口备注。
# 阶段(phases)只录史书叙事脉络，不录兵力/伤亡等不可考数值；填不了的留空数组。
CAMPAIGN_PATCH: dict[str, dict] = {
    "changping": {
        "source": "《史记·白起王翦列传》；《史记·赵世家》",
        "confidence": "high",
        "victory_target": None,  # 已有 target=zhaokuo，保留
        "phases": [
            {"phase": "对峙坚壁", "note": "廉颇筑垒固守，秦军屡攻不下",
             "source": "《史记·白起王翦列传》"},
            {"phase": "易将出击", "note": "赵括代廉颇，悉军出击求战",
             "source": "《史记·赵世家》"},
            {"phase": "绝道合围", "note": "白起奇兵二万五千绝赵军后，断赵粮道",
             "source": "《史记·白起王翦列传》"},
            {"phase": "决战", "note": "赵括中箭死，赵军降；坑杀降卒数目史书有异说，本件不录数值",
             "source": "《史记·白起王翦列传》"},
        ],
        "notes": [
            "兵力 strength 为引擎推演相对值，非史书实数；phases 为叙事脉络分段，非精确纪年。",
            "除 gaixia 外三战缺 heightMap 高程图层；契约未将 heightMap 列为必填，留待地形图层单补。",
        ],
    },
    "feishui": {
        "source": "《资治通鉴》卷一百五·晋纪二十七；《晋书·谢玄传》",
        "confidence": "high",
        "victory_target": "fujian",  # 现缺 target：前秦主帅苻坚
        "phases": [
            {"phase": "前锋接战", "note": "苻融前锋陷寿阳，刘牢之破梁成于洛涧",
             "source": "《资治通鉴》卷一百五"},
            {"phase": "淝水对峙", "note": "苻坚屯寿阳，晋军陈兵淝水东岸",
             "source": "《晋书·谢玄传》"},
            {"phase": "后撤让渡", "note": "苻坚许晋军半渡，下令后撤让渡",
             "source": "《资治通鉴》卷一百五"},
            {"phase": "溃退争渡", "note": "朱序阵后呼「秦兵败矣」，秦军大溃，自相蹈藉",
             "source": "《晋书·谢玄传》"},
        ],
        "notes": [
            "victory.target 据前秦主帅推定；兵力 strength 为引擎推演相对值，非史书实数。",
            "phases 为叙事脉络分段，非精确纪年；缺 heightMap 高程图层，留待地形图层单补。",
        ],
    },
    "gaixia": {
        "source": "《史记·项羽本纪》；《史记·高祖本纪》",
        "confidence": "high",
        "victory_target": None,
        "phases": [
            {"phase": "会师合围", "note": "刘邦约韩信、彭越、英布会师，围项羽于垓下",
             "source": "《史记·高祖本纪》"},
            {"phase": "四面楚歌", "note": "夜闻汉军四面楚歌，楚军士气崩溃",
             "source": "《史记·项羽本纪》"},
            {"phase": "突围乌江", "note": "项羽溃围南出，至乌江自刎",
             "source": "《史记·项羽本纪》"},
        ],
        "notes": [
            "兵力 strength 为引擎推演相对值，非史书实数；phases 为叙事脉络分段，非精确纪年。",
        ],
    },
    "sanjia": {
        "source": "《史记·晋世家》；《战国策·赵策一》",
        "confidence": "high",
        "victory_target": None,
        "phases": [
            {"phase": "晋阳被围", "note": "智伯瑶率韩魏围赵襄子于晋阳",
             "source": "《史记·晋世家》"},
            {"phase": "汾水灌城", "note": "引汾水灌晋阳，城中易子而食",
             "source": "《战国策·赵策一》"},
            {"phase": "韩魏反戈", "note": "张孟谈夜说韩康子、魏桓子，三家盟而反智",
             "source": "《战国策·赵策一》"},
            {"phase": "智氏覆灭", "note": "韩魏赵共杀智伯瑶，三分其地",
             "source": "《史记·晋世家》"},
        ],
        "notes": [
            "兵力 strength 为引擎推演相对值，非史书实数；phases 为叙事脉络分段，非精确纪年。",
            "缺 heightMap 高程图层，留待地形图层单补。",
        ],
    },
}

BRACKET_RE = re.compile(r"《([^》]*)》")


def backup_path(rel: str) -> str:
    flat = rel.replace("/", "__")
    return os.path.join(BACKUP_DIR, flat + ".bak")


def ensure_backup(rel: str, check: bool) -> None:
    """改动前备份原件；备份已存在则保留最早原件（不覆盖）。"""
    src = os.path.join(ASSETS, rel)
    dst = backup_path(rel)
    if check:
        return
    os.makedirs(BACKUP_DIR, exist_ok=True)
    if not os.path.exists(dst) and os.path.exists(src):
        shutil.copy2(src, dst)


# ---------------------------------------------------------------------------
# 步骤 1：place_entity type 归一
# ---------------------------------------------------------------------------

def fix_place_type(check: bool) -> dict:
    rel = PLACE_REL
    path = os.path.join(ASSETS, rel)
    with open(path, encoding="utf-8") as fh:
        lines = fh.readlines()

    count = {"P": 0, "A": 0, "点": 0, "面": 0, "其它/空": 0}
    changed = 0
    out_lines: list[str] = []
    for line in lines:
        body = line.rstrip("\n").rstrip("\r")
        if not body or body.startswith("#"):
            # 表头注释同步把字母编码说明改成中文枚举。
            body = body.replace("类型(P点/A面)", "类型(点/面)")
            out_lines.append(body + "\n")
            continue
        row = body.split("\t")
        raw = row[1].strip() if len(row) > 1 else ""
        if raw == "P":
            row[1] = "点"
            count["P"] += 1
            changed += 1
        elif raw == "A":
            row[1] = "面"
            count["A"] += 1
            changed += 1
        elif raw == "点":
            count["点"] += 1
        elif raw == "面":
            count["面"] += 1
        else:
            count["其它/空"] += 1
        out_lines.append("\t".join(row) + "\n")

    print("[place-type] 归一计数：P→点 %d，A→面 %d；已合规 点 %d / 面 %d；其它/空 %d"
          % (count["P"], count["A"], count["点"], count["面"], count["其它/空"]))
    if not check:
        ensure_backup(rel, check)
        with open(path, "w", encoding="utf-8") as fh:
            fh.writelines(out_lines)
        print("[place-type] 写回 %s（改动 %d 行）" % (rel, changed))
    else:
        print("[place-type] --check：未写盘")
    return count


# ---------------------------------------------------------------------------
# 步骤 2：era.json 补 source / confidence
# ---------------------------------------------------------------------------

def fix_era_source(check: bool) -> dict:
    rel = ERA_REL
    path = os.path.join(ASSETS, rel)
    with open(path, encoding="utf-8") as fh:
        doc = json.load(fh)

    # 跨朝代重名年号：同名出现在 ≥2 个不同国别 → 异说并存，标 low 待消歧。
    name_dyn: dict[str, set[str]] = {}
    for row in doc:
        name_dyn.setdefault(row["n"], set()).add(row["d"])
    homonyms = {n for n, ds in name_dyn.items() if len(ds) >= 2}

    unmapped: list[str] = []
    conf_count = {"high": 0, "medium": 0, "low": 0}
    filled = 0
    kept = 0

    for row in doc:
        dynasty = row.get("d", "")
        if dynasty not in DYNASTY_SOURCE:
            unmapped.append("%s/%s" % (row.get("n"), dynasty))
            continue
        source, default_conf = DYNASTY_SOURCE[dynasty]
        # 异说并存（跨朝重名）压到 low；否则用朝代默认档。
        conf = "low" if row["n"] in homonyms else default_conf
        if row.get("source") and row.get("confidence"):
            kept += 1
            conf_count[row["confidence"]] = conf_count.get(row["confidence"], 0) + 1
            continue
        row["source"] = source
        row["confidence"] = conf
        filled += 1
        conf_count[conf] += 1

    if unmapped:
        print("[era-source] 未映射朝代（不编造 source，需人工补史源）：%s"
              % "；".join(sorted(set(unmapped))))
    print("[era-source] 条目 %d；本次补填 %d；已带标签保留 %d；置信度分布 high %d / medium %d / low %d"
          % (len(doc), filled, kept, conf_count["high"], conf_count["medium"],
             conf_count["low"]))

    if not check and not unmapped:
        ensure_backup(rel, check)
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(json.dumps(doc, ensure_ascii=False, separators=(",", ":")))
        print("[era-source] 写回 %s（紧凑 JSON，无尾换行）" % rel)
    elif check:
        print("[era-source] --check：未写盘")
    return {"filled": filled, "kept": kept, "confidence": conf_count,
            "unmapped": sorted(set(unmapped))}


# ---------------------------------------------------------------------------
# 步骤 3：allusion.txt 补 source 列
# ---------------------------------------------------------------------------

def classify_allusion(citation: str) -> tuple[str, str]:
    """从旧「出处」句回源：返回 (source, confidence)。

    - 句中含《书名·篇名》→ 取首个括号内典籍；带篇名(·) high，仅书名 medium。
    - 无书名（无出处/互见条目/现代著述未署公版书名）→ 待考 + low。
    """
    m = BRACKET_RE.search(citation)
    if m:
        book = m.group(1).strip(" ：，。、")
        if not book:
            return "待考", "low"
        if "·" in book:
            return book, "high"
        return book, "medium"
    return "待考", "low"


def fix_allusion_source(check: bool) -> dict:
    rel = ALLUSION_REL
    path = os.path.join(ASSETS, rel)
    with open(path, encoding="utf-8") as fh:
        lines = fh.readlines()

    count = {"high": 0, "medium": 0, "low": 0}
    out_lines: list[str] = []
    rows = 0
    already = 0
    for line in lines:
        body = line.rstrip("\n").rstrip("\r")
        if not body or body.startswith("#"):
            out_lines.append(body + "\n")
            continue
        row = body.split("\t")
        rows += 1
        # 幂等：已是 5 列且末列合法置信度 → 原样保留。
        if len(row) >= 5 and row[4] in ("high", "medium", "low"):
            already += 1
            count[row[4]] += 1
            out_lines.append("\t".join(row[:5]) + "\n")
            continue
        citation = row[3] if len(row) > 3 else ""
        source, conf = classify_allusion(citation)
        row = (row[0], row[1] if len(row) > 1 else "",
               row[2] if len(row) > 2 else "", source, conf)
        count[conf] += 1
        out_lines.append("\t".join(row) + "\n")

    print("[allusion-source] 条目 %d；已合规保留 %d；置信度分布 high(直引篇名) %d / medium(仅书名) %d / low(待考) %d"
          % (rows, already, count["high"], count["medium"], count["low"]))

    if not check:
        ensure_backup(rel, check)
        with open(path, "w", encoding="utf-8") as fh:
            fh.writelines(out_lines)
        print("[allusion-source] 写回 %s（4 列 → 5 列：词/拼音/释义/source/confidence）" % rel)
    else:
        print("[allusion-source] --check：未写盘")
    return {"rows": rows, "already": already, "confidence": count}


# ---------------------------------------------------------------------------
# 步骤 4：战役 JSON 回填
# ---------------------------------------------------------------------------

def fix_campaigns(check: bool) -> dict:
    camp_dir = os.path.join(ASSETS, CAMPAIGN_DIR)
    summary: dict[str, dict] = {}
    for cid, patch in CAMPAIGN_PATCH.items():
        rel = os.path.join(CAMPAIGN_DIR, cid + ".json")
        path = os.path.join(ASSETS, rel)
        with open(path, encoding="utf-8") as fh:
            doc = json.load(fh)

        changed = []
        if not doc.get("source"):
            doc["source"] = patch["source"]
            changed.append("source")
        if doc.get("confidence") not in ("high", "medium", "low"):
            doc["confidence"] = patch["confidence"]
            changed.append("confidence")
        # victory 三要素补齐；target 缺则按史源主帅推定，已有则保留。
        victory = doc.setdefault("victory", {})
        if patch["victory_target"] and not victory.get("target"):
            victory["target"] = patch["victory_target"]
            changed.append("victory.target")
        # 契约数组字段缺位即补空数组（不编造条目）。
        for key in ("sides", "diplomacy", "armies", "events", "phases"):
            if key not in doc or doc[key] is None:
                doc[key] = []
                changed.append(key)
        if not doc.get("phases"):
            doc["phases"] = patch["phases"]
            changed.append("phases")
        doc["_notes"] = patch["notes"]

        summary[cid] = {"changed": changed,
                        "source": doc["source"], "confidence": doc["confidence"]}
        print("[campaign] %s：补 %s" % (cid, "、".join(changed) if changed else "无（已合规）"))

        if not check:
            ensure_backup(rel, check)
            with open(path, "w", encoding="utf-8") as fh:
                json.dump(doc, fh, ensure_ascii=False, indent=1)
                fh.write("\n")
            print("[campaign] 写回 %s" % rel)

    if check:
        print("[campaign] --check：未写盘")
    return summary


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="数据先行第一批契约补列修复")
    ap.add_argument("--step", choices=["place-type", "era-source", "allusion-source",
                                       "campaign", "all"], default="all")
    ap.add_argument("--check", action="store_true",
                    help="只统计与校验，不写盘（备份也不落盘）")
    args = ap.parse_args()

    steps = ["place-type", "era-source", "allusion-source", "campaign"] \
        if args.step == "all" else [args.step]

    if "place-type" in steps:
        fix_place_type(args.check)
    if "era-source" in steps:
        fix_era_source(args.check)
    if "allusion-source" in steps:
        fix_allusion_source(args.check)
    if "campaign" in steps:
        fix_campaigns(args.check)

    print("DONE-BATCH1（check=%s）" % args.check)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
