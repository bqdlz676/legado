#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 异象史源表生成器（裁决令 §三：C-20 豁免采纳并存）。

口径:
  - 内置 REGISTRY 18 条有源（日食 8 / 彗孛 3 / 星陨 3 / 月食 2 / 客星 1 / 景星 1），
    逐字回源 core/anomaly/AnomalySourceIndex.kt 内置常量；
  - 补源 12 条（荧惑守心 / 五星连珠 / 太白昼见 / 天狗 各 3 条），四字段可溯，
    回源《异象史源表-补源可行性实证-20261206.md》；
  - 兜底 4 条（sourceResolved=false），四字段留空，理由落 fallbackReason 单独标注。

硬约束:
  - 纯标准库、幂等；不联网；不读系统时钟；不取随机；不碰 Kotlin / 测试代码。
  - 数据产物只由本脚本写盘；不跑 data-manifest --update（清单统一收口归主控终核）。
  - 四字段齐全才判有源；补源四类各 ≥2 条、合计 ≥8 条。

产物: ``app/src/main/assets/anomaly/sources.tsv``
"""

from __future__ import annotations

import argparse
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
ANOMALY_DIR = ASSETS / "anomaly"
SOURCES_TSV = ANOMALY_DIR / "sources.tsv"

HEADER = ["anomalyId", "bookName", "sectionName", "lineNo", "quote",
          "sourceResolved", "fallbackReason"]

# ── 内置 REGISTRY 18 条有源（回源 AnomalySourceIndex.kt 常量，逐字保留） ──────────
REGISTRY_SOURCED: list[tuple[str, str, str, int, str]] = [
    # 日食 8
    ("SOLAR_ECLIPSE", "诗经", "小雅·节南山之什·十月之交", 1291,
     "十月之交，朔月辛卯。日有食之，亦孔之丑。"),
    ("SOLAR_ECLIPSE", "春秋左传", "春秋经（隐公三年）", 57,
     "【经】三年春王二月，己巳，日有食之。"),
    ("SOLAR_ECLIPSE", "春秋左传", "春秋传（桓公十七年）", 394,
     "冬十月朔，日有食之。"),
    ("SOLAR_ECLIPSE", "春秋左传", "春秋经（庄公十八年）", 576,
     "【经】十有八年春王三月，日有食之。"),
    ("SOLAR_ECLIPSE", "礼记", "曾子问", 1220,
     "当祭而日食，大庙火，其祭也如之何？"),
    ("SOLAR_ECLIPSE", "礼记", "曾子问", 1248,
     "葬引至于堩，日有食之，则有变乎"),
    ("SOLAR_ECLIPSE", "春秋繁露", "卷第四·王道第六", 42,
     "日为之食，星霣如雨，雨螽，沙鹿崩"),
    ("SOLAR_ECLIPSE", "春秋繁露", "二端第十五", 72,
     "故书日蚀，星陨，有蜮，山崩"),
    # 月食 2
    ("LUNAR_ECLIPSE", "礼记", "昏义", 3490,
     "妇顺不修，阴事不得，适见于天，月为之食。"),
    ("LUNAR_ECLIPSE", "周礼", "春官·大司乐", 351,
     "凡日月食、四镇五岳崩、大傀异灾、诸侯薨"),
    # 彗孛 3
    ("COMET_BEIDOU", "尔雅", "释天第八", 890,
     "彗星为欃枪，奔星为彴约。"),
    ("COMET_BEIDOU", "春秋左传", "春秋传（昭公十七年）", 3194,
     "冬，有星孛于大辰，西及汉。"),
    ("COMET_BEIDOU", "春秋繁露", "卷第四·王道第六", 42,
     "彗星见于东方，孛于大辰"),
    # 客星 1
    ("GUEST_STAR", "春秋左传", "春秋传（昭公十年）", 3046,
     "有星出于婺女。郑裨灶言于子产曰"),
    # 星陨 3
    ("STAR_FALL", "春秋左传", "春秋经（庄公七年）", 463,
     "夏四月辛卯，夜，恒星不见。夜中，星陨如雨。"),
    ("STAR_FALL", "春秋左传", "春秋传（庄公七年）", 466,
     "星陨如雨，与雨偕也。"),
    ("STAR_FALL", "春秋繁露", "卷第四·王道第六", 42,
     "星霣如雨，雨螽，沙鹿崩"),
    # 景星 1
    ("AUSPICIOUS_STAR", "春秋繁露", "卷第四·王道第六", 41,
     "王正，则元气和顺，风雨时，景星见，黄龙下"),
]

# ── 补源 12 条（实证候选，四字段可溯） ──────────────────────────────────────
SUPPLEMENT_SOURCED: list[tuple[str, str, str, int, str]] = [
    # 荧惑守心 3
    ("MARS_RETROGRADE_COR", "前汉书", "卷二十六（天文/五行志）", 3168,
     "十二年春荧惑守心【李奇曰心为天王也】四月宫车晏驾。"),
    ("MARS_RETROGRADE_COR", "前汉书", "卷二十六（天文/五行志）", 3202,
     "二年春荧惑守心，二月乙丑丞相翟方进欲塞灾异自杀，三月丙戌宫车晏驾。"),
    ("MARS_RETROGRADE_COR", "明史", "列传第一百四十六", 19769,
     "十一年五月，荧惑守心，下诏修省，有『哀恳上帝』语。"),
    # 五星连珠 3
    ("FIVE_PLANETS_ALIGN", "前汉书", "高帝纪第一上", 638,
     "元年冬十月……五星聚于东井。"),
    ("FIVE_PLANETS_ALIGN", "元史", "卷一 本纪第一", 98,
     "丁丑，五星聚见于西南。驻跸盐州川。"),
    ("FIVE_PLANETS_ALIGN", "明史", "志第二天文二", 1017,
     "嘉靖三年正月壬午，五星聚于营室。"),
    # 太白昼见 3
    ("VENUS_DAYLIGHT", "元史", "卷三 本纪第三", 194,
     "六月，太白昼见。"),
    ("VENUS_DAYLIGHT", "元史", "卷十四 本纪第十四", 918,
     "庚子，太白昼见。"),
    ("VENUS_DAYLIGHT", "元史", "卷十八 本纪第十八", 1114,
     "戊申，太白昼见，又犯鬼。"),
    # 天狗 3
    ("SKY_DOG", "宋史", "本纪第一", 24,
     "乙丑，天狗堕西南。"),
    ("SKY_DOG", "宋史", "本纪第二十三", 3761,
     "壬子，天狗坠地。有声如雷。"),
    ("SKY_DOG", "元史", "卷五十一 志第三下", 3732,
     "大名路大名县有星如火，自东南流，尾如曳篲，坠入于地，化为石……太史验视云『天狗也』，命藏于库。"),
]

# ── 兜底 4 条（sourceResolved=false，理由逐字回源内置常量） ───────────────────
FALLBACKS: list[tuple[str, str]] = [
    ("MARS_RETROGRADE_COR",
     "仓内「荧惑」仅见《庄子集释》释文通假注与《春秋繁露》比喻义（谗邪荧惑其君），"
     "无「荧惑守心」天象事件句；「守心」命中皆为「守陴」「有守心」等动词短语，非守心占。"),
    ("FIVE_PLANETS_ALIGN",
     "仓内「五星连珠」「五星聚」0 命中；「连珠」仅见《庄子集释》释文、《楚辞补注》"
     "注语，非天象五星连珠占。"),
    ("VENUS_DAYLIGHT",
     "仓内「昼见」「太白昼」0 命中；「太白」仅见《广雅》星名释义（太白谓之长庚）"
     "与《说文解字》引星经注，无太白昼见事件句。"),
    ("SKY_DOG",
     "仓内「天狗」仅见《尔雅》《说文解字》鸟名「鴗，天狗也」与《广雅》星气名罗列，"
     "无天狗坠陨 / 妖星事件句。"),
]

VALID_IDS = {
    "MARS_RETROGRADE_COR", "COMET_BEIDOU", "SOLAR_ECLIPSE", "LUNAR_ECLIPSE",
    "FIVE_PLANETS_ALIGN", "GUEST_STAR", "VENUS_DAYLIGHT", "SKY_DOG",
    "STAR_FALL", "AUSPICIOUS_STAR",
}

SUPPLEMENT_TYPES = {"MARS_RETROGRADE_COR", "FIVE_PLANETS_ALIGN",
                    "VENUS_DAYLIGHT", "SKY_DOG"}


def _build_rows() -> list[list[str]]:
    rows: list[list[str]] = []
    for anomaly, book, section, line, quote in REGISTRY_SOURCED:
        rows.append([anomaly, book, section, str(line), quote, "true", ""])
    for anomaly, book, section, line, quote in SUPPLEMENT_SOURCED:
        rows.append([anomaly, book, section, str(line), quote, "true", ""])
    for anomaly, reason in FALLBACKS:
        rows.append([anomaly, "", "", "", "", "false", reason])
    return rows


def _render(rows: list[list[str]]) -> str:
    lines = ["\t".join(HEADER)]
    lines += ["\t".join(r) for r in rows]
    return "\n".join(lines) + "\n"


def _validate(rows: list[list[str]]) -> list[str]:
    errs: list[str] = []
    seen: set[tuple[str, str, str, str, str]] = set()
    sourced_by_type: dict[str, int] = {}

    for i, r in enumerate(rows, start=2):
        if len(r) != len(HEADER):
            errs.append(f"行 {i}: 列数 {len(r)} ≠ {len(HEADER)}")
            continue
        anomaly, book, section, line, quote, resolved, reason = r
        if anomaly not in VALID_IDS:
            errs.append(f"行 {i}: 未登记 anomalyId {anomaly!r}")
        key = (anomaly, book, section, line, quote)
        if key in seen:
            errs.append(f"行 {i}: 重复条目 {key}")
        seen.add(key)

        if resolved == "true":
            if not book.strip() or not section.strip() or not quote.strip():
                errs.append(f"行 {i}: 有源行四字段非空校验失败")
            if not line.strip() or not line.isdigit() or int(line) <= 0:
                errs.append(f"行 {i}: lineNo 非法 {line!r}")
            if reason.strip():
                errs.append(f"行 {i}: 有源行 fallbackReason 应留空")
            sourced_by_type[anomaly] = sourced_by_type.get(anomaly, 0) + 1
        elif resolved == "false":
            if book.strip() or section.strip() or line.strip() or quote.strip():
                errs.append(f"行 {i}: 兜底行四字段应留空")
            if not reason.strip():
                errs.append(f"行 {i}: 兜底行 fallbackReason 非空校验失败")
        else:
            errs.append(f"行 {i}: sourceResolved 非法 {resolved!r}")

    # 补源下限：四类各 ≥2 条；有源合计 ≥8。
    for t in SUPPLEMENT_TYPES:
        n = sourced_by_type.get(t, 0)
        if n < 2:
            errs.append(f"补源类型 {t} 仅 {n} 条，未达 ≥2 条下限")
    if sum(sourced_by_type.values()) < 8:
        errs.append("有源条目合计未达 ≥8 条下限")
    return errs


def main() -> int:
    ap = argparse.ArgumentParser(description="异象史源表生成器")
    ap.add_argument("--check", action="store_true", help="只校验重算与磁盘一致，不写盘")
    args = ap.parse_args()

    rows = _build_rows()
    errs = _validate(rows)
    if errs:
        for e in errs:
            print("  ✗ " + e)
        return 1

    text = _render(rows)
    if args.check:
        if not SOURCES_TSV.exists():
            print("[check] sources.tsv 缺失")
            return 1
        if SOURCES_TSV.read_text(encoding="utf-8") != text:
            print("[check] sources.tsv 与重算结果不一致")
            return 1

    ANOMALY_DIR.mkdir(parents=True, exist_ok=True)
    if not args.check:
        SOURCES_TSV.write_text(text, encoding="utf-8")

    sourced = [r for r in rows if r[5] == "true"]
    fallback = [r for r in rows if r[5] == "false"]
    by_type: dict[str, int] = {}
    for r in sourced:
        by_type[r[0]] = by_type.get(r[0], 0) + 1
    print(f"ANOMALY-SOURCES: OK（总行 {len(rows)} / 有源 {len(sourced)} / "
          f"兜底 {len(fallback)}）")
    print("  有源分布: " + "、".join(f"{k} {v}" for k, v in sorted(by_type.items())))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
