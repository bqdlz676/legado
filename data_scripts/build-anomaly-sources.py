#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 异象史源表生成器（裁决令 §三：C-20 豁免采纳并存）。

口径:
  - 内置 REGISTRY 18 条有源（日食 8 / 彗孛 3 / 星陨 3 / 月食 2 / 客星 1 / 景星 1），
    逐字回源 core/anomaly/AnomalySourceIndex.kt 内置常量；
  - 补源 12 条（荧惑守心 / 五星连珠 / 太白昼见 / 天狗 各 3 条），四字段可溯，
    回源《异象史源表-补源可行性实证-20261206.md》；
  - 正史扩充 36 条（2026-12-07 从 books 正史/编年志书回源，行号锚点可复核；含景星 3 条）；
  - 兜底 4 条（sourceResolved=false），四字段留空；对应类型已有有源回源行，
    本行为内核内置兜底描述占位，理由按 2026-12-07 现状更正，不再表述为「仓内 0 命中」。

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
     "十二年春荧惑守心【李竒曰心为天王也】四月宫车晏驾"),
    ("MARS_RETROGRADE_COR", "前汉书", "卷二十六（天文/五行志）", 3202,
     "二年春荧惑守心二月乙丑丞相翟方进欲塞灾异自杀三月丙戌宫车晏驾"),
    ("MARS_RETROGRADE_COR", "明史", "列传第一百四十六", 19769,
     "十一年五月，荧惑守心，下诏修省，有“哀恳上帝”语。"),
    # 五星连珠 3
    ("FIVE_PLANETS_ALIGN", "前汉书", "高帝纪第一上", 638,
     "五星聚于东井"),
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
     "大名路大名县有星如火，自东南流，尾如曳篲，坠入于地，化为石，青黑光莹，状如狗头，其断处类新割者。有司以进，太史验视云“天狗也”，命藏于库。"),
]

