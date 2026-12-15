#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""测试反引号方法名 JVM 非法字符守门（编译前静态扫描，不装 JDK/Gradle）。

背景（历史返工回源）：
  Kotlin 允许 ``fun `带空格 名字`()`` 写法，但反引号方法名里出现 JVM 方法名不允许
  的字符时，本地不扫、要等到云端 Kotlin 编译才炸，已连续 4 次返工：
    - MOTION400：方法名 ``..``（句点）
    - AUDIO1TRACK：方法名 ``assets/sfx``（斜杠）
    - GUARDCARD：方法名 ``drawables.xml``（句点）
    - GUARDPERF：方法名 ``切片08:9``（冒号）
  本闸在编译器之前扫测试源码文本，先给出 ``file:line: 方法名`` 的清晰清单，
  云端编译门禁保留为兜底重复闸，不再当第一道发现者。

判据（非法字符集）：
  JVM 未限定方法名不允许 ``. ; [ ] / < >``（JVMS §4.2.2），加上本仓实测踩过、
  Kotlin 编译器同样拒收的 ``:``、``\\``，合计：``. : ; [ ] / \\ < >``。
  反引号名里的空格、中文、数字、``$``、下划线均合法，不在此列。

扫描范围：
  仓内各模块 ``<module>/src/test/**/*.kt``；``archive/`` 下为历史草稿快照，
  不进 settings.gradle 编译，排除以避免归档噪音。

退出码：
  0 合规；1 命中非法字符；3 环境错误（仓根缺失 / 空扫——一条测试 kt 都没读到，
  属扫描面异常，按中性失败处理，不冒充 PASS）。
用法：
  python3 data_scripts/check-test-method-name.py [--root <仓根>]
  python3 data_scripts/check-test-method-name.py --selftest
