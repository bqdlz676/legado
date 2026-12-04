#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""临时验收：三主表追加 name_zh_src 列后，既有列前缀与备份逐字节一致。

用法：python3 scratch/name-zh-backup-20261203/verify-prefix-bytes.py
退出码 0=前缀全一致；1=有差异。
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
BACKUP = ROOT / "scratch" / "name-zh-backup-20261203"
WORLD = ROOT / "app" / "src" / "main" / "assets" / "map" / "world"
TABLES = ["world_city.tsv", "world_admin1.tsv", "world_country.tsv"]

fail = 0
for name in TABLES:
    old = (BACKUP / name).read_text(encoding="utf-8").splitlines()
    new = (WORLD / name).read_text(encoding="utf-8").splitlines()
    if len(old) != len(new):
        print(f"✗ {name}: 行数 {len(old)} -> {len(new)}")
        fail = 1
        continue
    # 表头：新表表头 = 旧表头 + 锚列；其余逐字一致。
    if not new[0].rstrip("\n").endswith("name_zh_src"):
        print(f"✗ {name}: 表头未追加 name_zh_src")
        fail = 1
    if new[0][:len(old[0])] != old[0]:
        print(f"✗ {name}: 表头前缀被改")
        fail = 1
    bad = 0
    for i, (o, n) in enumerate(zip(old[1:], new[1:]), start=2):
        prefix = n[:len(o)]
        if prefix != o:
            bad += 1
            if bad <= 3:
                print(f"✗ {name}:{i} 前缀不一致\n  旧: {o[:80]}\n  新: {n[:80]}")
    print(f"{'✓' if bad == 0 else '✗'} {name}: {len(old)-1} 行前缀一致（差异 {bad}）")
    fail |= bad

raise SystemExit(1 if fail else 0)
