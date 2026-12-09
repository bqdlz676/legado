#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""排除资产直读门禁：拦截源码里直读 `ignoreAssetsPattern` 已排除出 APK 的 assets 路径。

背景（回源 `app/build.gradle` 的 `androidResources.ignoreAssetsPattern` 注释）：
大语料/台账/词表不进 APK，改走按需安装的数据包；运行侧统一由
`io.legado.app.help.data.DataAssets`「包优先、内置回落」收口，缺失返 null 不抛。
若源码里有人绕过门面直接 `assets.open("被排除路径")`，运行时会在该设备上抛
FileNotFoundException；本闸在静态期把这类直读拦下来。

判据分级（照 aapt 的匹配口径：目录按首段匹配，文件按 basename 匹配）：
  ERR（退出码 1）：字符串字面量命中排除目录（首段 ∈ 排除目录集合）或排除文件
    （basename ∈ 排除文件集合）；插值串只要静态前缀首段/静态后缀 basename 命中，
    同样判 ERR——不允许靠拼接把排除项漏成 PASS。
  WARN（不判红，列清单待人工复核）：参数是未引号的变量/表达式，或顶层路径段本身
    是插值变量，静态无法判定。允许误报为 WARN，不允许漏报为 PASS。
  其余：静态可判且未命中 → 忽略，不进报告。

白名单：`app/src/main/java/io/legado/app/help/data/` 下是门面自身实现
（BuiltinAssetSource / DataAssets / FilePackDisk），它们本来就要碰底层 assets，
不算违规，整目录跳过。

排除清单单一来源：从 `app/build.gradle` 源码解析 `ignoreAssetsPattern` 字符串拼接
（`:` 分隔），脚本内不硬编码一份副本；gradle 里清单变了本闸自动跟随。

输出：每条一行 `LEVEL|file:line|literal|命中的排除项/原因`，末尾统计行。
退出码：0 无 ERR；1 存在 ERR；3 环境错误（build.gradle 缺失等）。

用法：
  python3 data_scripts/check-assets-gate.py [--root <仓根>]
  python3 data_scripts/check-assets-gate.py --selftest
