#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""已填值台账（overlay）：防止 build-*.py 重跑把已回填的真源数据覆盖回空。

为什么需要它：本仓 12 个数据域的产物都是「脚本从源生成」。一旦有人为了补缺口重跑
脚本，脚本会按源重新渲染整表，之前靠真源/人工回填进来的单元格（字典释义、人物生卒、
地名权威坐标、典故出处…）就会被冲掉——这就是后面每一棒都说「被覆盖了、不知道怎么补」
的根因。解决办法不是让大家记住别跑脚本（记不住），而是把已填值单独存一份台账：
  * 产物随时可由脚本重建（生成物）
  * 台账是权威层，只由 --snapshot / --promote 写入，从不由 build 脚本写
  * 每次 build 之后跑 --check，被冲掉的键值一目了然；--repair 就地复原
适用条件：只覆盖「表里有键、键下有值」的 TSV 产物；不适用于 JSON/二进制产物。

用法：
  python3 data_scripts/data_overlay.py --snapshot          # 首次/新增列时吸基线（不降级旧记录）
  python3 data_scripts/data_overlay.py --check             # build 后自检：MISSING/CHANGED
  python3 data_scripts/data_overlay.py --repair            # 把 CHANGED 就地写回台账值
  python3 data_scripts/data_overlay.py --promote DOMAIN KEY FIELD VALUE SOURCE  # 登记一条新权威值
