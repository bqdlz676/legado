#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""度量衡换算表生成器（幂等、纯标准库、不联网、不编译）。

产物：``app/src/main/assets/entity/measure.tsv``
列：name  kind  dynasty  value_in_base  base_unit  note  confidence

口径（与契约登记一致）：
  - kind ∈ length / area / volume / weight / time；
  - base_unit：length→m、area→m²、volume→L、weight→g、time→s；
  - value_in_base 为该单位换算到基准单位的数值；衍生单位（寸/丈/步/里、斗/石、
    两/铢/钧/石、顷）一律由基准单位按古制进率推算，note 内写明进率与实测出处，
    verify-entity-measure.py 回读本表常量复算，数值可复核。
  - 置信度：high=有出土器物实测；medium=文献制度推定并参校传世器物；low=仅据
    后世制度回溯推定，待校。

为什么生成器内置常量而不是联网取数：仓库禁联网；换算依据全部来自公版文献与
出土器物实测的通行结论，出处写进 note 列可回源。重跑两次字节一致（确定性排序、
固定小数位）。

用法：
  python3 data_scripts/build-measure-table.py            # 写盘
  python3 data_scripts/build-measure-table.py --check     # 只校验不写盘
"""
from __future__ import annotations

import argparse
import csv
import io
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ENTITY_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "entity")
MEASURE_TSV = os.path.join(ENTITY_DIR, "measure.tsv")

HEADER = ["name", "kind", "dynasty", "value_in_base", "base_unit", "note", "confidence"]
KINDS = {"length", "area", "volume", "weight", "time", "currency"}
BASE_UNIT = {"length": "m", "area": "m²", "volume": "L", "weight": "g", "time": "s"}
CONFIDENCE = {"high", "medium", "low"}

# ─────────────────────────────────────────────────────────────────────────────
# 尺度基准：(朝代, 1 尺合 m, 实测/推定出处, 置信度, 1 步合几尺, 1 里合几尺)
# 周秦汉 1 步=6 尺、1 里=300 步=1800 尺；唐宋以后 1 步=5 尺、1 里=360 步=1800 尺。
# ─────────────────────────────────────────────────────────────────────────────
LENGTH_BASES: list[tuple] = [
    ("商", 0.1695, "殷墟出土骨尺实测长 16.95 cm（中国度量衡史·商代尺度）", "medium", 6, 1800),
    ("周（战国）", 0.2310, "洛阳出土战国周尺实测 23.1 cm；《考工记》筑尺相参", "high", 6, 1800),
    ("秦", 0.2310, "商鞅方升尺度折算；传世秦铜尺实测 23.1 cm", "high", 6, 1800),
    ("西汉", 0.2310, "满城汉墓错金银铁尺实测 23.1 cm", "high", 6, 1800),
    ("新莽", 0.2310, "新莽铜卡尺与嘉量折算，长 23.1 cm", "medium", 6, 1800),
    ("东汉", 0.2380, "出土东汉铜/骨尺实测 23.7–23.8 cm", "medium", 6, 1800),
    ("曹魏", 0.2412, "据《隋书·律历志》杜夔尺及传世魏晋尺推定", "medium", 6, 1800),
    ("西晋", 0.2420, "出土晋尺实测 24.2 cm", "medium", 6, 1800),
    ("南朝宋齐", 0.2470, "据《隋书·律历志》宋齐尺长度推定", "medium", 6, 1800),
    ("梁陈", 0.2360, "据《隋书·律历志》梁陈尺推定，待校", "low", 6, 1800),
    ("北魏", 0.2790, "据《隋书·律历志》后魏尺推定，待校", "low", 6, 1800),
    ("隋（开皇大尺）", 0.2951, "据《隋书·律历志》开皇官尺推定", "medium", 5, 1800),
    ("隋（大业小尺）", 0.2430, "据《隋书·律历志》大业表尺推定，待校", "low", 5, 1800),
    ("唐（大尺）", 0.2940, "敦煌出土唐木尺实测 29.4 cm（营造、土地用大尺）", "high", 5, 1800),
    ("唐（小尺）", 0.2466, "唐律黍尺（小尺），据文献推定，调钟律用", "medium", 5, 1800),
    ("五代", 0.2940, "承唐大尺，据传世五代尺推定", "low", 5, 1800),
    ("宋（三司布帛尺）", 0.3120, "北宋木尺实测约 31.2 cm；三司布帛尺规制", "medium", 5, 1800),
    ("元", 0.3070, "据传世元尺与《元典章》推定，待校", "low", 5, 1800),
    ("明（营造尺）", 0.3200, "明工部营造尺传世实测 32.0 cm", "high", 5, 1800),
    ("明（裁衣尺）", 0.3400, "明裁衣尺传世实测约 34.0 cm", "medium", 5, 1800),
    ("明（量地尺）", 0.3260, "明量地尺传世实测约 32.6 cm", "medium", 5, 1800),
    ("清（营造尺）", 0.3200, "清工部营造尺 32.0 cm（库平营造制）", "high", 5, 1800),
    ("清（裁衣尺）", 0.3550, "清裁衣尺传世实测约 35.5 cm，待校", "low", 5, 1800),
    ("民国市制", 0.333333, "1929 年《度量衡法》：1 市尺 = 1/3 m", "high", 5, 1500),
]

# ─────────────────────────────────────────────────────────────────────────────
# 面积基准：(朝代, 1 亩合 m², 出处, 置信度, 亩制方步数)
# 周制 1 亩=100 方步；秦以后 1 亩=240 方步；1 顷=100 亩。
# ─────────────────────────────────────────────────────────────────────────────
AREA_BASES: list[tuple] = [
    ("周", 192.10, "1 亩=100 方步；周步=6×0.231=1.386 m，100×1.386²", "medium"),
    ("秦汉", 461.04, "1 亩=240 方步；秦汉步=6×0.231=1.386 m，240×1.386²", "high"),
    ("新莽", 461.04, "1 亩=240 方步；步=6×0.231 m，240×1.386²", "medium"),
    ("东汉", 489.70, "1 亩=240 方步；步=6×0.238=1.428 m，240×1.428²", "medium"),
    ("魏晋", 502.60, "1 亩=240 方步；步=6×0.2412=1.4472 m，240×1.4472²", "low"),
    ("晋", 505.48, "1 亩=240 方步；步=6×0.242=1.452 m，240×1.452²", "medium"),
    ("唐", 518.62, "1 亩=240 方步；唐步=5×0.294=1.47 m，240×1.47²", "medium"),
    ("宋", 584.06, "1 亩=240 方步；宋步=5×0.312=1.56 m，240×1.56²", "medium"),
    ("明", 614.40, "1 亩=240 方步；明步=5×0.32=1.60 m，240×1.60²", "high"),
    ("清", 614.40, "1 亩=60 平方丈；清丈=10×0.32=3.2 m，60×3.2²", "high"),
    ("民国市制", 666.667, "1 市亩=60 平方丈=2000/3 m²（1929 年度量衡法）", "high"),
]

# ─────────────────────────────────────────────────────────────────────────────
# 容量基准：(朝代, 1 升合 L, 出处, 置信度, 斛制：几斗为一斛)
# 1 斗=10 升；1 石=10 斗；秦汉 1 斛=10 斗，宋以后 1 斛=5 斗（石与斛析置）。
# ─────────────────────────────────────────────────────────────────────────────
VOLUME_BASES: list[tuple] = [
    ("秦（商鞅方升）", 0.20215, "商鞅方升实测容量 202.15 mL（上海博物馆藏）", "high", 10),
    ("秦", 0.2000, "秦铜升实测约 200 mL，承商鞅量制", "medium", 10),
    ("西汉", 0.2000, "汉铜升实测约 200 mL；满城汉墓量器相参", "high", 10),
    ("新莽", 0.1987, "新莽铜嘉量折算 1 升=198.7 mL", "medium", 10),
    ("魏晋", 0.2000, "承汉量制，据传世魏晋量器推定", "low", 10),
    ("唐（大升）", 0.5940, "唐大斗 5.94 L 折算；大斗=10 大升", "medium", 10),
    ("唐（小升）", 0.1980, "唐小升（小斗制），据文献推定，待校", "low", 10),
    ("宋", 0.6600, "出土北宋量器与《宋史·律历志》推定 1 升约 660 mL", "medium", 5),
    ("元", 0.9500, "据传世元量与《元史·食货志》推定，待校", "low", 5),
    ("明", 1.0230, "明户部仓量折算 1 升约 1.023 L，参校传世明代铜斗", "medium", 5),
    ("清", 1.0355, "清仓斛折算 1 升=1.0355 L（库平营造制）", "high", 5),
    ("民国市制", 1.0000, "1 市升=1 L（1929 年度量衡法）", "high", 5),
]

# ─────────────────────────────────────────────────────────────────────────────
# 衡权基准：(朝代, 1 斤合 g, 出处, 置信度)
# 1 斤=16 两；1 两=24 铢；1 钧=30 斤；1 石=120 斤（衡石）。
# ─────────────────────────────────────────────────────────────────────────────
WEIGHT_BASES: list[tuple] = [
    ("周", 250.0, "先秦铜权重合 1 斤约 250 g，据出土周权推定", "medium"),
    ("秦", 250.0, "出土秦权实测 1 斤约 250 g（秦始皇诏铜权）", "high"),
    ("西汉", 250.0, "满城汉墓铜权实测 1 斤约 250 g", "high"),
    ("新莽", 245.0, "新莽铜权衡算 1 斤约 245 g", "medium"),
    ("魏晋", 222.0, "据传世魏晋权衡推定 1 斤约 222 g，待校", "low"),
    ("隋（大斤）", 668.0, "据《隋书·律历志》开皇大斤推定", "medium"),
    ("隋（小斤）", 222.0, "隋小斤（梁陈旧制），推定待校", "low"),
    ("唐", 596.8, "开元通宝钱法：1 两=37.3 g，1 斤=16 两=596.8 g", "high"),
    ("宋", 633.0, "出土宋权实测 1 斤约 633 g", "medium"),
    ("元", 610.0, "据传世元权与《元史·食货志》推定，待校", "low"),
    ("明", 596.8, "明承唐制，1 斤=16 两×37.3 g=596.8 g", "medium"),
    ("清（库平制）", 596.816, "库平 1 斤=16 库平两；库平两 37.301 g", "high"),
    ("民国市制", 500.0, "1 市斤=500 g；1 市两=31.25 g（1929 年度量衡法）", "high"),
]

# 清代特殊银衡（独立于斤制）：(名称, 朝代, 合 g, 出处, 置信度)
SPECIAL_WEIGHT: list[tuple] = [
    ("库平两", "清", 37.301, "户部库平：1 两=37.301 g（光绪《清会典事例》库平规制）", "high"),
    ("关平两", "清", 37.799, "海关关平：1 两=37.799 g（海关征收银两规制）", "high"),
    ("漕平两", "清", 36.900, "漕折银用漕平，1 两约 36.9 g，据江南漕务文献推定", "low"),
    ("广平两", "清", 35.800, "广东广平银衡量值，1 两约 35.8 g，待校", "low"),
]

# 时间基准：(名称, 朝代, 合 s, 出处, 置信度)
TIME_UNITS: list[tuple] = [
    ("时辰（十二辰之一）", "通行", 7200.0, "一日十二时辰，1 时辰=2 h=7200 s", "high"),
    ("子正", "通行", 7200.0, "子时合 23:00–01:00，1 时辰=7200 s", "medium"),
    ("一更", "通行", 7200.0, "一夜分五更，1 更=2 h=7200 s（汉以后夜漏制）", "medium"),
    ("二更", "通行", 7200.0, "同上，1 更=7200 s", "medium"),
    ("三更", "通行", 7200.0, "同上，1 更=7200 s", "medium"),
    ("四更", "通行", 7200.0, "同上，1 更=7200 s", "medium"),
    ("五更", "通行", 7200.0, "同上，1 更=7200 s", "medium"),
    ("点（一更五点）", "通行", 1440.0, "1 更分 5 点，1 点=24 min=1440 s", "medium"),
    ("刻（百刻制）", "汉–明", 864.0, "一日百刻，1 刻=86400/100=864 s", "medium"),
    ("刻（清九十六刻制）", "清", 900.0, "清初改一日 96 刻，1 刻=86400/96=900 s", "high"),
    ("漏刻（一日）", "通行", 86400.0, "一昼夜=24 h=86400 s", "high"),
]


def _fmt(v: float) -> str:
    """固定六位小数、去尾零，保证两次生成字节一致。"""
    s = f"{v:.6f}".rstrip("0").rstrip(".")
    return s if s else "0"


def build_rows() -> list[list[str]]:
    rows: list[list[str]] = []

    # 长度：寸 / 尺 / 丈 / 步 / 里
    for dynasty, chi, cite, conf, step_chis, li_chis in LENGTH_BASES:
        step = step_chis * chi
        li = li_chis * chi
        deriv = [
            ("寸", chi / 10, f"1 寸=1/10 尺；{cite}"),
            ("尺", chi, cite),
            ("丈", 10 * chi, f"1 丈=10 尺；{cite}"),
            ("步", step, f"1 步={step_chis} 尺；{cite}"),
            ("里", li, f"1 里={li_chis} 尺（1 步={step_chis} 尺）；{cite}"),
        ]
        for unit, val, note in deriv:
            rows.append([f"{unit}（{dynasty}）", "length", dynasty, _fmt(val),
                         BASE_UNIT["length"], note, conf])

    # 面积：亩 / 顷（1 顷=100 亩）
    for dynasty, mu, cite, conf in AREA_BASES:
        rows.append([f"亩（{dynasty}）", "area", dynasty, _fmt(mu),
                     BASE_UNIT["area"], cite, conf])
        rows.append([f"顷（{dynasty}）", "area", dynasty, _fmt(mu * 100),
                     BASE_UNIT["area"], f"1 顷=100 亩；{cite}", conf])

    # 容量：升 / 斗 / 斛 / 石
    for dynasty, sheng, cite, conf, hu_dou in VOLUME_BASES:
        dou = 10 * sheng
        hu = hu_dou * dou
        shi = 10 * dou
        rows.append([f"升（{dynasty}）", "volume", dynasty, _fmt(sheng),
                     BASE_UNIT["volume"], cite, conf])
        rows.append([f"斗（{dynasty}）", "volume", dynasty, _fmt(dou),
                     BASE_UNIT["volume"], f"1 斗=10 升；{cite}", conf])
        rows.append([f"斛（{dynasty}）", "volume", dynasty, _fmt(hu),
                     BASE_UNIT["volume"],
                     f"1 斛={hu_dou} 斗；{cite}", conf])
        rows.append([f"石（{dynasty}）", "volume", dynasty, _fmt(shi),
                     BASE_UNIT["volume"], f"1 石=10 斗；{cite}", conf])

    # 衡权：铢 / 两 / 斤 / 钧 / 石（衡石）
    for dynasty, jin, cite, conf in WEIGHT_BASES:
        liang = jin / 16
        zhu = liang / 24
        jun = 30 * jin
        dan = 120 * jin
        rows.append([f"铢（{dynasty}）", "weight", dynasty, _fmt(zhu),
                     BASE_UNIT["weight"], f"1 铢=1/24 两=1/384 斤；{cite}", conf])
        rows.append([f"两（{dynasty}）", "weight", dynasty, _fmt(liang),
                     BASE_UNIT["weight"], f"1 两=1/16 斤；{cite}", conf])
        rows.append([f"斤（{dynasty}）", "weight", dynasty, _fmt(jin),
                     BASE_UNIT["weight"], cite, conf])
        rows.append([f"钧（{dynasty}）", "weight", dynasty, _fmt(jun),
                     BASE_UNIT["weight"], f"1 钧=30 斤；{cite}", conf])
        rows.append([f"衡石（{dynasty}）", "weight", dynasty, _fmt(dan),
                     BASE_UNIT["weight"], f"1 石=120 斤（衡石）；{cite}", conf])

    for name, dynasty, val, cite, conf in SPECIAL_WEIGHT:
        rows.append([name, "weight", dynasty, _fmt(val), BASE_UNIT["weight"], cite, conf])

    # 时间
    for name, dynasty, val, cite, conf in TIME_UNITS:
        rows.append([name, "time", dynasty, _fmt(val), BASE_UNIT["time"], cite, conf])

    # 确定性排序：kind → dynasty → name，保证两次生成字节一致。
    rows.sort(key=lambda r: (r[1], r[2], r[0]))
    return rows


def render(rows: list[list[str]]) -> str:
    buf = io.StringIO()
    buf.write("# " + "\t".join(HEADER) + "\n")
    writer = csv.writer(buf, delimiter="\t", lineterminator="\n",
                         quoting=csv.QUOTE_MINIMAL)
    for r in rows:
        writer.writerow(r)
    return buf.getvalue()


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="度量衡换算表生成器（幂等）")
    ap.add_argument("--check", action="store_true", help="只校验不写盘")
    args = ap.parse_args(argv)

    rows = build_rows()
    text = render(rows)

    # 自检：枚举与基准单位合法、数值可解析。
    errs: list[str] = []
    for r in rows:
        name, kind, _dyn, val, base, _note, conf = r
        if kind not in KINDS:
            errs.append(f"kind 非法：{name} {kind}")
        if BASE_UNIT.get(kind) != base:
            errs.append(f"base_unit 不符：{name} {base}")
        if conf not in CONFIDENCE:
            errs.append(f"confidence 非法：{name} {conf}")
        try:
            float(val)
        except ValueError:
            errs.append(f"数值不可解析：{name} {val}")
    if errs:
        for e in errs[:20]:
            print("  ✗ " + e)
        print(f"MEASURE-BUILD: FAIL（{len(errs)} 处）")
        return 1

    if not args.check:
        os.makedirs(ENTITY_DIR, exist_ok=True)
        with open(MEASURE_TSV, "w", encoding="utf-8", newline="") as f:
            f.write(text)

    by_kind: dict[str, int] = {}
    for r in rows:
        by_kind[r[1]] = by_kind.get(r[1], 0) + 1
    print(f"MEASURE-BUILD: OK（{len(rows)} 条 | "
          + " ".join(f"{k}={v}" for k, v in sorted(by_kind.items())) + "）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