"""
import argparse
import os
import re
import shutil
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BUILD_GRADLE = Path("app/build.gradle")
MAIN_SRC = Path("app/src/main/java")
# 门面目录：白名单，整目录跳过（它就是干底层 assets 读取的）。
WHITELIST_DIR = Path("app/src/main/java/io/legado/app/help/data")

# 匹配 `assets.open(` / `assets.list(` 调用起点。
CALL_RE = re.compile(r"assets\.(open|list)\(\s*")
# 双引号 Kotlin 字符串字面量（含基础转义）。
STRING_RE = re.compile(r'"((?:\\.|[^"\\])*)"')


class GateEnvError(Exception):
    """环境不可验：build.gradle 缺失/解析不到排除清单。"""


def parse_excluded(root: Path) -> tuple[set[str], set[str]]:
    """从 build.gradle 解析 `ignoreAssetsPattern`，返回 (排除目录集合, 排除文件集合)。

    目录/文件按条目是否含 `.` 区分：目录名不含扩展名，排除文件带扩展名
    （如 `books` 是目录，`person.txt` 是文件）。
    """
    gradle_path = root / BUILD_GRADLE
    if not gradle_path.is_file():
        raise GateEnvError("build.gradle 缺失：%s" % gradle_path)
    text = gradle_path.read_text(encoding="utf-8", errors="replace")
    m = re.search(r"ignoreAssetsPattern\s*=\s*", text)
    if not m:
        raise GateEnvError("build.gradle 未找到 ignoreAssetsPattern 赋值")
    rest = text[m.end():]
    # 语句以多行字符串拼接延续，直到下一个行首闭合大括号（androidResources 块尾）。
    end = re.search(r"\n\s*\}", rest)
    stmt = rest[:end.start()] if end else rest
    literals = re.findall(r'"((?:\\.|[^"\\])*)"', stmt)
    raw = "".join(literals)
    entries = [item for item in raw.split(":") if item]
    if not entries:
        raise GateEnvError("ignoreAssetsPattern 解析出空清单")
    dirs = {item for item in entries if "." not in item}
    files = {item for item in entries if "." in item}
    return dirs, files


def classify(literal: str, dirs: set[str], files: set[str]) -> tuple[str | None, str]:
    """对单个字面量判级。返回 (level, hit)；level ∈ ERR/WARN/None。"""
    segments = literal.split("/")
    first = segments[0] if segments else ""
    base = os.path.basename(literal.rstrip("/")) or first
    if "$" not in literal:
        # 纯静态字面量：目录按首段、文件按 basename 匹配。
        if first in dirs:
            return "ERR", "排除目录 %s" % first
        if base in files:
            return "ERR", "排除文件 %s" % base
        return None, ""

    # 插值串：静态可判的前缀首段 / 后缀 basename 照常拦；动态段才转 WARN。
    first_dynamic = "$" in first
    base_dynamic = "$" in base
    if not first_dynamic and first in dirs:
        return "ERR", "排除目录 %s（插值前缀）" % first
    if not base_dynamic and base in files:
        return "ERR", "排除文件 %s（插值后缀）" % base
    if first_dynamic:
        return "WARN", "顶层路径段为动态变量，无法静态判定"
    # 静态前缀干净、仅尾部段插值：首段与 basename 都不可判为排除项，按放行处理。
    return None, ""


def scan_file(path: Path, rel_root: Path, dirs: set[str], files: set[str]) -> list[dict]:
    hits: list[dict] = []
    rel = path.relative_to(rel_root).as_posix()
    if rel.startswith(WHITELIST_DIR.as_posix()):
        return hits
    lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    for lineno, line in enumerate(lines, 1):
        stripped = line.strip()
        if stripped.startswith("//") or stripped.startswith("*") or stripped.startswith("/*"):
            continue
        for m in CALL_RE.finditer(line):
            rest = line[m.end():]
            sm = STRING_RE.match(rest)
            if sm:
                literal = sm.group(1).replace('\\"', '"').replace("\\\\", "\\")
                # `${File.separator}` / `$File.separator` 是分隔符常量不是路径变量，
                # 先归一化成 "/" 再分段，避免把静态路径误判成动态段。
                literal = re.sub(r"\$\{?File\.separator\}?", "/", literal)
                level, hit = classify(literal, dirs, files)
                arg_repr = literal
            else:
                # 未引号参数：变量/表达式，静态无法判定 → WARN，列出供人工复核。
                literal = rest.split(")", 1)[0].strip()
                level, hit = "WARN", "参数为动态表达式，无法静态判定"
                arg_repr = literal
            if level is None:
                continue
            hits.append({
                "level": level,
                "file": rel,
                "line": lineno,
                "literal": arg_repr,
                "hit": hit,
            })
    return hits


def scan(root: Path) -> list[dict]:
    src = root / MAIN_SRC
    if not src.is_dir():
        raise GateEnvError("源码根不存在：%s" % src)
    dirs, files = parse_excluded(root)
    out: list[dict] = []
    for kt in src.rglob("*.kt"):
        out += scan_file(kt, root, dirs, files)
    return out


def report(hits: list[dict]) -> int:
    errs = [h for h in hits if h["level"] == "ERR"]
    warns = [h for h in hits if h["level"] == "WARN"]
    for h in errs + warns:
        print("%s|%s:%d|%s|%s" % (h["level"], h["file"], h["line"], h["literal"], h["hit"]))
    if errs:
        print("ASSETS-GATE: FAIL（ERR %d / WARN %d；命中 ignoreAssetsPattern 排除项）"
              % (len(errs), len(warns)))
        return 1
    print("ASSETS-GATE: PASS（ERR 0 / WARN %d；WARN 为待人工复核的动态路径）" % len(warns))
    return 0


def selftest() -> int:
    """三态夹具自测：ERR 命中目录/文件/插值前缀、WARN 动态表达式、PASS 干净路径、
    白名单门面整目录跳过；并断言排除清单确实从假 build.gradle 解析（非硬编码）。"""
    tmp = Path(tempfile.mkdtemp(prefix="assets-gate-selftest-"))
    try:
        gradle = (tmp / BUILD_GRADLE)
        gradle.parent.mkdir(parents=True)
        gradle.write_text(
            "androidResources {\n"
            '    ignoreAssetsPattern = "books:map:person.txt:allusion.txt"\n'
            "}\n", encoding="utf-8")
        base = tmp / MAIN_SRC
        (base / "io/legado/app/web/mcp").mkdir(parents=True)
        (base / WHITELIST_DIR.relative_to(MAIN_SRC)).mkdir(parents=True)

        # A：静态排除目录 → ERR
        (base / "io/legado/app/web/mcp/A.kt").write_text(
            "package x\nfun f() = appCtx.assets.open(\"books/intro.txt\")\n",
            encoding="utf-8")
        # B：根级排除文件 → ERR
        (base / "io/legado/app/web/mcp/B.kt").write_text(
            "package x\nfun f() = appCtx.assets.open(\"person.txt\")\n",
            encoding="utf-8")
        # C：未引号动态表达式 → WARN
        (base / "io/legado/app/web/mcp/C.kt").write_text(
            "package x\nfun f(p: String) = appCtx.assets.list(p)\n",
            encoding="utf-8")
        # D：干净静态路径 → PASS（不进报告）
        (base / "io/legado/app/web/mcp/D.kt").write_text(
            "package x\nfun f() = appCtx.assets.open(\"web/help/md/appHelp.md\")\n",
            encoding="utf-8")
        # E：插值前缀命中排除目录 → ERR
        (base / "io/legado/app/web/mcp/E.kt").write_text(
            "package x\nfun f(r: String) = appCtx.assets.open(\"map/$r.json\")\n",
            encoding="utf-8")
        # W：白名单门面内直读排除目录 → 整目录跳过，不进报告
        (base / WHITELIST_DIR.relative_to(MAIN_SRC) / "DataAssets.kt").write_text(
            "package x\nfun f() = assets.open(\"people/x.txt\")\n",
            encoding="utf-8")

        dirs, files = parse_excluded(tmp)
        assert dirs == {"books", "map"}, "目录集合应来自 gradle 源码：%s" % dirs
        assert files == {"person.txt", "allusion.txt"}, "文件集合应来自 gradle 源码：%s" % files

        hits = scan(tmp)
        errs = [h for h in hits if h["level"] == "ERR"]
        warns = [h for h in hits if h["level"] == "WARN"]
        err_files = {h["file"] for h in errs}
        assert len(errs) == 3, "ERR 应为 A/B/E 三条：%s" % hits
        assert err_files == {
            "app/src/main/java/io/legado/app/web/mcp/A.kt",
            "app/src/main/java/io/legado/app/web/mcp/B.kt",
            "app/src/main/java/io/legado/app/web/mcp/E.kt",
        }, "ERR 命中文件不符：%s" % err_files
        assert len(warns) == 1 and "C.kt" in warns[0]["file"], "WARN 应为 C：%s" % hits
        assert not any("DataAssets.kt" in h["file"] for h in hits), "白名单门面不应进报告：%s" % hits
        assert report(hits) == 1, "存在 ERR 时应退出码 1"
        print("[selftest] ERR 目录/文件/插值前缀判红；WARN 动态表达式；白名单跳过；"
              "清单解析自 gradle 源码 OK")

        # 干净树：无命中 → report 通路退出码 0。
        clean = Path(tempfile.mkdtemp(prefix="assets-gate-clean-"))
        (clean / BUILD_GRADLE).parent.mkdir(parents=True, exist_ok=True)
        (clean / BUILD_GRADLE).write_text(
            'ignoreAssetsPattern = "books:person.txt"\n', encoding="utf-8")
        (clean / MAIN_SRC / "io/legado/app").mkdir(parents=True)
        (clean / MAIN_SRC / "io/legado/app/Plain.kt").write_text(
            "package x\n", encoding="utf-8")
        assert report(scan(clean)) == 0, "干净树应 PASS"
        shutil.rmtree(clean, ignore_errors=True)
        print("[selftest] 干净树 PASS 通路 OK")
        print("SELFTEST: PASS（ERR/WARN/PASS 三态 + 白名单 + 源码驱动解析）")
        return 0
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description="排除资产直读静态门禁")
    ap.add_argument("--root", default=str(ROOT), help="仓根（默认脚本上级目录）")
    ap.add_argument("--selftest", action="store_true")
    args = ap.parse_args(argv)

    if args.selftest:
        return selftest()
    try:
        hits = scan(Path(args.root))
    except GateEnvError as e:
        print("ASSETS-GATE: ENV（%s）" % e)
        return 3
    return report(hits)


if __name__ == "__main__":
    sys.exit(main())
