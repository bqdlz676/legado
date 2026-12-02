#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · 年号纪年表 era.json 复现构建脚本（只读基线，离线优先，幂等）。

职责边界
--------
本脚本只回答一个问题：盘上 `app/src/main/assets/era.json` 能否由仓内已有基线
复现。它不联网、不跑编译命令、不做 git 写操作；默认（无参 / --check）只读不写。

基线（只读，不回写）
--------------------
`data_scripts/_cache/legacy/era.json`：冻结旧快照，携带基干四元组 n/d/a/b。
注意：该快照本身在仓内没有 origin 脚本；n/d/a/b 的最终出处是正史本纪 / 纪年表，
属外部回源项。本脚本不从 `princes.txt`（先秦王公世系，无年号）或 `books/`
（典籍正文，仅零星出现年号字样、无年表）推年号与年份——推不出，禁止编。

可推导字段规则（口径对齐 `fix-contract-batch1.py::DYNASTY_SOURCE`）
------------------------------------------------------------------
source      按朝代 d 查史源映射表；映射表外的朝代标「待考」，不编造书名。
confidence  年号跨 ≥2 个国别出现（重名异说并存）→ low；否则取朝代默认档。

用法
----
  python3 data_scripts/build-era.py --check    # 比对盘上产物，不写盘，按类报差异（默认）
  python3 data_scripts/build-era.py --update   # 按基线+规则重建并写盘 era.json

差异归类（--check 如实上报，不为过闸改产物）
------------------------------------------
FORMAT-DIFF     内容一致但字节序列化不同（空白 / 尾换行 / 键序 / 分隔符）。
CONTENT-MISSING 重建结果有、盘上产物缺（缺行或缺字段）。
EXTERNAL-EXTRA  盘上产物有、基线+规则推不出的内容（基线外条目 / 手工加工值 / 多余键）。
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
ASSET = REPO_ROOT / "app" / "src" / "main" / "assets" / "era.json"
LEGACY = REPO_ROOT / "data_scripts" / "_cache" / "legacy" / "era.json"

BASE_FIELDS = ("n", "d", "a", "b")
DERIVED_FIELDS = ("source", "confidence")
ALL_FIELDS = BASE_FIELDS + DERIVED_FIELDS

# 朝代 → (史源, 默认置信度)。为什么按朝代挂史源：契约 era 字段含国别，source 必须
# 与朝代号对得上；正史有专纪者 high，附传 / 外国传 / 北史互见者 medium。
# 与 fix-contract-batch1.py::DYNASTY_SOURCE 同口径，本表是其复现副本，便于本件独立成件。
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

CONFIDENCE_ENUM = ("high", "medium", "low")
SAMPLE_LIMIT = 5


def load_legacy_rows() -> list[dict]:
    """读冻结旧快照，校验基干四元组；快照缺失/损坏属基线缺陷，直接上报。"""
    if not LEGACY.exists():
        raise SystemExit("基线缺失：%s（n/d/a/b 在仓内无其他来源，需外部回源）" % LEGACY)
    doc = json.loads(LEGACY.read_text(encoding="utf-8"))
    if not isinstance(doc, list):
        raise SystemExit("基线格式非数组：%s" % LEGACY)
    rows: list[dict] = []
    for idx, row in enumerate(doc):
        for key in BASE_FIELDS:
            if key not in row or row[key] in (None, ""):
                raise SystemExit("基线第 %d 条缺字段 %s：%r" % (idx, key, row))
        rows.append({k: row[k] for k in BASE_FIELDS})
    return rows


def derive_rows(legacy: list[dict]) -> list[dict]:
    """由基线四元组 + 规则补 source/confidence；朝代未入映射者标待考，不编书名。"""
    name_dyn: dict[str, set[str]] = {}
    for row in legacy:
        name_dyn.setdefault(row["n"], set()).add(row["d"])
    # 跨朝代重名：同名出现在 ≥2 个国别 → 异说并存，压 low 待消歧。
    homonyms = {n for n, ds in name_dyn.items() if len(ds) >= 2}

    out: list[dict] = []
    for row in legacy:
        dynasty = row["d"]
        if dynasty in DYNASTY_SOURCE:
            source, default_conf = DYNASTY_SOURCE[dynasty]
            confidence = "low" if row["n"] in homonyms else default_conf
        else:
            # 映射表外：无源可推，显式标待考 + low，留待人工回源。
            source, confidence = "待考（朝代未入史源映射）", "low"
        out.append({
            "n": row["n"], "d": dynasty,
            "a": row["a"], "b": row["b"],
            "source": source, "confidence": confidence,
        })
    return out


