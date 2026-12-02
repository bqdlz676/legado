#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 人物数据治理审计（只读，不写盘，不联网）。

为什么:
  规格要求 CBDB 8.9 万条先打 confidence / 做同名消歧 / 人工校对
  （docs/落文-规格切片/切片-03-设计token与四层框架.md:201、
    落文-原文-05-缺项清单.md:20）；在动手加固前必须先把缺口量清楚，
  所有结论都要能回源到具体行号。
适用:
  每轮人物数据资产变更后重跑；纯 Python 标准库，本机直接 `python3 data_scripts/audit-people.py`。
  只读原表，禁止改写任何 assets 文件。

审计项:
  1. 字段完整率（生/卒/朝代/身份/别名/source/confidence 各自缺失条数）
  2. 同名组规模分布（2 人 / 3 人 / ≥4 人 各组数 + 前 20 大组名单）
  3. confidence 取值分布（空 / 低 / 中 / 高，非法值单列）
  4. 生卒矛盾（生 > 卒、生卒差 > 120 年、生卒为 0 或负数、非数字）
  5. 别名重复挂到多人（同一别名指向 ≥2 人；主表与 person_alias 分计）
  6. person_l1.txt 与主表对齐率（按本名匹配且生卒一致；另与 person_core 交叉核对）
