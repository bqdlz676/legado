#!/usr/bin/env python3
# -*- coding: utf-8 -*-
r"""接线缺口清单机械复核闸（20261202 盘点单配套）。

为什么需要它：清单是手工分类的，241 个内核件逐件一行；人工漏登一行、重复登一行、
或源码新增件没回填清单，缺口盘点就会静默失真。本闸独立扫源码得内核件集合，
与 `docs/接线-缺口清单-20261202.md` 条目逐字对账，不读清单里的分类结论，只核对覆盖完整性。

判据：
- 扫描根：`core/src/main/java/io/legado/app/core/**/*.kt`（主件，不含 test）。
- 清单条目行：以 `- \`` 开头且含全角分隔符 `｜`；按 `｜` 切 5 段，第 1 段为相对路径。
- 红项（任一命中即 FAIL）：
  1. 源码有、清单缺行（缺行文件逐条列出）；
  2. 清单有、源码无（幽灵条目）；
  3. 同一文件在清单出现两次及以上；
  4. 条目字段数 ≠ 5。

退出码：rc=0 PASS；rc=1 FAIL；rc=3 环境错误（扫描根或清单缺失）。

用法：跑在仓库根。
    python3 data_scripts/check-wiring-gap.py
    python3 data_scripts/check-wiring-gap.py --selftest
"""
import os
import re
import shutil
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CORE_DIR = os.path.join(ROOT, "core", "src", "main", "java", "io", "legado", "app", "core")
CHECKLIST = os.path.join(ROOT, "docs", "接线-缺口清单-20261202.md")

ROW_RE = re.compile(r"^\s*-\s*`([^`]+)`｜")
DELIM = "｜"
FIELD_COUNT = 5


def scan_kernel(core_dir: str):
    """返回源码内核件相对路径集合（posix 风格，相对 core/ 目录）。"""
    kernel = set()
    for base, _, files in os.walk(core_dir):
        for fn in files:
            if fn.endswith(".kt"):
                full = os.path.join(base, fn)
                rel = os.path.relpath(full, core_dir).replace(os.sep, "/")
                kernel.add(rel)
    return kernel


def parse_checklist(md_path: str):
    """返回 (条目列表 [(rel, 行号, 字段数)], 重复集合, 字段异常行)。"""
    entries, dupes, bad_fields = [], set(), []
    seen = {}
    with open(md_path, encoding="utf-8", errors="ignore") as f:
        for lineno, raw in enumerate(f, start=1):
            if not raw.lstrip().startswith("- `") or DELIM not in raw:
                continue
            line = raw.rstrip("\n")
            parts = line.split(DELIM)
            m = ROW_RE.match(line)
            if not m:
                bad_fields.append((lineno, line.strip()))
                continue
            rel = m.group(1).strip()
            if len(parts) != FIELD_COUNT:
                bad_fields.append((lineno, line.strip()))
            if rel in seen:
                dupes.add(rel)
            else:
                seen[rel] = lineno
            entries.append((rel, lineno, len(parts)))
    return entries, dupes, bad_fields


def check(core_dir: str, md_path: str):
    """返回 (rc, 消息行列表, kernel_n, checklist_m)。"""
    if not os.path.isdir(core_dir):
        return 3, [f"✗ 环境错误：扫描根不存在或不是目录：{core_dir}"], 0, 0
    if not os.path.isfile(md_path):
        return 3, [f"✗ 环境错误：清单不存在：{md_path}"], 0, 0

    kernel = scan_kernel(core_dir)
    entries, dupes, bad_fields = parse_checklist(md_path)
    listed = [rel for rel, _, _ in entries]
    listed_set = set(listed)

    missing = sorted(kernel - listed_set)
    extra = sorted(listed_set - kernel)

    problems = []
    if missing:
        problems.append(f"缺行（源码有、清单未登）{len(missing)} 件：")
        problems.extend(f"  - {p}" for p in missing)
    if extra:
        problems.append(f"幽灵条目（清单有、源码无）{len(extra)} 件：")
        problems.extend(f"  - {p}" for p in extra)
    if dupes:
        problems.append(f"重复登记 {len(dupes)} 件：")
        problems.extend(f"  - {p}" for p in sorted(dupes))
    if bad_fields:
        problems.append(f"字段数异常 {len(bad_fields)} 行：")
        problems.extend(f"  - 行 {ln}: {txt}" for ln, txt in bad_fields)

    n, m = len(kernel), len(listed)
    if problems:
        head = f"WIRING-GAP: FAIL（内核 {n} / 清单 {m} / 缺行 {len(missing)}）"
        return 1, [head] + problems, n, m

    return 0, [f"WIRING-GAP: PASS（内核 {n} / 清单 {m} / 缺行 0）"], n, m


def selftest() -> int:
    """双向自测：真仓对账必须 PASS；人工删掉清单一行必须 FAIL；重复一行必须 FAIL。"""
    rc, lines, n, m = check(CORE_DIR, CHECKLIST)
    if rc != 0:
        print("[selftest] 真仓基线未过：")
        print("\n".join(lines))
        return 1
    print(f"[selftest] 真仓基线 PASS（内核 {n} / 清单 {m}）")

    # 负样本一：临时清单去掉第一件，必须判红（缺行）
    kernel = sorted(scan_kernel(CORE_DIR))
    tmp = tempfile.mkdtemp(prefix="wiring-gap-selftest-")
    try:
        fake_md = os.path.join(tmp, "fake.md")
        with open(fake_md, "w", encoding="utf-8") as f:
            for rel in kernel[1:]:  # 跳过第一件
                f.write(f"- `{rel}`｜Sym｜entry()｜无｜纯计算\n")
        rc1, out1, _, _ = check(CORE_DIR, fake_md)
        assert rc1 == 1 and "缺行" in out1[0], f"缺行样本应 FAIL，rc={rc1}"
        print("[selftest] 缺行负样本红通路 OK")

        # 负样本二：同一文件登两次，必须判红（重复）
        with open(fake_md, "w", encoding="utf-8") as f:
            for rel in kernel:
                f.write(f"- `{rel}`｜Sym｜entry()｜无｜纯计算\n")
            f.write(f"- `{kernel[0]}`｜Sym｜entry()｜无｜纯计算\n")
        rc2, out2, _, _ = check(CORE_DIR, fake_md)
        assert rc2 == 1 and "重复登记" in "\n".join(out2), f"重复样本应 FAIL，rc={rc2}"
        print("[selftest] 重复登记负样本红通路 OK")

        # 负样本三：幽灵条目（清单多出源码没有的路径），必须判红
        with open(fake_md, "w", encoding="utf-8") as f:
            for rel in kernel:
                f.write(f"- `{rel}`｜Sym｜entry()｜无｜纯计算\n")
            f.write("- `no/such/NotExist.kt`｜Sym｜entry()｜无｜纯计算\n")
        rc3, out3, _, _ = check(CORE_DIR, fake_md)
        assert rc3 == 1 and "幽灵条目" in "\n".join(out3), f"幽灵样本应 FAIL，rc={rc3}"
        print("[selftest] 幽灵条目负样本红通路 OK")
    finally:
        shutil.rmtree(tmp, ignore_errors=True)

    print("[selftest] 夹具已自删，双向自测通过。")
    return 0


if __name__ == "__main__":
    if "--selftest" in sys.argv:
        sys.exit(selftest())
    rc, lines, _, _ = check(CORE_DIR, CHECKLIST)
    print("\n".join(lines))
    sys.exit(rc)
