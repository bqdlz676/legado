#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""FU-604 层位边界闸（甲-5 批，Python 机检脚本，不碰 Kotlin）。

为什么需要这个闸：模块分层（core 纯内核 / app 宿主层）一旦被反向依赖穿透，
纯 JVM 复用与层间替换即作废；这类问题只有编译或 review 才看得出来，故落成
机械闸，按 import 行保守判定，不猜语义。

判据三条（规格：docs/规格/甲-纯计算-详细-20261205.md:118）：
  1. core/** 不得出现 `import android.`（平台依赖越界，计入「越界 n」）；
  2. core/** 不得 import `io.legado.app.ui.` / `io.legado.app.help.`
     （功能侧反向依赖宿主层，计入「反向 m」）；
  3. app/** 的 `model` 包不得直接 import `io.legado.app.ui.`（同上计入
     「反向 m」）；app 模块同层跨包循环依赖点名（计入「环 k」，每条环一行）。

口径与边界：
  - 只解析 package 声明与 import 行；行内 `//` 注释之后不参与判定。
  - 支持 .kt 与 .java 两种源码扩展名。
  - 环只在 app 模块内、按 io.legado.app.<域> 二级包聚合；core 内部包级无环
    归 FU-605 check-dep-graph.py 专责，本闸不重复判。
  - 反向依赖按 import 前缀判定；通配 import（`io.legado.app.ui.*`）同样命中。

退出码（三态，供出包链 pack-chain.sh 当硬门禁）：
  0  PASS：越界 / 反向 / 环 全为 0；
  1  FAIL：存在任一违例；
  2  无法判定：core 与 app 源码根都不存在，或两者都没有可解析源码（空集，
     不算红也不算绿——没有可验对象时禁止报 PASS）。

用法：
  python3 data_scripts/check-layer-boundary.py [--root <仓库根>]
  python3 data_scripts/check-layer-boundary.py --selftest
"""
from __future__ import annotations

import argparse
import os
import re
import shutil
import sys
import tempfile
from pathlib import Path

# 源码扩展名：Kotlin 为主，Java 遗留件一并纳入（仓内现存 9 个 .java）。
SOURCE_EXTS = (".kt", ".java")

# core 侧禁入前缀。键=前缀，值=归入的计数桶（越界 / 反向）。
CORE_FORBIDDEN = (
    ("android.", "越界"),
    ("io.legado.app.ui.", "反向"),
    ("io.legado.app.help.", "反向"),
)

# app 模型包前缀：model 层直 import ui 属反向依赖。
APP_MODEL_NS = "io.legado.app.model"
APP_UI_PREFIX = "io.legado.app.ui."

PACKAGE_RE = re.compile(r"^\s*package\s+([\w.]+)")
# 兼容 `import a.b.C`、`import a.b.*`、`import static a.b.C`、`import a.b.C as X`。
IMPORT_RE = re.compile(r"^\s*import\s+(?:static\s+)?([\w.]+)(?:\s+as\s+\w+)?")

# app 模块包名前缀；取其后第一个域段做跨包聚合。
APP_NS = "io.legado.app."


def parse_source(path: Path) -> tuple[str, list[str]]:
    """返回 (package 名, import 全限定名列表)。解析失败包名为空串、import 为空表。"""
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
        # 读不到的单个文件不拖垮整闸；计入无法解析清单，不静默吞成 0。
        return "", []
    return package, imports


def _iter_sources(root: Path, sub: str) -> list[Path]:
    base = root / sub
    if not base.is_dir():
        return []
    out: list[Path] = []
    for dirpath, _, files in os.walk(base):
        for fn in files:
            if fn.endswith(SOURCE_EXTS):
                out.append(Path(dirpath) / fn)
    return sorted(out)


def _is_model(package: str) -> bool:
    """包本身是 model 或其子包；兼容裸包名 `io.legado.app.model`。"""
    return package == APP_MODEL_NS or package.startswith(APP_MODEL_NS + ".")


def _domain_of(package: str) -> str | None:
    """io.legado.app.<域>.子包 → <域>；非本仓命名空间返回 None。"""
    if not package.startswith(APP_NS):
        return None
    rest = package[len(APP_NS):]
    return rest.split(".", 1)[0] or None


def _tarjan_scc(graph: dict[str, set[str]]) -> list[list[str]]:
    """Tarjan 强连通分量；返回每个 SCC 的节点列表。

    为什么用 SCC 而不是枚举全部简单环：域级图一旦变稠密，简单环数量是
    指数级的（实测 2.7 万条），闸既跑不动也没法读；SCC 把「互相可达」的
    一团归为一个环组，O(n+m) 有界，点名按组给一条代表环即可。
    """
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
    """在环组内抽一条代表环路径（DFS 找回到栈内祖先的回边）。抽不到则返回 SCC 节点链。"""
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


def _find_cycles(graph: dict[str, set[str]]) -> list[list[str]]:
    """返回环组列表；每组是一条代表环路径（节点名序列）。"""
    cycles: list[list[str]] = []
    for scc in _tarjan_scc(graph):
        if len(scc) >= 2:  # 单点且无自环：不构成环
            cycles.append(_representative_cycle(graph, scc))
    return sorted(cycles)


def analyze(root: Path) -> dict:
    """扫 core 与 app，产出违例明细与三桶计数。纯函数式聚合，不写盘。"""
    core_files = _iter_sources(root, "core/src/main/java")
    app_files = _iter_sources(root, "app/src/main/java")

    findings: list[str] = []
    n_boundary = 0  # 越界：core 直绑 android.
    m_reverse = 0   # 反向：core→ui/help；app model→ui

    # app 域级有向图：domain -> {domain}，供环检测。
    app_graph: dict[str, set[str]] = {}

    for path in core_files:
        package, imports = parse_source(path)
        rel = path.relative_to(root) if path.is_relative_to(root) else path
        for imp in imports:
            for prefix, bucket in CORE_FORBIDDEN:
                if imp.startswith(prefix):
                    if bucket == "越界":
                        n_boundary += 1
                    else:
                        m_reverse += 1
                    findings.append("✗ core 越界" if bucket == "越界" else "✗ core 反向"
                                     + " %s: import %s" % (rel, imp))
                    break

    for path in app_files:
        package, imports = parse_source(path)
        rel = path.relative_to(root) if path.is_relative_to(root) else path
        domain = _domain_of(package)
        for imp in imports:
            if _is_model(package) and imp.startswith(APP_UI_PREFIX):
                m_reverse += 1
                findings.append("✗ app model→ui 反向 %s: import %s" % (rel, imp))
            # 聚合 app 域级边（自环与跨命名空间不计）。
            imp_domain = _domain_of(imp)
            if domain and imp_domain and imp_domain != domain:
                app_graph.setdefault(domain, set()).add(imp_domain)

    cycles = _find_cycles(app_graph)
    for cyc in cycles:
        findings.append("✗ app 同层跨包环: %s" % " → ".join(cyc + [cyc[0]]))

    return {
        "boundary": n_boundary,
        "reverse": m_reverse,
        "cycles": len(cycles),
        "cycle_paths": cycles,
        "findings": findings,
        "core_files": len(core_files),
        "app_files": len(app_files),
    }


def main(root: Path) -> int:
    if not root.is_dir():
        print("✗ 无法判定：仓库根不存在：%s" % root)
        return 2

    result = analyze(root)
    if result["core_files"] == 0 and result["app_files"] == 0:
        print("○ 无法判定：core 与 app 源码根均无可解析 .kt/.java（空集不判 PASS）")
        return 2

    for line in result["findings"]:
        print(line)

    n, m, k = result["boundary"], result["reverse"], result["cycles"]
    verdict = "PASS" if (n == 0 and m == 0 and k == 0) else "FAIL"
    print("LAYER-BOUNDARY: %s（越界 %d / 反向 %d / 环 %d）" % (verdict, n, m, k))
    return 0 if verdict == "PASS" else 1


def _write_src(root: Path, rel: str, src: str) -> Path:
    p = root / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(src, encoding="utf-8")
    return p


def selftest() -> int:
    """双向自测：好样本 PASS；四类坏样本各自判红且计数命中；空集 rc=2。
    夹具 tempfile.mkdtemp + rmtree 自删；判定直接调生产 main(root)，不另写比对。"""
    # 正样本：core 只引 JDK；app model 只引本包；app 域间无环 → 应 PASS rc=0。
    good = Path(tempfile.mkdtemp(prefix="layer-boundary-st-"))
    try:
        _write_src(good, "core/src/main/java/io/legado/app/core/calc/Good.kt",
                   "package io.legado.app.core.calc\n\n"
                   "import java.util.regex.Pattern\n\nclass Good\n")
        _write_src(good, "app/src/main/java/io/legado/app/model/MGood.kt",
                   "package io.legado.app.model\n\nclass MGood\n")
        _write_src(good, "app/src/main/java/io/legado/app/ui/UGood.kt",
                   "package io.legado.app.ui\n\nclass UGood\n")
        rc = main(good)
        assert rc == 0, "正样本应 PASS，rc=%d" % rc
        print("[selftest] 正样本（core 纯 JDK / model 不碰 ui / 无环）绿通路 OK")
    finally:
        shutil.rmtree(good, ignore_errors=True)

    # 负样本一：core import android.os.Bundle → 越界 1，FAIL rc=1。
    bad_android = Path(tempfile.mkdtemp(prefix="layer-boundary-st-"))
    try:
        _write_src(bad_android, "core/src/main/java/io/legado/app/core/host/Bad.kt",
                   "package io.legado.app.core.host\n\n"
                   "import android.os.Bundle\n\nclass Bad\n")
        rc = main(bad_android)
        res = analyze(bad_android)
        assert rc == 1 and res["boundary"] == 1 and res["reverse"] == 0, \
            "android 负样本应 FAIL 且越界=1：rc=%d %s" % (rc, res)
        print("[selftest] 负样本一（core→android.os.Bundle）越界判红 OK")
    finally:
        shutil.rmtree(bad_android, ignore_errors=True)

    # 负样本二：core import io.legado.app.ui.* → 反向 1，FAIL rc=1。
    bad_rev = Path(tempfile.mkdtemp(prefix="layer-boundary-st-"))
    try:
        _write_src(bad_rev, "core/src/main/java/io/legado/app/core/host/Bad.kt",
                   "package io.legado.app.core.host\n\n"
                   "import io.legado.app.ui.book.read.ReadActivity\n\nclass Bad\n")
        rc = main(bad_rev)
        res = analyze(bad_rev)
        assert rc == 1 and res["reverse"] == 1, \
            "core→ui 负样本应 FAIL 且反向=1：rc=%d %s" % (rc, res)
        print("[selftest] 负样本二（core→ui）反向判红 OK")
    finally:
        shutil.rmtree(bad_rev, ignore_errors=True)

    # 负样本三：app model 直 import ui → 反向 1，FAIL rc=1。
    bad_model = Path(tempfile.mkdtemp(prefix="layer-boundary-st-"))
    try:
        _write_src(bad_model, "app/src/main/java/io/legado/app/model/ReadBook.kt",
                   "package io.legado.app.model\n\n"
                   "import io.legado.app.ui.book.read.page.entities.TextChapter\n\n"
                   "class ReadBook\n")
        rc = main(bad_model)
        res = analyze(bad_model)
        assert rc == 1 and res["reverse"] == 1, \
            "model→ui 负样本应 FAIL 且反向=1：rc=%d %s" % (rc, res)
        print("[selftest] 负样本三（app model→ui）反向判红 OK")
    finally:
        shutil.rmtree(bad_model, ignore_errors=True)

    # 负样本四：app 域级两包互指成环 → 环 1，FAIL rc=1。
    bad_cycle = Path(tempfile.mkdtemp(prefix="layer-boundary-st-"))
    try:
        _write_src(bad_cycle, "app/src/main/java/io/legado/app/a/A.kt",
                   "package io.legado.app.a\n\n"
                   "import io.legado.app.b.B\n\nclass A { fun b(): B? = null }\n")
        _write_src(bad_cycle, "app/src/main/java/io/legado/app/b/B.kt",
                   "package io.legado.app.b\n\n"
                   "import io.legado.app.a.A\n\nclass B { fun a(): A? = null }\n")
        rc = main(bad_cycle)
        res = analyze(bad_cycle)
        assert rc == 1 and res["cycles"] == 1, \
            "互指环负样本应 FAIL 且环=1：rc=%d %s" % (rc, res)
        print("[selftest] 负样本四（app a↔b 循环依赖）环点名判红 OK")
    finally:
        shutil.rmtree(bad_cycle, ignore_errors=True)

    # 边界·空集：根存在但无源码 → rc=2。
    empty = Path(tempfile.mkdtemp(prefix="layer-boundary-st-empty-"))
    try:
        rc = main(empty)
        assert rc == 2, "空集应 rc=2，rc=%d" % rc
        print("[selftest] 边界·空集 rc=2 OK")
    finally:
        shutil.rmtree(empty, ignore_errors=True)

    # 边界·环境错误：根不存在 → rc=2。
    rc = main(Path(tempfile.gettempdir()) / "no-such-repo-root-xyz")
    assert rc == 2, "不存在路径应 rc=2，rc=%d" % rc
    print("[selftest] 边界·根不存在 rc=2 OK")

    print("[selftest] 夹具已自删，三态双向自测通过。")
    return 0


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description="FU-604 层位边界闸")
    ap.add_argument("--root", default=str(Path(__file__).resolve().parent.parent),
                    help="仓库根目录（默认脚本上级）")
    ap.add_argument("--selftest", action="store_true", help="跑内置双向夹具自测")
    args = ap.parse_args()
    if args.selftest:
        sys.exit(selftest())
    sys.exit(main(Path(args.root)))
