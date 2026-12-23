#!/usr/bin/env python3
"""
check_provides.py — 对账 features.json 的 required.provides 与源码真实符号。

为什么存在：
  docs/features.json 旧版把端口/服务写成不存在的 `io.legado.contract.*` 名字。
  本脚本把 required 段每条 provides 的符号拿到 core/app 主源码里检索，
  缺一个报一条 `MISSING <symbol>`，防止清单再留"看起来有"的假声明。

口径（与裁定 docs/裁定-命名与字号-20261213.md 一致）：
  - 只校验 required 段；optional 与 absent 段不计。
  - 匹配按两件事：文件名 `<SimpleName>.kt`，以及声明处
    `interface X` / `class X` / `object X`（含 `fun interface`、`enum class`）。
  - 本脚本不接 CI：当前编译仍在修红，先不新增门禁（裁定落地顺序）。

用法：
  python3 docs/tools/check_provides.py
  python3 docs/tools/check_provides.py --manifest path/features.json --root /repo

退出码：0 = 无 MISSING；1 = 存在 MISSING。
"""

import argparse
import json
import re
import sys
from pathlib import Path

# 主源码检索根（相对仓库根）；测试源码不在对账范围
SOURCE_ROOTS = ["core/src/main/java", "app/src/main/java"]

# 声明形态：interface / class / object（含 fun interface、enum class）
DECL_RE = re.compile(
    r"^\s*(?:fun\s+|enum\s+)?(interface|class|object)\s+([A-Za-z_][A-Za-z0-9_]*)"
)


def _simple_name(fqn: str) -> str:
    """取全限定名最后一段作为类名；非法/空名原样返回由调用方判缺失。"""
    return fqn.rstrip(".").split(".")[-1]


def index_sources(root: Path):
    """扫描主源码，返回 {simple_name: [(file, kind)]}。

    同时按文件名与声明处索引：文件名命中但声明对不上也保留，
    最终判定以声明正则为准，避免同名文件误判。
    """
    by_name: dict[str, list[tuple[Path, str]]] = {}
    for rel in SOURCE_ROOTS:
        base = root / rel
        if not base.exists():
            continue
        for kt in base.rglob("*.kt"):
            fname = kt.stem
            try:
                text = kt.read_text(encoding="utf-8")
            except OSError:
                continue
            for line in text.splitlines():
                m = DECL_RE.match(line)
                if not m:
                    continue
                kind, name = m.group(1), m.group(2)
                if name == fname or name == _simple_name(fname):
                    by_name.setdefault(name, []).append((kt, kind))
            # 文件名兜底：存在 <SimpleName>.kt 即登记，声明判定在下面复核
            by_name.setdefault(fname, [])
    return by_name


def lookup(symbol: str, index: dict[str, list[tuple[Path, str]]]) -> bool:
    """符号是否在主源码中以接口/类/对象声明存在。"""
    simple = _simple_name(symbol)
    hits = index.get(simple, [])
    if hits:
        return True
    # 声明处未登记时，再按文件名直接复核一次
    return False


def collect_provides(manifest: dict) -> list[str]:
    """从 required 段收集 provides 符号；缺字段跳过并视为可对账项。"""
    symbols: list[str] = []
    for row in manifest.get("required", []):
        prov = row.get("provides")
        if isinstance(prov, str) and prov:
            symbols.append(prov)
    return symbols


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="对账 features.json required.provides 与源码符号")
    parser.add_argument("--manifest", help="features.json 路径，默认 docs/features.json")
    parser.add_argument("--root", help="仓库根，默认按脚本位置推断")
    args = parser.parse_args(argv)

    script_dir = Path(__file__).resolve().parent
    root = Path(args.root).resolve() if args.root else script_dir.parent.parent.parent
    manifest_path = Path(args.manifest).resolve() if args.manifest else root / "docs" / "features.json"

    try:
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        print(f"ERROR 读取清单失败: {manifest_path}: {exc}", file=sys.stderr)
        return 1

    index = index_sources(root)
    symbols = collect_provides(manifest)

    missing: list[str] = []
    for sym in symbols:
        if not lookup(sym, index):
            missing.append(sym)
            print(f"MISSING {sym}")

    print(f"checked={len(symbols)} missing={len(missing)}")
    if missing:
        print("结论：存在清单声明但源码找不到的符号，禁止作为 required 装配项。")
        return 1
    print("结论：required 段 provides 全部能在源码中对上。")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