"""
import argparse
import re
import sys
import tempfile
from pathlib import Path

# 非法字符：顺序仅用于报告展示。注意反斜杠在 Python 字面量里转义一次。
ILLEGAL_CHARS = [".", ":", ";", "[", "]", "/", "\\", "<", ">"]
ILLEGAL_SET = set(ILLEGAL_CHARS)

# 反引号方法声明：``fun `名字`(``，允许 fun 前有修饰符（private/suspend/...）。
FUN_RE = re.compile(r"fun\s+`([^`]*)`\s*\(")
# 双引号字符串字面量（含转义引号），先挖空以免串内反引号/斜杠被当成代码。
STRING_RE = re.compile(r'"(?:\\.|[^"\\])*"')
# 行尾 // 注释；挖空字符串之后再剥，避免串内 // 被误判注释。
LINE_COMMENT_RE = re.compile(r"//.*$")

TEST_PATH_RE = re.compile(r"/src/test/.*\.kt$")
ARCHIVE_PREFIX = "archive/"


def find_test_kt(root: Path) -> list[Path]:
    """枚举仓内测试 kt 文件；排除 archive/ 草稿快照。"""
    out: list[Path] = []
    for kt in root.rglob("*.kt"):
        rel = kt.relative_to(root).as_posix()
        if rel.startswith(ARCHIVE_PREFIX):
            continue
        if TEST_PATH_RE.search(rel):
            out.append(kt)
    return sorted(out)


def scan_file(path: Path, root: Path) -> list[dict]:
    """单文件扫描，产出命中条目：file / line / name / bad（非法字符集合）。"""
    hits: list[dict] = []
    rel = path.relative_to(root).as_posix()
    try:
        lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError as e:
        print("WARN: 读取失败 %s（%s），跳过" % (rel, e), file=sys.stderr)
        return hits
    for lineno, line in enumerate(lines, 1):
        stripped = line.strip()
        # 整行注释：// 行、KDoc 续行 *、块注释开头 /*
        if stripped.startswith("//") or stripped.startswith("*") or stripped.startswith("/*"):
            continue
        code = STRING_RE.sub('""', line)
        code = LINE_COMMENT_RE.sub("", code)
        m = FUN_RE.search(code)
        if not m:
            continue
        name = m.group(1)
        bad = sorted({c for c in name if c in ILLEGAL_SET}, key=ILLEGAL_CHARS.index)
        if bad:
            hits.append({"file": rel, "line": lineno, "name": name, "bad": bad})
    return hits


def scan(root: Path) -> tuple[list[dict], int]:
    """返回（命中清单，扫描到的测试文件数）。"""
    files = find_test_kt(root)
    hits: list[dict] = []
    for kt in files:
        hits += scan_file(kt, root)
    return hits, len(files)


def report(hits: list[dict], scanned: int) -> int:
    if scanned == 0:
        print("TEST-NAME-GUARD: ENV（空扫：未读到任何测试 kt 文件，扫描面异常，UNVERIFIED）")
        return 3
    if hits:
        print("TEST-NAME-GUARD: FAIL（%d 个反引号方法名含 JVM 非法字符；扫描测试文件 %d）"
              % (len(hits), scanned))
        for h in hits:
            print("  %s:%d  `%s`  非法字符=%s" % (h["file"], h["line"], h["name"], "".join(h["bad"])))
        print("口径：反引号方法名不允许 %s；改名去掉这些字符（空格/中文/数字/$/下划线合法）。"
              % " ".join(ILLEGAL_CHARS))
        return 1
    print("TEST-NAME-GUARD: PASS（%d 个测试文件，反引号方法名无 JVM 非法字符）" % scanned)
    return 0


def selftest() -> int:
    """双向自测：
      A 干净树：空格/中文/数字/$ 命名 + 注释/串内非法样例 → 0 命中，PASS；
      B 脏树：9 类非法字符逐个造夹具 → 全部判红，清单带 file:line 与字符；
      C 空仓根：空扫 → 退出码 3，不冒充 PASS。
    夹具 tempfile 自删，判定走生产 scan()/report()。"""
    tmp = Path(tempfile.mkdtemp(prefix="test-name-guard-selftest-"))
    try:
        # A：干净树（含合法样例 + 注释/字符串里的非法样例，不得误报）
        clean = tmp / "app/src/test/java/x"
        clean.mkdir(parents=True)
        (clean / "CleanTest.kt").write_text(
            "package x\n"
            "// fun `a/b`()  ← 整行注释，不得命中\n"
            "/* fun `a:b`() 块注释开头 */\n"
            "class CleanTest {\n"
            "    fun `普通 中文 名字 123`() {}\n"
            "    fun `price is $amount`() {}\n"
            "    fun `normalName`() {}\n"
            "    fun `underscore_name`() {}\n"
            "    fun talk() { println(\"fun `x/y`() 串内不命中\") }\n"
            "}\n",
            encoding="utf-8")
        clean_hits, clean_n = scan(tmp)
        assert clean_n == 1, "干净树应扫到 1 个测试文件，实际 %d" % clean_n
        assert clean_hits == [], "干净树不应命中：%s" % clean_hits
        assert report(clean_hits, clean_n) == 0, "干净树应 PASS"
        print("[selftest] A 干净树 PASS：空格/中文/数字/$ 合法；注释与串内样例不误报")

        # B：脏树——9 类非法字符逐个造声明
        bad = tmp / "core/src/test/java/y"
        bad.mkdir(parents=True)
        (bad / "BadTest.kt").write_text(
            "package y\n"
            "class BadTest {\n"
            "    fun `assets/sfx`() {}\n"      # /
            "    fun `切片08:9`() {}\n"       # :
            "    fun `drawables.xml`() {}\n"  # .
            "    fun `a[b]c`() {}\n"          # [ ]
            "    fun `a;b`() {}\n"            # ;
            "    fun `a\\b`() {}\n"            # \
            "    fun `a<b>c`() {}\n"          # < >
            "    fun `..`() {}\n"             # . .
            "}\n",
            encoding="utf-8")
        bad_hits, bad_n = scan(tmp)
        # A 的 CleanTest + B 的 BadTest
        assert bad_n == 2, "脏树应扫到 2 个测试文件，实际 %d" % bad_n
        assert len(bad_hits) == 8, "脏树应命中 8 条声明，实际 %d：%s" % (len(bad_hits), bad_hits)
        by_name = {h["name"]: "".join(h["bad"]) for h in bad_hits}
        assert by_name["assets/sfx"] == "/", by_name
        assert by_name["切片08:9"] == ":", by_name
        assert by_name["drawables.xml"] == ".", by_name
        assert by_name["a[b]c"] == "[]", by_name
        assert by_name["a;b"] == ";", by_name
        assert by_name["a\\b"] == "\\", by_name
        assert by_name["a<b>c"] == "<>", by_name
        assert by_name[".."] == ".", by_name
        assert report(bad_hits, bad_n) == 1, "脏树应 FAIL"
        print("[selftest] B 脏树 FAIL：9 类非法字符逐条判红，清单带 file:line 与字符")

        # C：空仓根 → 空扫退出码 3
        empty = Path(tempfile.mkdtemp(prefix="test-name-guard-empty-"))
        empty_hits, empty_n = scan(empty)
        assert empty_n == 0 and report(empty_hits, empty_n) == 3, "空扫应返回 3"
        print("[selftest] C 空扫 ENV=3：无测试文件不冒充 PASS")

        import shutil
        shutil.rmtree(empty, ignore_errors=True)
        print("SELFTEST: PASS（干净树放行 / 脏树判红 / 空扫 ENV=3 / 注释串内不误报）")
        return 0
    finally:
        import shutil
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description="测试反引号方法名 JVM 非法字符守门")
    ap.add_argument("--root", default=str(Path(__file__).resolve().parent.parent),
                    help="仓根（默认脚本上级目录）")
    ap.add_argument("--selftest", action="store_true")
    args = ap.parse_args(argv)

    if args.selftest:
        return selftest()

    root = Path(args.root)
    if not root.is_dir():
        print("TEST-NAME-GUARD: ENV（仓根缺失，UNVERIFIED：%s）" % root)
        return 3
    try:
        hits, scanned = scan(root)
    except OSError as e:
        print("TEST-NAME-GUARD: ENV（扫描异常，UNVERIFIED：%s）" % e)
        return 3
    return report(hits, scanned)


if __name__ == "__main__":
    sys.exit(main())