def serialize(rows: list[dict]) -> str:
    """紧凑 JSON、无尾换行；键序 n,d,a,b,source,confidence，与现行产物一致。"""
    return json.dumps(rows, ensure_ascii=False, separators=(",", ":"))


def row_key(row: dict) -> tuple:
    return tuple(row[k] for k in BASE_FIELDS)


def check(rows: list[dict]) -> int:
    """逐字节 + 内容双层比对；差异按三类归类上报，不写盘。返回退出码。"""
    problems = {
        "FORMAT-DIFF": [],
        "CONTENT-MISSING": [],
        "EXTERNAL-EXTRA": [],
    }

    if not ASSET.exists():
        problems["CONTENT-MISSING"].append("盘上产物不存在：%s" % ASSET)
        return _report(problems, len(rows), 0)

    raw = ASSET.read_text(encoding="utf-8")
    try:
        asset = json.loads(raw)
    except json.JSONDecodeError as exc:
        problems["FORMAT-DIFF"].append("产物不可解析：%s" % exc)
        return _report(problems, len(rows), 0)
    if not isinstance(asset, list):
        problems["FORMAT-DIFF"].append("产物顶层非数组")
        return _report(problems, len(rows), len(asset) if isinstance(asset, list) else 0)

    recon_bytes = serialize(rows)
    if raw == recon_bytes:
        print("[check] 逐字节一致：%d 条，基线+规则可完整复现。" % len(rows))
        return 0

    recon_map = {row_key(r): r for r in rows}
    asset_map: dict[tuple, dict] = {}
    for row in asset:
        if all(k in row for k in BASE_FIELDS):
            asset_map[row_key(row)] = row
        else:
            problems["EXTERNAL-EXTRA"].append("基线外条目（基干四元组不全）：%r" % row)

    # 1) 重建有、产物缺 → CONTENT-MISSING
    for key, rec in recon_map.items():
        if key not in asset_map:
            problems["CONTENT-MISSING"].append("缺行：%r" % rec)

    # 2) 产物有、基线外 → EXTERNAL-EXTRA；共有行逐字段比对
    for key, arow in asset_map.items():
        if key not in recon_map:
            problems["EXTERNAL-EXTRA"].append("基线外条目：%r" % arow)
            continue
        rec = recon_map[key]
        extra_keys = sorted(set(arow) - set(rec))
        if extra_keys:
            problems["EXTERNAL-EXTRA"].append(
                "条目 %s 含多余键 %s" % (key, extra_keys))
        for field in DERIVED_FIELDS:
            aval, rval = arow.get(field), rec.get(field)
            if aval in (None, ""):
                problems["CONTENT-MISSING"].append(
                    "条目 %s 缺字段 %s" % (key, field))
            elif aval != rval:
                problems["EXTERNAL-EXTRA"].append(
                    "条目 %s 字段 %s 产物值 %r ≠ 规则推导 %r" % (key, field, aval, rval))

    # 3) 行集与字段值全同、仅字节不同 → FORMAT-DIFF
    if not problems["CONTENT-MISSING"] and not problems["EXTERNAL-EXTRA"]:
        problems["FORMAT-DIFF"].append(
            "内容一致，序列化与重建结果不同（空白/尾换行/键序/分隔符）。")

    return _report(problems, len(rows), len(asset))


def _report(problems: dict[str, list], recon_rows: int, asset_rows: int) -> int:
    total = sum(len(v) for v in problems.values())
    print("[check] 重建条目 %d；盘上条目 %d。" % (recon_rows, asset_rows))
    for label in ("FORMAT-DIFF", "CONTENT-MISSING", "EXTERNAL-EXTRA"):
        items = problems[label]
        print("[check] %s：%d 条" % (label, len(items)))
        for item in items[:SAMPLE_LIMIT]:
            print("        - %s" % item)
        if len(items) > SAMPLE_LIMIT:
            print("        - …余 %d 条略" % (len(items) - SAMPLE_LIMIT))
    if total == 0:
        print("[check] 无差异。")
        return 0
    print("[check] 结论：存在差异，未写盘；不为过闸改动产物。")
    return 1


def main() -> int:
    parser = argparse.ArgumentParser(description="era.json 复现构建（--check 默认只读）")
    group = parser.add_mutually_exclusive_group()
    group.add_argument("--check", action="store_true", help="只比对不写盘（默认）")
    group.add_argument("--update", action="store_true", help="重建并写盘 era.json")
    args = parser.parse_args()

    legacy = load_legacy_rows()
    rows = derive_rows(legacy)

    if args.update:
        ASSET.write_text(serialize(rows), encoding="utf-8")
        print("[update] 已写回 %s（%d 条，紧凑 JSON，无尾换行）" % (ASSET, len(rows)))
        return 0
    return check(rows)


if __name__ == "__main__":
    sys.exit(main())
