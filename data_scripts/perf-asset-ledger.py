#!/usr/bin/env python3
"""内置资产体积台账（N-016 的复算凭据）。

为什么要有它：D24 的硬约束是"APK 内置 ≤25MB，超出须列明细说明砍哪个资源"。
`docs/性能/内存-内置资产.md` 里的每个体积都必须能被一条命令重算出来，否则过两周
谁都不知道那个 4.2G 是量哪一层目录得到的。

只扫 `app/src/main/assets/` 这一层（精确路径，不碰仓库根、不递归到别的目录），
用 st_size 求和；输出 MB（1MB = 1024×1024）。一个进程跑完，SA 友好。

用法：
  python3 data_scripts/perf-asset-ledger.py             # 顶层目录/文件逐个列
  python3 data_scripts/perf-asset-ledger.py --top 12    # 只列最大的 12 项
退出码：0 正常；2 assets 目录不存在
"""
import argparse
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app/src/main/assets"
MB = 1024 * 1024


def dir_size(path: Path) -> int:
    total = 0
    for dirpath, _dirnames, filenames in os.walk(path):
        for name in filenames:
            try:
                total += os.stat(os.path.join(dirpath, name)).st_size
            except OSError:
                # 单文件读不到（权限/竞态）不影响总数结论，跳过并继续
                continue
    return total


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--top", type=int, default=0, help="只列最大的 N 项，0 为全列")
    args = ap.parse_args()

    if not ASSETS.is_dir():
        sys.exit(f"[FAIL] 找不到 assets 目录：{ASSETS}")

    rows = []
    with os.scandir(ASSETS) as it:
        for entry in it:
            p = Path(entry.path)
            size = dir_size(p) if entry.is_dir() else entry.stat().st_size
            rows.append((entry.name, size, entry.is_dir()))

    rows.sort(key=lambda r: r[1], reverse=True)
    if args.top > 0:
        rows = rows[: args.top]

    total = sum(r[1] for r in rows)
    print(f"== app/src/main/assets 顶层体量（共 {len(rows)} 项，合计 {total / MB:,.1f} MB）==")
    for name, size, is_dir in rows:
        kind = "目录" if is_dir else "文件"
        print(f"{size / MB:12,.2f} MB  {kind}  {name}")
    print(f"{total / MB:12,.2f} MB  合计")
    print()
    print("口径：只算 app/src/main/assets 顶层，1MB=1024×1024；")
    print("内置/按需下载的分界见 docs/性能/内存-内置资产.md，不由本脚本判断。")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
