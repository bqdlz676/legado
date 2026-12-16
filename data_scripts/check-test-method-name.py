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
  仓内各模块 ``<module>/src/test/**/*.kt`` 与 ``*.kts``；``archive/`` 下为历史
  草稿快照，不进 settings.gradle 编译，排除以避免归档噪音。
  声明形态覆盖单行 ``fun `名字`()`` 与跨多行（注解 / fun / 名 / 左括号之间换行）。

退出码：
  0 合规；1 命中非法字符；3 环境错误（仓根缺失 / 空扫——一条测试 kt/kts 都没读到，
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
# 空白位显式列换行符：fun 与名之间、名与左括号之间都允许跨多行；匹配在逐行剥除
# 注释/字符串后的整文件缓冲上跑，行号锚到反引号名所在行。
FUN_RE = re.compile(r"fun[ \t\r\n]+`([^`]*)`[ \t\r\n]*\(")
# 双引号字符串字面量（含转义引号），先挖空以免串内反引号/斜杠被当成代码。
STRING_RE = re.compile(r'"(?:\\.|[^"\\])*"')
# 行尾 // 注释；挖空字符串之后再剥，避免串内 // 被误判注释。
LINE_COMMENT_RE = re.compile(r"//.*$")

TEST_PATH_RE = re.compile(r"/src/test/.*\.kts?$")
ARCHIVE_PREFIX = "archive/"

# 扫描后缀：.kt 为 Kotlin 源码，.kts 为 Kotlin 脚本（测试脚本同样由编译器兜底）。
TEST_SUFFIXES = ("*.kt", "*.kts")


def find_test_kt(root: Path) -> list[Path]:
    """枚举仓内测试 kt/kts 文件；排除 archive/ 草稿快照。"""
    out: list[Path] = []
    for pattern in TEST_SUFFIXES:
        for path in root.rglob(pattern):
            rel = path.relative_to(root).as_posix()
            if rel.startswith(ARCHIVE_PREFIX):
                continue
            if TEST_PATH_RE.search(rel):
                out.append(path)
    return sorted(set(out))


def scan_file(path: Path, root: Path) -> list[dict]:
    """单文件扫描，产出命中条目：file / line / name / bad（非法字符集合）。"""
    hits: list[dict] = []
    rel = path.relative_to(root).as_posix()
    try:
        lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError as e:
        print("WARN: 读取失败 %s（%s），跳过" % (rel, e), file=sys.stderr)
        return hits
    # 逐行剥除整行注释 / 字符串 / 行尾注释（口径与原逐行扫描一致），保留行位供
    # 行号映射；剥完在整文件缓冲上匹配，以覆盖 fun / 名 / 括号之间换行的声明形态。
    code_lines: list[str] = []
    for line in lines:
        stripped = line.strip()
        # 整行注释：// 行、KDoc 续行 *、块注释开头 /*
        if stripped.startswith("//") or stripped.startswith("*") or stripped.startswith("/*"):
            code_lines.append("")
            continue
        code = STRING_RE.sub('""', line)
        code = LINE_COMMENT_RE.sub("", code)
        code_lines.append(code)
    text = "\n".join(code_lines)
    for m in FUN_RE.finditer(text):
        name = m.group(1)
        bad = sorted({c for c in name if c in ILLEGAL_SET}, key=ILLEGAL_CHARS.index)
        if not bad:
            continue
        # 行号锚到反引号名起始行；fun 与名同行时与旧逐行口径一致。
        lineno = text.count("\n", 0, m.start(1)) + 1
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
        print("TEST-NAME-GUARD: ENV（空扫：未读到任何测试 kt/kts 文件，扫描面异常，UNVERIFIED）")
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
      A 干净树：空格/中文/数字/$ 命名 + 注释/串内非法样例 + 合法 .kts + 合法多行
      声明 → 0 命中，PASS；
      B 脏树：9 类非法字符逐个造夹具 + 脏 .kts + 跨多行声明 → 全部判红，清单带
      file:line 与字符；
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
            "    fun\n"
            "        `普通 多行 合法名 123`\n"
            "        () {}\n"
            "}\n",
            encoding="utf-8")
        # 合法 .kts：单行合法名 + 跨多行合法声明，不得命中
        (clean / "CleanScript.kts").write_text(
            "package x\n"
            "fun `脚本 合法 名字 123`() {}\n"
            "fun\n"
            "    `脚本 多行 合法名`\n"
            "    () {}\n",
            encoding="utf-8")
        clean_hits, clean_n = scan(tmp)
        assert clean_n == 2, "干净树应扫到 2 个测试文件，实际 %d" % clean_n
        assert clean_hits == [], "干净树不应命中：%s" % clean_hits
        assert report(clean_hits, clean_n) == 0, "干净树应 PASS"
        print("[selftest] A 干净树 PASS：空格/中文/数字/$ 合法；注释与串内样例不误报；.kts 与多行声明放行")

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
        # 脏 .kts：非法斜杠，必须判红并给行号（名内不带句点，隔离斜杠口径）
        (bad / "BadScript.kts").write_text(
            "package y\n"
            "// kts 脏名：斜杠\n"
            "fun `assets/sfx 脚本`() {}\n",
            encoding="utf-8")
        # 跨多行脏声明：形态一注解换行 + fun/名换行；形态二名后换行
        (bad / "MultilineTest.kt").write_text(
            "package y\n"
            "// 形态一：注解换行，fun 与名之间换行\n"
            "@Test\n"
            "fun\n"
            "    `切片08:9 多行注解`\n"
            "    () {}\n"
            "// 形态二：名后换行\n"
            "fun `a/b 名后换行`\n"
            "    () {}\n",
            encoding="utf-8")
        bad_hits, bad_n = scan(tmp)
        # 干净树 2 个 + 脏树 3 个 = 5 个测试文件
        assert bad_n == 5, "脏树应扫到 5 个测试文件，实际 %d" % bad_n
        assert len(bad_hits) == 11, "脏树应命中 11 条声明，实际 %d：%s" % (len(bad_hits), bad_hits)
        by_name = {h["name"]: "".join(h["bad"]) for h in bad_hits}
        assert by_name["assets/sfx"] == "/", by_name
        assert by_name["切片08:9"] == ":", by_name
        assert by_name["drawables.xml"] == ".", by_name
        assert by_name["a[b]c"] == "[]", by_name
        assert by_name["a;b"] == ";", by_name
        assert by_name["a\\b"] == "\\", by_name
        assert by_name["a<b>c"] == "<>", by_name
        assert by_name[".."] == ".", by_name
        assert by_name["assets/sfx 脚本"] == "/", by_name
        assert by_name["切片08:9 多行注解"] == ":", by_name
        assert by_name["a/b 名后换行"] == "/", by_name
        # 行号锚点：脏 .kts 第 3 行；多行形态一名在第 5 行；形态二名在第 8 行
        kts_hit = next(h for h in bad_hits if h["file"].endswith(".kts"))
        assert kts_hit["line"] == 3, kts_hit
        ml1 = next(h for h in bad_hits if h["name"] == "切片08:9 多行注解")
        assert ml1["line"] == 5, ml1
        ml2 = next(h for h in bad_hits if h["name"] == "a/b 名后换行")
        assert ml2["line"] == 8, ml2
        assert report(bad_hits, bad_n) == 1, "脏树应 FAIL"
        print("[selftest] B 脏树 FAIL：9 类非法字符 + 脏 .kts + 多行声明逐条判红，清单带 file:line 与字符")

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