"""

from __future__ import annotations

from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"

MAIN = ASSETS / "person.txt"          # 主表（CBDB 兜底索引）
L1 = ASSETS / "person_l1.txt"         # L1 草稿（83 行手录）
ALIAS = ASSETS / "person_alias.txt"   # 别名表
DUP = ASSETS / "person_dup.txt"        # 既有同名分组
TERMS = ASSETS / "person_terms.txt"    # 抽取兜底词表
CORE = ASSETS / "person_core.txt"      # L1 核心档案（含 source/confidence）

# 主表实际列位（已核对现场：发行缓存只有 6 列，build_people.py 契约声明 8 列）。
# 为什么单列: source/confidence 在缓存里没落列，审计按「全表缺失」计入，不臆造列。
COL_NAME, COL_ALIAS, COL_BIRTH, COL_DEATH, COL_DYNASTY, COL_IDENTITY = range(6)


def _read(path: Path) -> list[str]:
    """读纯文本；文件缺失时返回空表并在报告中标注，不崩（规格: 边界必须有迂回）。"""
    if not path.exists():
        return []
    return path.read_text(encoding="utf-8").splitlines()


def _rows(path: Path) -> list[list[str]]:
    """拆行拆列；跳注释行与空行。返回 [fields] 列表，保留原始空串。"""
    out: list[list[str]] = []
    for ln in _read(path):
        if not ln.strip() or ln.lstrip().startswith("#"):
            continue
        out.append(ln.split("\t"))
    return out


def _year(value: str):
    """年份解析: 返回 int / None(空) / 'INVALID'(非数字)。

    为什么单独标 INVALID: 规格要求「生卒为 0 或负数异常」之外，
    畸形字符串（汉字年号、乱码）不能被静默吞掉，必须单列可回源。
    """
    s = (value or "").strip()
    if not s:
        return None
    try:
        return int(s)
    except ValueError:
        return "INVALID"


def _conf_bucket(raw: str) -> str:
    """confidence 归一: 实际值域 high/medium/low；空与非法给明确兜底桶。"""
    s = (raw or "").strip().lower()
    if not s:
        return "空"
    if s == "high":
        return "高"
    if s == "medium":
        return "中"
    if s == "low":
        return "低"
    return "非法"


def main() -> int:
    main_rows = _rows(MAIN)
    l1_rows = _rows(L1)
    alias_rows = _rows(ALIAS)
    dup_rows = _rows(DUP)
    terms_rows = _rows(TERMS)
    core_rows = _rows(CORE)

    n = len(main_rows)
    print("══ 落文 · 人物数据治理审计（只读） ══")
    print(f"主表 person.txt 行数: {n}")
    print(f"配套表: l1={len(l1_rows)} alias={len(alias_rows)} dup={len(dup_rows)} "
          f"terms={len(terms_rows)} core={len(core_rows)}")

    # ── 1. 字段完整率 ──────────────────────────────────────────────────────
    # 为什么按列缺: 主表契约 8 列而发行缓存 6 列；source/confidence 列位不存在，
    # 缺失条数等于全表行数，这是要在报告里点名的契约漂移。
    missing = {"名": 0, "别名": 0, "生": 0, "卒": 0, "朝代": 0, "身份": 0,
               "source": 0, "confidence": 0}

    def cell(r: list[str], i: int) -> str:
        return r[i].strip() if i < len(r) else ""

    for r in main_rows:
        if not cell(r, COL_NAME):
            missing["名"] += 1
        if not cell(r, COL_ALIAS):
            missing["别名"] += 1
        if not cell(r, COL_BIRTH):
            missing["生"] += 1
        if not cell(r, COL_DEATH):
            missing["卒"] += 1
        if not cell(r, COL_DYNASTY):
            missing["朝代"] += 1
        if not cell(r, COL_IDENTITY):
            missing["身份"] += 1
        # 列位 6/7 在发行缓存中整体缺失 → 全表计缺，不假设存在。
        missing["source"] += 1 if not cell(r, 6) else 0
        missing["confidence"] += 1 if not cell(r, 7) else 0

    print("\n── 1. 字段完整率（缺失条数 / 主表行数） ──")
    for k in ("生", "卒", "朝代", "身份", "别名", "source", "confidence"):
        miss = missing[k]
        pct = f"{miss / n * 100:.1f}%" if n else "0.0%"
        print(f"  {k}: 缺失 {miss}（{pct}）")

    # ── 2. 同名组规模分布 ─────────────────────────────────────────────────
    # 为什么按「名」裸名分组: 主表尚无消歧键，裸名重名正是规格点名的
    # 「多个张良、多个李广」盲区；组内成员行号供加固脚本回源。
    by_name: dict[str, list[int]] = defaultdict(list)
    for i, r in enumerate(main_rows):
        by_name[cell(r, COL_NAME)].append(i + 1)  # 行号从 1 起，便于回源

    groups2 = [v for v in by_name.values() if len(v) == 2]
    groups3 = [v for v in by_name.values() if len(v) == 3]
    groups4plus = [v for v in by_name.values() if len(v) >= 4]
    print("\n── 2. 同名组规模分布 ──")
    print(f"  裸名去重后: {len(by_name)} 个；形成同名组(≥2): {len(groups2) + len(groups3) + len(groups4plus)} 组")
    print(f"  2 人组: {len(groups2)} 组")
    print(f"  3 人组: {len(groups3)} 组")
    print(f"  ≥4 人组: {len(groups4plus)} 组")

    top20 = sorted(by_name.items(), key=lambda kv: (-len(kv[1]), kv[0]))[:20]
    print("  人数最多的前 20 组（名 / 人数 / 主表行号）:")
    for name, lines in top20:
        print(f"    {name}: {len(lines)} 人  行号 {lines[0]}"
              f"{'…' if len(lines) > 1 else ''}")

    # ── 3. confidence 取值分布 ─────────────────────────────────────────────
    # 为什么主表 + core 合并看: 主表无 confidence 列（全空），core 是唯一
    # 已打等级的表；分布同时反映「未标面」与「已标面」。
    conf_counter: dict[str, int] = defaultdict(int)
    for r in main_rows:
        conf_counter[_conf_bucket(cell(r, 7))] += 1
    for r in core_rows:
        conf_counter[_conf_bucket(r[9] if len(r) > 9 else "")] += 1
    print("\n── 3. confidence 取值分布（主表 + person_core 合计） ──")
    for bucket in ("空", "低", "中", "高", "非法"):
        print(f"  {bucket}: {conf_counter.get(bucket, 0)}")

    # ── 4. 生卒矛盾 ────────────────────────────────────────────────────────
    # 规则（唯一口径，加固脚本沿用）:
    #   birth > death          → 时间倒挂
    #   death - birth > 120    → 寿命超长，疑年份错位
    #   birth/death == 0       → 零值异常（年份没有 0 年，公元纪年从 1 起）
    #   birth/death < 0        → 负数单列: 多为公元前纪年，需人工核对负号约定
    #   非数字                  → 畸形值，单列
    c_inverted = 0
    c_span = 0
    c_zero = 0
    c_negative = 0
    c_invalid = 0
    invalid_samples: list[str] = []
    for i, r in enumerate(main_rows):
        b = _year(cell(r, COL_BIRTH))
        d = _year(cell(r, COL_DEATH))
        if b == "INVALID" or d == "INVALID":
            c_invalid += 1
            if len(invalid_samples) < 10:
                invalid_samples.append(f"{cell(r, COL_NAME)}@L{i + 1}")
            continue
        if (b is not None and b == 0) or (d is not None and d == 0):
            c_zero += 1
        if (b is not None and b < 0) or (d is not None and d < 0):
            c_negative += 1
        if b is not None and d is not None:
            if b > d:
                c_inverted += 1
            if d - b > 120:
                c_span += 1
    print("\n── 4. 生卒矛盾 ──")
    print(f"  生 > 卒（倒挂）: {c_inverted}")
    print(f"  生卒差 > 120 年: {c_span}")
    print(f"  年份为 0: {c_zero}")
    print(f"  年份为负（疑公元前，需复核）: {c_negative}")
    print(f"  非数字畸形值: {c_invalid}")
    if invalid_samples:
        print(f"  畸形样例: {', '.join(invalid_samples)}")

    # ── 5. 别名重复挂多人 ──────────────────────────────────────────────────
    # 主表别名以「、」分隔；同一别名解析到 ≥2 个不同本名即记一次复用。
    alias_to_names: dict[str, set[str]] = defaultdict(set)
    for r in main_rows:
        name = cell(r, COL_NAME)
        for a in cell(r, COL_ALIAS).split("、"):
            a = a.strip()
            if a:
                alias_to_names[a].add(name)
    main_multi = {a: ns for a, ns in alias_to_names.items() if len(ns) >= 2}

    # 既有 person_alias.txt: 别名 → 归属列，同一名义指向多条即复用。
    alias_file_map: dict[str, set[str]] = defaultdict(set)
    for r in alias_rows:
        if len(r) >= 2:
            alias_file_map[r[0].strip()].add(r[1].strip())
    file_multi = {a: v for a, v in alias_file_map.items() if len(v) >= 2}
    print("\n── 5. 别名重复挂多人 ──")
    print(f"  主表别名条目: {len(alias_to_names)}；指向 ≥2 人的别名: {len(main_multi)}")
    if main_multi:
        sample = sorted(main_multi.items(), key=lambda kv: (-len(kv[1]), kv[0]))[:10]
        print("  样例: " + "; ".join(f"{a}→{len(ns)}人" for a, ns in sample))
    print(f"  person_alias.txt 条目: {len(alias_file_map)}；复用 ≥2 条的别名: {len(file_multi)}")

    # ── 6. L1 对齐率 ─────────────────────────────────────────────────────
    # 对齐口径: 本名完全相等；生卒一致要求两侧生、卒分别相等（空对空也算一致）。
    # 主表未命中的，再与 person_core 交叉（core 是 L1 的落地档案）。
    main_by_name = {cell(r, COL_NAME): r for r in main_rows}
    core_by_name = {r[1].strip(): r for r in core_rows if len(r) > 1}

    l1_hit_main = 0
    l1_year_ok_main = 0
    l1_year_diff_main: list[str] = []
    l1_miss_main: list[str] = []
    l1_hit_core = 0
    l1_year_ok_core = 0

    for r in l1_rows:
        name = r[0].strip()
        l1_b = r[4].strip() if len(r) > 4 else ""
        l1_d = r[5].strip() if len(r) > 5 else ""
        m = main_by_name.get(name)
        if m is not None:
            l1_hit_main += 1
            mb = cell(m, COL_BIRTH)
            md = cell(m, COL_DEATH)
            if mb == l1_b and md == l1_d:
                l1_year_ok_main += 1
            else:
                l1_year_diff_main.append(name)
        else:
            l1_miss_main.append(name)
        c = core_by_name.get(name)
        if c is not None:
            l1_hit_core += 1
            cb = c[3].strip() if len(c) > 3 else ""
            cd = c[4].strip() if len(c) > 4 else ""
            if cb == l1_b and cd == l1_d:
                l1_year_ok_core += 1

    print("\n── 6. L1 对齐率 ──")
    print(f"  person_l1.txt 条目: {len(l1_rows)}（规格目标 200 人，见切片-03:202）")
    print(f"  命中主表 person.txt: {l1_hit_main}/{len(l1_rows)}；生卒一致: {l1_year_ok_main}")
    if l1_year_diff_main:
        print(f"  生卒不一致样例: {', '.join(l1_year_diff_main[:10])}")
    print(f"  主表未命中: {len(l1_miss_main)}")
    print(f"  交叉核对 person_core.txt: 命中 {l1_hit_core}/{len(l1_rows)}；"
          f"生卒一致 {l1_year_ok_core}")

    # ── 末行摘要（加固脚本与报告直接取这一行原文） ──────────────────────────
    summary = (
        f"PEOPLE-AUDIT: OK（main={n} 同名组={len(groups2) + len(groups3) + len(groups4plus)} "
        f"2人={len(groups2)} 3人={len(groups3)} 4人+={len(groups4plus)} "
        f"倒挂={c_inverted} 超长={c_span} 零值={c_zero} 负数={c_negative} 畸形={c_invalid} "
        f"别名复用={len(main_multi)} L1命中主表={l1_hit_main}/{len(l1_rows)} "
        f"L1命中core={l1_hit_core}/{len(l1_rows)}）"
    )
    print("\n" + summary)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