"""
import argparse
import os
import re
import sys
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app/src/main/assets")
OVERLAY_DIR = os.path.join(ROOT, "data_scripts/_overlay")

# 域 → 产物路径 / 键列 / 受保护列 / 是否有 # 表头 / 可选的行筛选
# 为什么逐域写死列号：表格式是契约的一部分（docs/落文-数据schema-契约.md），
# 让脚本按表头自动猜列会在无表头的表上猜错，宁可写死并在改契约时同步改这里。
DOMAINS = {
    # 只保护「重跑源也补不回来」的单元格；能由源稳定重建的列不记台账，否则台账比产物还大。
    "dict":         {"rel": "char_dict.txt", "key": 0, "cols": [1, 4], "header": False,
                     # 只护「真源回填」的行：纯 unihan 的英文释义可由源重建，不必进台账
                     "only_if": (5, "contains", "kangxi|说文|legacy|康熙|玉篇|广韵|尔雅")},
    "people_l1":    {"rel": "person_l1.txt", "key": 0, "cols": [1, 2, 3, 4, 5, 6, 7, 8, 9, 10], "header": True},
    "allusion":     {"rel": "allusion.txt", "key": 0, "cols": [3, 4], "header": False},
    "entity":       {"rel": "place_entity.txt", "key": 0, "cols": [2, 3, 4, 8, 11], "header": True},
    "place_modern": {"rel": "map/modern/grid_index.tsv", "key": 0, "cols": [2, 3], "header": True},
}

FIELDS = ["key", "field", "value", "source", "snap"]


def overlay_path(domain):
    return os.path.join(OVERLAY_DIR, domain + ".tsv")


def read_overlay(domain):
    """返回 {(key, field): (value, source, snap)}；台账是唯一权威，读不到就是空。"""
    p = overlay_path(domain)
    out = {}
    if not os.path.exists(p):
        return out
    with open(p, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 5:
                continue
            out[(parts[0], parts[1])] = (parts[2], parts[3], parts[4])
    return out


def write_overlay(domain, table):
    os.makedirs(OVERLAY_DIR, exist_ok=True)
    p = overlay_path(domain)
    tmp = p + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        f.write("# key\tfield\tvalue\tsource\tsnap\n")
        f.write("# 本文件是已填值的权威台账，只由 data_overlay.py 写；build-*.py 一律不许写这里。\n")
        for (key, field), (value, source, snap) in sorted(table.items()):
            f.write("\t".join([key, field, value, source, snap]) + "\n")
    os.replace(tmp, p)
    return len(table)


def read_product(domain):
    """返回 (list[行], 表头 or None)。只做只读扫描，不改产物。"""
    spec = DOMAINS[domain]
    rel, key_col, has_header = spec["rel"], spec["key"], spec.get("header", False)
    path = os.path.join(ASSETS, rel)
    if not os.path.exists(path):
        return None
    rows = []
    header = None
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\n")
            if not line.strip():
                continue
            parts = line.split("\t")
            if header is None and has_header and line.startswith("#"):
                header = parts
                continue
            rows.append(parts)
    return rows


def gate_ok(row, gate):
    """行筛选：None 表示全收；("contains") 表示该列命中任一标记才算真源回填行。"""
    if not gate:
        return True
    raw = cell(row, gate[0])
    kind = gate[1]
    if kind == "nonempty":
        return bool(raw.strip())
    if kind == "contains":
        return any(tok and tok in raw for tok in gate[2].split("|"))
    return True


def cell(row, idx):
    return row[idx] if idx < len(row) else ""


def cmd_snapshot(domains, upgrade=False):
    total_new = total_keep = 0
    for d in domains:
        rows = read_product(d)
        if rows is None:
            print("SKIP %-14s 产物不存在" % d)
            continue
        spec = DOMAINS[d]
        key_col, val_cols = spec["key"], spec["cols"]
        table = read_overlay(d)
        day = time.strftime("%Y%m%d")
        for row in rows:
            key = cell(row, key_col).strip()
            if not key:
                continue
            if not gate_ok(row, spec.get("only_if")):
                continue  # 行筛选：不满足条件的行可由源重建，不占台账
            for idx in val_cols:
                v = cell(row, idx).strip()
                if not v:
                    continue
                fields = (key, "c%d" % idx)
                if fields in table:
                    old = table[fields][0]
                    # upgrade=True 只在「产物值非空且确实变了」时升格台账，用于确认别人的改动是正当升级（如出处补到回目、置信升档）；
                    # 默认 False 一律保留台账值，避免一次误跑把台账降级成残缺值。
                    if upgrade and v and v != old:
                        table[fields] = (v, "upgrade", day)
                        total_new += 1
                    else:
                        total_keep += 1
                else:
                    table[fields] = (v, "snapshot", day)
                    total_new += 1
        n = write_overlay(d, table)
        print("SNAPSHOT %-14s 台账 %d 条" % (d, n))
    print("OVERLAY-SNAPSHOT: OK（新增 %d / 保留 %d）" % (total_new, total_keep))


def cmd_check(domains, quiet=False):
    bad = []
    for d in domains:
        rows = read_product(d)
        if rows is None:
            print("SKIP %-14s 产物不存在" % d)
            continue
        key_col = DOMAINS[d]["key"]
        index = {}
        for row in rows:
            k = cell(row, key_col).strip()
            if k and k not in index:
                index[k] = row
        table = read_overlay(d)
        miss = chg = 0
        for (key, field), (value, source, snap) in table.items():
            # 非 c<列号> 字段（如 anchor 行号锚点）属索引/锚点层，不是产物单元格，不参与列对账。
            if not re.fullmatch(r"c\d+", field):
                continue
            row = index.get(key)
            idx = int(field[1:])
            if row is None:
                bad.append((d, key, field, value, "", "MISSING-KEY"))
                miss += 1
            elif cell(row, idx).strip() != value:
                bad.append((d, key, field, value, cell(row, idx).strip(), "CHANGED"))
                chg += 1
        print("CHECK %-14s 台账 %d / 消失键 %d / 被改值 %d" % (d, len(table), miss, chg))
    os.makedirs(OVERLAY_DIR, exist_ok=True)
    drift = os.path.join(OVERLAY_DIR, "_drift-%s.tsv" % time.strftime("%Y%m%d"))
    with open(drift, "w", encoding="utf-8") as f:
        f.write("# domain\tkey\tfield\toverlay_value\tproduct_value\tkind\n")
        for r in bad:
            f.write("\t".join(r) + "\n")
    print("OVERLAY-CHECK: %s（漂移 %d / 明细 %s）"
          % ("OK" if not bad else "DRIFT", len(bad), os.path.relpath(drift, ROOT)))
    return 0 if not bad else 1


def cmd_repair(domains):
    fixed = skipped = 0
    for d in domains:
        spec = DOMAINS[d]
        rel, key_col = spec["rel"], spec["key"]
        path = os.path.join(ASSETS, rel)
        if not os.path.exists(path):
            continue
        table = read_overlay(d)
        if not table:
            continue
        by_key = {}
        for (key, field), (value, _s, _d) in table.items():
            if not re.fullmatch(r"c\d+", field):
                continue  # 锚点层字段不回写产物列
            by_key.setdefault(key, {})[int(field[1:])] = value
        out = []
        with open(path, encoding="utf-8") as f:
            for line in f:
                line = line.rstrip("\n")
                parts = line.split("\t")
                if line.startswith("#") or not parts:
                    out.append(line)
                    continue
                key = cell(parts, key_col).strip()
                cells = by_key.get(key)
                if not cells:
                    out.append(line)
                    continue
                changed = False
                for idx, value in cells.items():
                    if idx >= len(parts):
                        skipped += 1        # 键行变短：不猜，只记数，交人看
                        continue
                    if parts[idx].strip() != value:
                        parts[idx] = value
                        changed = True
                        fixed += 1
                out.append("\t".join(parts) if changed else line)
        tmp = path + ".tmp"
        with open(tmp, "w", encoding="utf-8") as f:
            f.write("\n".join(out) + "\n")
        os.replace(tmp, path)
    print("OVERLAY-REPAIR: OK（复原单元格 %d / 列缺失跳过 %d）" % (fixed, skipped))


def cmd_promote(domain, key, field, value, source):
    if domain not in DOMAINS:
        print("FAIL: 未知域 %s（可选 %s）" % (domain, "/".join(DOMAINS)))
        return 2
    table = read_overlay(domain)
    table[(key, field)] = (value, source or "manual", time.strftime("%Y%m%d"))
    n = write_overlay(domain, table)
    print("PROMOTE: OK（%s %s %s=%s / 台账 %d 条）" % (domain, key, field, value, n))
    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--domain", action="append", help="只处理指定域，可重复；默认全部")
    ap.add_argument("--snapshot", action="store_true")
    ap.add_argument("--upgrade", action="store_true", help="与 --snapshot 连用：产物现值非空且变化时升格台账")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--repair", action="store_true")
    ap.add_argument("--promote", nargs=4, metavar=("DOMAIN", "KEY", "FIELD", "VALUE"))
    ap.add_argument("--source", default="manual")
    a = ap.parse_args()
    domains = a.domain or list(DOMAINS)
    unknown = [d for d in domains if d not in DOMAINS]
    if unknown:
        print("FAIL: 未知域 %s" % ",".join(unknown))
        return 2
    if a.snapshot:
        cmd_snapshot(domains, upgrade=a.upgrade)
    if a.check:
        return cmd_check(domains)
    if a.repair:
        cmd_repair(domains)
    if a.promote:
        return cmd_promote(*a.promote, source=a.source)
    if not any([a.snapshot, a.check, a.repair, a.promote]):
        ap.print_help()
    return 0


if __name__ == "__main__":
    sys.exit(main())
