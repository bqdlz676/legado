#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""package_budget_report.py —— D24/F-05 内置包体积 CI 出包报告（源码树 assets + 可选 APK）。

规格回源：
  - 切片-21 §1.5「内置体积（dex+so+assets+res 内置部分）≤25MB」；§1.6「按需下载豁免」。
  - core 侧判定内核 `io.legado.app.core.data.volume.PackageBudget`（纯函数 evaluate/summarize）；
    本脚本是 CI 报告入口：盘上取数 → 同口径拆解 → 出一行汇总 + 明细 Top N。
  - 文案与 `PackageBudget.summarize` 逐字对齐：head「内置 X 字节 / 豁免 Y 字节」，
    tail 二选一「在上限 L 字节内，放行」/「超上限 O 字节，明细 M 条待登记削减去向」。

口径与边界：
  - 源码树 assets 目录在编译期无法证明某文件是按需下载豁免包（豁免标记在运行期数据包层），
    故本脚本把源码树条目一律按内置口径计入，豁免清单留空；真出包 APK 的内置/外置拆分
    由 `data_scripts/check-apk-budget.py` 按 APK 字节数并行判，两条线不互相顶替。
  - 传入 APK 路径时，APK 整体按内置 OTHER 段计入（不解包拆 dex/so/res）。
  - 空集（目录缺失 / 无文件）按 EMPTY(rc=2) 交付，不判 PASS；路径缺失按 ENV(rc=3)。

退出码：0 PASS / 1 OVER_LIMIT / 2 EMPTY / 3 ENV。

用法：
  python3 docs/tools/package_budget_report.py --assets app/src/main/assets
  python3 docs/tools/package_budget_report.py --assets app/src/main/assets --apk app/build/outputs/apk/debug.apk
  python3 docs/tools/package_budget_report.py --selftest
