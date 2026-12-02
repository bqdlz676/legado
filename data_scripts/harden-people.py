#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 人物数据治理加固（只生成治理产物，不改原表，不联网，幂等）。

为什么:
  审计脚本先量缺口；本脚本把审计结论落成可复现的 TSV 产物，供
  ContextAnchorResolver（消歧候选）、人物卡（等级与回源）、关系网（成员回链）接线。
  原表 person.txt / person_l1.txt 等一律只读，产物为新增文件，不与既有 person_* 冲突。

适用:
  `python3 data_scripts/harden-people.py`        生成/刷新三份治理产物
  `python3 data_scripts/harden-people.py --check` 仅比对产物与重算结果，字节一致则退出 0

产物（均在 app/src/main/assets/，文件名带 person_ 前缀）:
  person_confidence.tsv   逐人 confidence 归一 + 证据说明 + source 回源
  person_dup_groups.tsv    同名消歧候选组（冲突时只列候选，不硬合并）
  person_conflicts.tsv    生卒矛盾 + 别名复用清单，逐条可回源

幂等保证:
  字段固定列序；行按确定键排序；无时间戳、无随机序；同一输入两次跑出字节一致。
"""

from __future__ import annotations

import hashlib
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"

MAIN = ASSETS / "person.txt"
L1 = ASSETS / "person_l1.txt"
CORE = ASSETS / "person_core.txt"

# 产物文件名（新增域；既有 person.txt/person_l1.txt/person_alias.txt/person_dup.txt/
# person_terms.txt/person_core.txt 一律不覆盖）。
OUT_CONF = ASSETS / "person_confidence.tsv"
OUT_DUP = ASSETS / "person_dup_groups.tsv"
OUT_CONFLICT = ASSETS / "person_conflicts.tsv"

# 主表列位（同 audit-people.py，现场核对为 6 列；source/confidence 列位缺失）。
COL_NAME, COL_ALIAS, COL_BIRTH, COL_DEATH, COL_DYNASTY, COL_IDENTITY = range(6)


# ── 基础读取（只读） ────────────────────────────────────────────────────────

def _read_rows(path: Path) -> list[list[str]]:
    """读表拆列；跳注释行/空行。文件缺失返回空表并继续，不崩（边界迂回）。"""
    if not path.exists():
        return []
    out: list[list[str]] = []
    for ln in path.read_text(encoding="utf-8").splitlines():
        if not ln.strip() or ln.lstrip().startswith("#"):
            continue
        out.append(ln.split("\t"))
    return out


def _cell(r: list[str], i: int) -> str:
    return r[i].strip() if i < len(r) else ""


def _year(value: str):
    """年份 → int / None(空) / 'INVALID'(非数字)。口径与审计脚本完全一致。"""
    s = (value or "").strip()
    if not s:
        return None
    try:
        return int(s)
    except ValueError:
        return "INVALID"


# ── confidence 归一规则（唯一口径，禁止第二套） ─────────────────────────────
# 1. 主表是 CBDB 兜底索引、单源无双源交叉，因此本规则不给 high；
#    high 只留在 person_core.txt 已手校/王公纪年行，本脚本不提升等级。
# 2. 硬矛盾（倒挂/超长/零值/畸形）→ low，reason 注明矛盾类型。
# 3. 其余按证据点: 生/卒/朝代/身份 各 1 点；≥3 点 medium，1~2 点 low，0 点 low。
# 4. 原始 confidence 空值或非法值一律按上述证据兜底，不保留空等级。

def classify(r: list[str]) -> tuple[str, str, str]:
    birth_s, death_s = _cell(r, COL_BIRTH), _cell(r, COL_DEATH)
    dynasty, identity = _cell(r, COL_DYNASTY), _cell(r, COL_IDENTITY)
    b, d = _year(birth_s), _year(death_s)

    conflict: list[str] = []
    if b == "INVALID" or d == "INVALID":
        conflict.append("畸形年份")
    else:
        if b is not None and d is not None:
            if b > d:
                conflict.append("生>卒倒挂")
            if d - b > 120:
                conflict.append("生卒差>120")
        if (b is not None and b == 0) or (d is not None and d == 0):
            conflict.append("年份为0")

    evidence = sum([bool(birth_s), bool(death_s), bool(dynasty), bool(identity)])

    if conflict:
        return "low", "生卒矛盾:" + "/".join(conflict), f"证据{evidence}/4"

    if evidence >= 3:
        return "medium", f"证据{evidence}/4（生/卒/朝代/身份齐备）", "CBDB单源兜底"
    return "low", f"证据{evidence}/4（字段不足，待补）", "CBDB单源兜底"


# ── 产物 1: person_confidence.tsv ──────────────────────────────────────────

def build_confidence(main_rows: list[list[str]]) -> list[str]:
    # 为什么不复制 alias/生卒/朝代/身份: 这些展示字段在 person.txt 已有权威副本，
    # TSV 再存一份既占包体又会双源漂移；本表只存「等级 + 理由 + 回源」，
    # 接线时按 person_ref 回 person.txt 取展示字段。
    header = ["# person_ref", "name", "confidence", "reason", "source_ref"]
    lines: list[list[str]] = [header]
    for idx, r in enumerate(main_rows):
        line_no = idx + 1
        ref = f"person.txt#L{line_no}"
        level, reason, basis = classify(r)
        lines.append([
            f"CBDB:L{line_no}",
            _cell(r, COL_NAME),
            level,
            reason,
            f"{ref}｜{basis}",
        ])
    # 排序键: 名称 → 行号；保证重跑顺序稳定。
    body = sorted(lines[1:], key=lambda x: (x[1], x[0]))
    return ["\t".join(header)] + ["\t".join(x) for x in body]


# ── 产物 2: person_dup_groups.tsv ───────────────────────────────────────────

def build_dup_groups(main_rows: list[list[str]]) -> list[str]:
    header = ["# group_id", "name", "member_count", "key_conflict",
              "dynasty_set", "birth_set", "death_set", "identity_set",
              "member_refs", "resolution_note"]
    by_name: dict[str, list[tuple[int, list[str]]]] = {}
    for idx, r in enumerate(main_rows):
        by_name.setdefault(_cell(r, COL_NAME), []).append((idx + 1, r))

    groups: list[list[str]] = []
    seq = 1
    for name in sorted(by_name):
        members = by_name[name]
        if len(members) < 2:
            continue
        keys = {(
            _cell(r, COL_DYNASTY),
            _cell(r, COL_BIRTH),
            _cell(r, COL_DEATH),
            _cell(r, COL_IDENTITY),
        ) for _, r in members}
        conflict = len(keys) > 1
        dynasty_set = sorted({_cell(r, COL_DYNASTY) or "·" for _, r in members})
        birth_set = sorted({_cell(r, COL_BIRTH) or "·" for _, r in members})
        death_set = sorted({_cell(r, COL_DEATH) or "·" for _, r in members})
        identity_set = sorted({_cell(r, COL_IDENTITY) or "·" for _, r in members})
        refs = ";".join(f"person.txt#L{ln}" for ln, _ in members)
        if conflict:
            note = "同名不同键: 输出候选组，不硬合并；锚点年+朝代+身份消歧"
        else:
            note = "同名同键: 仍为未区分候选，待人工校对"
        groups.append([
            f"g{seq:05d}", name, str(len(members)), "1" if conflict else "0",
            "/".join(dynasty_set), "/".join(birth_set), "/".join(death_set),
            "/".join(identity_set), refs, note,
        ])
        seq += 1

    groups.sort(key=lambda x: (x[1], x[0]))
    return ["\t".join(header)] + ["\t".join(x) for x in groups]


# ── 产物 3: person_conflicts.tsv ────────────────────────────────────────────

def build_conflicts(main_rows: list[list[str]]) -> list[str]:
    header = ["# kind", "subject", "detail", "member_names", "source_ref"]
    rows: list[list[str]] = []

    # 3.1 生卒矛盾逐条回源。
    for idx, r in enumerate(main_rows):
        line_no = idx + 1
        ref = f"person.txt#L{line_no}"
        name = _cell(r, COL_NAME)
        b, d = _year(_cell(r, COL_BIRTH)), _year(_cell(r, COL_DEATH))
        if b == "INVALID" or d == "INVALID":
            rows.append(["畸形年份", name, f"生={_cell(r, COL_BIRTH)} 卒={_cell(r, COL_DEATH)}", "", ref])
            continue
        if b is not None and d is not None:
            if b > d:
                rows.append(["倒挂", name, f"生 {b} > 卒 {d}", "", ref])
            if d - b > 120:
                rows.append(["超长", name, f"寿命 {d - b} 年", "", ref])
        if (b is not None and b == 0) or (d is not None and d == 0):
            rows.append(["零值", name, f"生={_cell(r, COL_BIRTH)} 卒={_cell(r, COL_DEATH)}", "", ref])
        if (b is not None and b < 0) or (d is not None and d < 0):
            rows.append(["负数待核", name, f"生={_cell(r, COL_BIRTH)} 卒={_cell(r, COL_DEATH)}（疑公元前纪年）", "", ref])

    # 3.2 别名复用: 同一别名指向 ≥2 人；成员名与回源一并落表。
    alias_to: dict[str, list[tuple[str, str]]] = {}
    for idx, r in enumerate(main_rows):
        ref = f"person.txt#L{idx + 1}"
        person = _cell(r, COL_NAME)
        for a in _cell(r, COL_ALIAS).split("、"):
            a = a.strip()
            if a:
                alias_to.setdefault(a, []).append((person, ref))
    for alias, hits in sorted(alias_to.items()):
        names = sorted({p for p, _ in hits})
        if len(names) < 2:
            continue
        refs = ";".join(sorted({ref for _, ref in hits}))
        rows.append(["别名复用", alias, f"指向 {len(names)} 人", "/".join(names), refs])

    kind_order = {"倒挂": 0, "超长": 1, "零值": 2, "负数待核": 3, "畸形年份": 4, "别名复用": 5}
    rows.sort(key=lambda x: (kind_order.get(x[0], 99), x[1], x[4]))
    return ["\t".join(header)] + ["\t".join(x) for x in rows]


# ── 写盘 / 校验 ────────────────────────────────────────────────────────────

def _render(products: dict[Path, list[str]]) -> dict[Path, bytes]:
    return {p: ("\n".join(lines) + "\n").encode("utf-8") for p, lines in products.items()}


def main() -> int:
    main_rows = _read_rows(MAIN)
    # 读 core/l1 仅为核对覆盖范围；产物行回源以主表为主。
    if not MAIN.exists():
        print(f"[harden] 主表缺失: {MAIN}，未生成产物")
        return 1

    products = {
        OUT_CONF: build_confidence(main_rows),
        OUT_DUP: build_dup_groups(main_rows),
        OUT_CONFLICT: build_conflicts(main_rows),
    }
    rendered = _render(products)

    check_only = "--check" in sys.argv
    if check_only:
        for path, data in rendered.items():
            if not path.exists():
                print(f"[harden] 产物缺失: {path.name}")
                return 1
            current = path.read_bytes()
            if current != data:
                print(f"[harden] 产物漂移: {path.name} "
                      f"(sha {hashlib.sha1(current).hexdigest()[:8]} vs "
                      f"{hashlib.sha1(data).hexdigest()[:8]})")
                return 1
        print("[harden] --check 三份产物字节一致（幂等）")
        return 0

    for path, data in rendered.items():
        path.write_bytes(data)
    print(f"[harden] 已生成: {OUT_CONF.name}（{len(products[OUT_CONF]) - 1} 行）")
    print(f"[harden] 已生成: {OUT_DUP.name}（{len(products[OUT_DUP]) - 1} 组）")
    print(f"[harden] 已生成: {OUT_CONFLICT.name}（{len(products[OUT_CONFLICT]) - 1} 条）")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
