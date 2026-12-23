#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""FU-605 装配校验：core 内部包级依赖图无环闸（甲-5 批，Python 机检脚本）。

为什么需要这个闸：core 纯内核按包分层组织，包级一旦成环，编译顺序、
模块化拆包与可替换性都会被锁死；环只有在编译期或全量 review 时才暴露，
故按 import 聚合包级有向图，做拓扑排序机械判定。

判据（规格：docs/规格/甲-纯计算-详细-20261205.md:120）：
  - 扫描 `core/src/main/java/**` 的 .kt/.java；
  - 包级边 P→Q：包 P 内文件 import 了 `io.legado.app.core.*` 下的包 Q；
  - 拓扑排序（Kahn）后仍留在图上的节点即环上节点；用 Tarjan SCC 归组，
    每个环组打印一条代表环路径（每环一行）。

口径与边界：
  - 只统计 core 命名空间内部的边；JDK / android / app 其他包的 import 不计入。
  - 同一对包之间多条类级 import 聚合成一条有向边（边数 m 去重）。
  - 环计数 k = 含 ≥2 节点的强连通分量数；单点自环本闸不产生（自边已剔除）。

退出码（三态）：
  0  PASS：图无环；
  1  FAIL：存在环；
  2  无法判定：core 源码根不存在或没有可解析源码（空集不判 PASS）。

用法：
  python3 data_scripts/check-dep-graph.py [--root <仓库根>]
  python3 data_scripts/check-dep-graph.py --selftest