# ── 正史扩充 33 条（2026-12-07 回源 books 正史/编年志书，行号锚点逐条复核） ──────
EXPANSION_SOURCED: list[tuple[str, str, str, int, str]] = [
    # 荧惑守心 6
    ("MARS_RETROGRADE_COR", "史记", "卷六 秦始皇本纪第六", 540,
     "三十六年，荧惑守心。有坠星下东郡，至地为石，黔首或刻其石曰“始皇帝死而地分”。"),
    ("MARS_RETROGRADE_COR", "史记", "卷三十八 宋微子世家第八", 2178,
     "三十七年，楚惠王灭陈。荧惑守心。心，宋之分野也。景公忧之。司星子韦曰：“可移於相。”"),
    ("MARS_RETROGRADE_COR", "晋书", "志第三", 848,
     "太康八年三月，荧惑守心。占曰：“王者恶之。”太熙元年四月乙酉，帝崩。"),
    ("MARS_RETROGRADE_COR", "隋书", "志第十六 天文下", 2196,
     "三年正月壬午，荧惑守心。占曰：“王者恶之。”乙酉，太白昼见。"),
    ("MARS_RETROGRADE_COR", "新唐书", "志第二十三 天文三", 2457,
     "天宝十三载五月，荧惑守心五旬余。占曰：“主去其宫。”"),
    ("MARS_RETROGRADE_COR", "资治通鉴", "汉纪二十五", 2786,
     "二月，壬子，丞相方进薨。时荧惑守心，丞相府议曹平陵李寻奏记方进"),
    # 五星聚 4
    ("FIVE_PLANETS_ALIGN", "史记", "卷二十七 天官书第五", 1454,
     "汉之兴，五星聚于东井。"),
    ("FIVE_PLANETS_ALIGN", "新唐书", "志第二十三 天文三", 2491,
     "天宝九载八月，五星聚于尾、箕，荧惑先至而又先去。"),
    ("FIVE_PLANETS_ALIGN", "宋史", "本纪第三十五", 5253,
     "八月乙亥朔，日、月、五星聚于轸。"),
    ("FIVE_PLANETS_ALIGN", "明史", "志第二天文二", 1019,
     "天启四年七月丙寅，五星聚于张。"),
    # 太白昼见 5
    ("VENUS_DAYLIGHT", "后汉书", "志第十一 天文中", 9633,
     "五年六月辛丑，太白昼见，经天。"),
    ("VENUS_DAYLIGHT", "晋书", "志第三", 850,
     "永康元年三月，中台星坼，太白昼见。"),
    ("VENUS_DAYLIGHT", "隋书", "志第十六 天文下", 2260,
     "高祖文皇帝开皇元年三月甲申，太白昼见。"),
    ("VENUS_DAYLIGHT", "新唐书", "志第二十三 天文三", 2432,
     "武德元年五月庚午，太白昼见。"),
    ("VENUS_DAYLIGHT", "金史", "志第一", 1543,
     "正隆二年正月庚辰，太白昼见，凡六十七日伏。"),
    # 彗孛 6
    ("COMET_BEIDOU", "魏书", "志第三 天象一之三", 7166,
     "十年十月辛巳，彗星见于太微。占曰“兵丧并兴，国乱易政，臣贼主”。"),
    ("COMET_BEIDOU", "后汉书", "卷一上 光武帝纪第一上", 141,
     "十一月，有星孛于张。"),
    ("COMET_BEIDOU", "后汉书", "卷一下 光武帝纪第一下", 424,
     "丁未，有星孛于昴。"),
    ("COMET_BEIDOU", "晋书", "帝纪第二", 173,
     "二年春正月，有彗星见于吴楚之分，西北竟天。"),
    ("COMET_BEIDOU", "魏书", "帝纪第十二 孝静纪", 2433,
     "三年，彗星出天津，入太微，经北斗，络紫微，犯天棓，八十余日，至汉而灭。"),
    ("COMET_BEIDOU", "辽史", "本纪第四", 824,
     "九月壬申，有星孛于晋分。"),
    # 客星 2
    ("GUEST_STAR", "前汉书", "卷二十六（天文/五行志）", 3180,
     "元光元年六月客星见于房"),
    ("GUEST_STAR", "后汉书", "志第十一 天文中", 9593,
     "四年八月辛酉，客星出梗河，西北指贯索，七十日去。"),
    # 星陨 3
    ("STAR_FALL", "晋书", "帝纪第七", 309,
     "九年春正月，陨石于凉州二。"),
    ("STAR_FALL", "晋书", "志第三", 907,
     "武帝泰始四年七月，星陨如雨，皆西流。"),
    ("STAR_FALL", "隋书", "志第十六 天文下", 2264,
     "十九年十二月乙未，星陨于渤海。"),
    # 天狗 2
    ("SKY_DOG", "新唐书", "志第二十二 天文二", 2395,
     "贞观二年，天狗陨于夏州城中。"),
    ("SKY_DOG", "明史", "志第三 天文三", 1116,
     "崇祯九年冬，天狗见豫分。"),
    # 日食 3
    ("SOLAR_ECLIPSE", "新五代史", "周本纪第十二", 1936,
     "同光元年十月辛未朔，日有食之。"),
    ("SOLAR_ECLIPSE", "宋史", "本纪第十二", 2209,
     "六月壬子朔，日有食之。乙丑，太白昼见。"),
    ("SOLAR_ECLIPSE", "元史", "卷三十三 本纪第三十三", 2008,
     "秋七月丙辰朔，日有食之。"),
    # 月食 2
    ("LUNAR_ECLIPSE", "金史", "志第一", 1538,
     "熙宗天会十三年十一月乙酉，月食，命有司用币以救，著为命。"),
    ("LUNAR_ECLIPSE", "隋书", "志第十六 天文下", 2187,
     "六年三月丙午，岁星入南斗。庚申，月食。"),
    # 景星 3
    ("AUSPICIOUS_STAR", "三国志", "蜀志卷三（后主传）", 1859,
     "史官言景星见"),
    ("AUSPICIOUS_STAR", "宋史", "天文志（景星）", 9751,
     "开宝四年八月癸卯，景星见。"),
    ("AUSPICIOUS_STAR", "明史", "本纪第九 宣宗", 371,
     "戊午，景星见。礼官请表贺，皆不许。"),
]

# ── 兜底 4 条（sourceResolved=false，理由逐字回源内置常量） ───────────────────
FALLBACKS: list[tuple[str, str]] = [
    ("MARS_RETROGRADE_COR",
     "该类型已有多条正史有源回源行（见本表同 anomalyId 条目）；本行为内核内置兜底"
     "描述占位，供外部锚点缺失时降级展示，非仓内无「荧惑守心」天象事件。"),
    ("FIVE_PLANETS_ALIGN",
     "该类型已有多条正史有源回源行（见本表同 anomalyId 条目）；本行为内核内置兜底"
     "描述占位，供外部锚点缺失时降级展示，非仓内无「五星聚 / 五星连珠」天象事件。"),
    ("VENUS_DAYLIGHT",
     "该类型已有多条正史有源回源行（见本表同 anomalyId 条目）；本行为内核内置兜底"
     "描述占位，供外部锚点缺失时降级展示，非仓内无「太白昼见」天象事件。"),
    ("SKY_DOG",
     "该类型已有多条正史有源回源行（见本表同 anomalyId 条目）；本行为内核内置兜底"
     "描述占位，供外部锚点缺失时降级展示，非仓内无天狗坠陨 / 妖星事件。"),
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
    for anomaly, book, section, line, quote in EXPANSION_SOURCED:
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