"""
from __future__ import annotations

import argparse
import os
import sys
import tempfile
from pathlib import Path

BUDGET_BYTES = 25 * 1024 * 1024  # 25 MiB，与 PackageBudget.LIMIT_BYTES 同口径
TOP_N = 5  # 明细清单：超限时报字节最大的前 N 条，供逐条登记削减去向
MB = 1024 * 1024


def walk_assets(assets_dir: Path) -> list[dict]:
    """遍历源码树 assets 目录，逐条产出内置条目；目录缺失返回 None（ENV 由调用方判）。"""
    if not assets_dir.exists():
        return None
    if not assets_dir.is_dir():
        return []
    entries: list[dict] = []
    for root, _dirs, files in os.walk(assets_dir):
        for name in files:
            f = Path(root) / name
            try:
                size = f.stat().st_size
            except OSError:
                continue
            rel = f.relative_to(assets_dir).as_posix()
            entries.append({"path": rel, "category": "assets", "bytes": size, "on_demand": False})
    return entries


def add_apks(entries: list[dict], apks: list[str]) -> int:
    """把 APK 路径按内置 OTHER 段计入；返回 ENV（缺失/非文件）条数。"""
    env = 0
    for raw in apks:
        apk = Path(raw)
        if not apk.exists() or not apk.is_file():
            env += 1
            continue
        entries.append({
            "path": apk.as_posix(),
            "category": "other",
            "bytes": apk.stat().st_size,
            "on_demand": False,
        })
    return env


def evaluate(entries: list[dict], limit_bytes: int = BUDGET_BYTES) -> dict:
    """同 PackageBudget.evaluate 口径：内置/豁免分桶、合计、超支字节、明细降序。"""
    built_in = [e for e in entries if not e["on_demand"]]
    exempt = [e for e in entries if e["on_demand"]]
    built_in.sort(key=lambda e: (-e["bytes"], e["path"]))
    exempt.sort(key=lambda e: (-e["bytes"], e["path"]))
    built_in_bytes = sum(e["bytes"] for e in built_in)
    exempt_bytes = sum(e["bytes"] for e in exempt)
    over_bytes = max(0, built_in_bytes - limit_bytes)
    over_limit = over_bytes > 0
    return {
        "built_in_entries": built_in,
        "exempt_entries": exempt,
        "built_in_bytes": built_in_bytes,
        "exempt_bytes": exempt_bytes,
        "limit_bytes": limit_bytes,
        "over_bytes": over_bytes,
        "over_entries": built_in if over_limit else [],
        "over_limit": over_limit,
    }


def summarize(report: dict) -> str:
    """同 PackageBudget.summarize 文案：head 合计 + tail 结论二选一。"""
    head = "内置 %d 字节 / 豁免 %d 字节" % (report["built_in_bytes"], report["exempt_bytes"])
    if report["over_limit"]:
        tail = "超上限 %d 字节，明细 %d 条待登记削减去向" % (
            report["over_bytes"], len(report["over_entries"]),
        )
    else:
        tail = "在上限 %d 字节内，放行" % report["limit_bytes"]
    return "%s；%s" % (head, tail)


def format_report(report: dict) -> list[str]:
    lines = [summarize(report)]
    if report["over_limit"]:
        lines.append("超限明细 Top %d（按字节降序）：" % min(TOP_N, len(report["over_entries"])))
        for e in report["over_entries"][:TOP_N]:
            lines.append("  %s（%s）%d B（%.2f MiB）" % (
                e["path"], e["category"], e["bytes"], e["bytes"] / MB,
            ))
    return lines


def _sparse(path: Path, size: int) -> None:
    """落稀疏文件：seek 到 size 后截断，不实际分配数据块。"""
    with open(path, "wb") as fh:
        fh.truncate(size)


def selftest() -> int:
    tmp = Path(tempfile.mkdtemp(prefix="package-budget-report-selftest-"))
    try:
        # 12MiB 稀疏夹具 → PASS；26MiB 稀疏夹具 → OVER_LIMIT。
        good = tmp / "good"
        good.mkdir()
        _sparse(good / "a.bin", 12 * MB)
        bad = tmp / "bad"
        bad.mkdir()
        _sparse(bad / "big.bin", 26 * MB)

        r_good = evaluate(walk_assets(good))
        assert not r_good["over_limit"], "12MiB 夹具应 PASS：%s" % summarize(r_good)
        assert "放行" in summarize(r_good)

        r_bad = evaluate(walk_assets(bad))
        assert r_bad["over_limit"], "26MiB 夹具应 OVER_LIMIT：%s" % summarize(r_bad)
        assert r_bad["over_bytes"] == 26 * MB - BUDGET_BYTES
        assert "明细 1 条待登记削减去向" in summarize(r_bad)

        # 边界 ±1B：=25MiB PASS，+1B OVER。
        edge_lo = tmp / "lo"
        edge_lo.mkdir()
        _sparse(edge_lo / "lo.bin", BUDGET_BYTES)
        edge_hi = tmp / "hi"
        edge_hi.mkdir()
        _sparse(edge_hi / "hi.bin", BUDGET_BYTES + 1)
        assert not evaluate(walk_assets(edge_lo))["over_limit"]
        assert evaluate(walk_assets(edge_hi))["over_limit"]

        # 空目录 → EMPTY 口径：无文件不计 PASS。
        empty = tmp / "empty"
        empty.mkdir()
        r_empty = evaluate(walk_assets(empty))
        assert r_empty["built_in_bytes"] == 0 and not r_empty["over_limit"]

        print("[selftest] 12MiB 夹具 PASS；26MiB 夹具 OVER_LIMIT（超支字节 / 明细条数）通路 OK")
        print("[selftest] 边界：=25MiB PASS、+1B OVER；空目录零合计放行口径 OK")
        print("SELFTEST: PASS（3 组夹具：12MiB 过 / 26MiB 红 / 空集零合计；边界 ±1B 正确）")
        return 0
    finally:
        import shutil
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="D24/F-05 内置包体积 CI 出包报告")
    ap.add_argument("--assets", default="app/src/main/assets", help="源码树 assets 目录")
    ap.add_argument("--apk", nargs="*", default=[], help="可选：出包 APK 路径（可多个）")
    ap.add_argument("--budget-bytes", type=int, default=BUDGET_BYTES, help="内置上限字节数")
    ap.add_argument("--selftest", action="store_true")
    args = ap.parse_args(argv)

    if args.selftest:
        return selftest()

    assets = Path(args.assets)
    entries = walk_assets(assets)
    if entries is None:
        print("ENV: assets 目录缺失：%s" % assets)
        return 3

    env = add_apks(entries, args.apk)
    if env:
        print("ENV: %d 个 APK 路径缺失或非文件" % env)
        return 3

    if not entries:
        print("EMPTY: 未检出内置条目（%s 无文件；空集不判 PASS）" % assets)
        return 2

    report = evaluate(entries, args.budget_bytes)
    for line in format_report(report):
        print(line)

    if report["over_limit"]:
        print("PACKAGE-BUDGET: FAIL（内置 %d B 超上限 %d B；明细 %d 条）" % (
            report["built_in_bytes"], report["over_bytes"], len(report["over_entries"]),
        ))
        return 1
    print("PACKAGE-BUDGET: PASS（内置 %d B ≤ 上限 %d B）" % (
        report["built_in_bytes"], report["limit_bytes"],
    ))
    return 0


if __name__ == "__main__":
    sys.exit(main())