"""
from __future__ import annotations

import argparse
import os
import re
import shutil
import sys
import tempfile
from pathlib import Path

SOURCE_EXTS = (".kt", ".java")
CORE_NS = "io.legado.app.core."

PACKAGE_RE = re.compile(r"^\s*package\s+([\w.]+)")
IMPORT_RE = re.compile(r"^\s*import\s+(?:static\s+)?([\w.]+)(?:\s+as\s+\w+)?")


def parse_source(path: Path) -> tuple[str, list[str]]:
    """返回 (package, import 全限定名列表)；读失败返回空包名与空表。"""
    package = ""
    imports: list[str] = []
    try:
        with open(path, encoding="utf-8", errors="ignore") as fh:
            for raw in fh:
                code = raw.split("//", 1)[0]
                if not package:
                    pm = PACKAGE_RE.match(code)
                    if pm:
                        package = pm.group(1)
                        continue
                im = IMPORT_RE.match(code)
                if im:
                    imports.append(im.group(1).rstrip("."))
    except OSError:
        return "", []
    return package, imports


def build_graph(core_root: Path) -> tuple[dict[str, set[str]], list[Path]]:
    """聚合包级有向图。返回 (graph: pkg -> {pkg}, 源文件清单)。"""
    graph: dict[str, set[str]] = {}
    files: list[Path] = []
    if not core_root.is_dir():
        return graph, files
    for dirpath, _, names in os.walk(core_root):
        for fn in names:
            if fn.endswith(SOURCE_EXTS):
                files.append(Path(dirpath) / fn)

    for path in sorted(files):
        package, imports = parse_source(path)
        if not package.startswith(CORE_NS):
            continue
        graph.setdefault(package, set())
        for imp in imports:
            if imp.startswith(CORE_NS) and imp != package:
                # 类名剥掉：import io.legado.app.core.a.B → 包 io.legado.app.core.a；
                # 通配 `io.legado.app.core.a.*` 直接取包名。
                if imp.endswith(".*"):
                    imp_pkg = imp[:-2]
                else:
                    imp_pkg = imp.rsplit(".", 1)[0]
                if imp_pkg.startswith(CORE_NS) and imp_pkg != package:
                    graph.setdefault(package, set()).add(imp_pkg)
                    graph.setdefault(imp_pkg, set())
    return graph, files


def _tarjan_scc(graph: dict[str, set[str]]) -> list[list[str]]:
    """Tarjan 强连通分量；SCC 节点列表排序后返回。"""
    index_counter = [0]
    stack: list[str] = []
    on_stack: set[str] = set()
    idx: dict[str, int] = {}
    low: dict[str, int] = {}
    sccs: list[list[str]] = []

    def strongconnect(v: str) -> None:
        idx[v] = low[v] = index_counter[0]
        index_counter[0] += 1
        stack.append(v)
        on_stack.add(v)
        for w in sorted(graph.get(v, ())):
            if w not in idx:
                strongconnect(w)
                low[v] = min(low[v], low[w])
            elif w in on_stack:
                low[v] = min(low[v], idx[w])
        if low[v] == idx[v]:
            comp: list[str] = []
            while True:
                w = stack.pop()
                on_stack.discard(w)
                comp.append(w)
                if w == v:
                    break
            sccs.append(sorted(comp))

    for v in sorted(graph):
        if v not in idx:
            strongconnect(v)
    return sccs


def _representative_cycle(graph: dict[str, set[str]], scc: list[str]) -> list[str]:
    """环组内抽一条代表环；抽不到回退为 SCC 节点链。"""
    members = set(scc)
    start = scc[0]
    path: list[str] = [start]
    seen: set[str] = {start}

    def dfs(cur: str) -> list[str] | None:
        for nxt in sorted(graph.get(cur, ())):
            if nxt not in members:
                continue
            if nxt == start and len(path) >= 2:
                return list(path)
            if nxt not in seen:
                seen.add(nxt)
                path.append(nxt)
                found = dfs(nxt)
                if found:
                    return found
                path.pop()
                seen.discard(nxt)
        return None

    found = dfs(start)
    return found if found else list(scc)


def analyze(root: Path) -> dict:
    core_root = root / "core/src/main/java"
    graph, files = build_graph(core_root)
    n_pkg = len(graph)
    n_edge = sum(len(dests) for dests in graph.values())

    cycles: list[list[str]] = []
    for scc in _tarjan_scc(graph):
        if len(scc) >= 2:
            cycles.append(_representative_cycle(graph, scc))
    cycles.sort()

    return {
        "packages": n_pkg,
        "edges": n_edge,
        "cycles": len(cycles),
        "cycle_paths": cycles,
        "files": len(files),
    }


def main(root: Path) -> int:
    core_root = root / "core/src/main/java"
    if not root.is_dir() or not core_root.is_dir():
        print("✗ 无法判定：core 源码根不存在：%s" % core_root)
        return 2

    result = analyze(root)
    if result["files"] == 0:
        print("○ 无法判定：core 下无可解析 .kt/.java（空集不判 PASS）")
        return 2

    for cyc in result["cycle_paths"]:
        print("✗ core 包级环: %s" % " → ".join(cyc + [cyc[0]]))

    n, m, k = result["packages"], result["edges"], result["cycles"]
    verdict = "PASS" if k == 0 else "FAIL"
    print("DEP-GRAPH: %s（包 %d / 边 %d / 环 %d）" % (verdict, n, m, k))
    return 0 if verdict == "PASS" else 1


def _write_src(root: Path, rel: str, src: str) -> Path:
    p = root / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(src, encoding="utf-8")
    return p


def selftest() -> int:
    """双向自测：DAG 正样本 PASS；两包互指负样本 FAIL 且环=1；空集/缺根 rc=2。
    夹具 tempfile.mkdtemp + rmtree 自删；判定直接调生产 main(root)。"""
    # 正样本：a → b → c 单向无环 → PASS rc=0。
    good = Path(tempfile.mkdtemp(prefix="dep-graph-st-"))
    try:
        _write_src(good, "core/src/main/java/io/legado/app/core/a/A.kt",
                   "package io.legado.app.core.a\n\n"
                   "import io.legado.app.core.b.B\n\nclass A { fun b(): B? = null }\n")
        _write_src(good, "core/src/main/java/io/legado/app/core/b/B.kt",
                   "package io.legado.app.core.b\n\n"
                   "import io.legado.app.core.c.C\n\nclass B { fun c(): C? = null }\n")
        _write_src(good, "core/src/main/java/io/legado/app/core/c/C.kt",
                   "package io.legado.app.core.c\n\nclass C\n")
        rc = main(good)
        res = analyze(good)
        assert rc == 0 and res["cycles"] == 0 and res["edges"] == 2, \
            "DAG 正样本应 PASS（包3/边2/环0）：rc=%d %s" % (rc, res)
        print("[selftest] 正样本（a→b→c DAG）绿通路 OK")
    finally:
        shutil.rmtree(good, ignore_errors=True)

    # 负样本：x ↔ y 互指成环 → FAIL rc=1，环=1。
    bad = Path(tempfile.mkdtemp(prefix="dep-graph-st-"))
    try:
        _write_src(bad, "core/src/main/java/io/legado/app/core/x/X.kt",
                   "package io.legado.app.core.x\n\n"
                   "import io.legado.app.core.y.Y\n\nclass X { fun y(): Y? = null }\n")
        _write_src(bad, "core/src/main/java/io/legado/app/core/y/Y.kt",
                   "package io.legado.app.core.y\n\n"
                   "import io.legado.app.core.x.X\n\nclass Y { fun x(): X? = null }\n")
        rc = main(bad)
        res = analyze(bad)
        assert rc == 1 and res["cycles"] == 1, \
            "互指环负样本应 FAIL 且环=1：rc=%d %s" % (rc, res)
        print("[selftest] 负样本（core x↔y 包级环）判红 OK")
    finally:
        shutil.rmtree(bad, ignore_errors=True)

    # 边界·空集：根存在但无源码 → rc=2。
    empty = Path(tempfile.mkdtemp(prefix="dep-graph-st-empty-"))
    try:
        rc = main(empty)
        assert rc == 2, "空集应 rc=2，rc=%d" % rc
        print("[selftest] 边界·空集 rc=2 OK")
    finally:
        shutil.rmtree(empty, ignore_errors=True)

    # 边界·环境错误：core 根不存在 → rc=2。
    rc = main(Path(tempfile.gettempdir()) / "no-such-repo-root-xyz")
    assert rc == 2, "不存在路径应 rc=2，rc=%d" % rc
    print("[selftest] 边界·core 根不存在 rc=2 OK")

    print("[selftest] 夹具已自删，三态双向自测通过。")
    return 0


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description="FU-605 core 包级依赖图无环闸")
    ap.add_argument("--root", default=str(Path(__file__).resolve().parent.parent),
                    help="仓库根目录（默认脚本上级）")
    ap.add_argument("--selftest", action="store_true", help="跑内置双向夹具自测")
    args = ap.parse_args()
    if args.selftest:
        sys.exit(selftest())
    sys.exit(main(Path(args.root)))
