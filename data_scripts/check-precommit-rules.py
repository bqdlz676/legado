#!/usr/bin/env python3
"""提交前秒级预检：只查"必然编译不过"的形态，不查风格、不查语义。

为什么要有这个脚本：一次 CI 全量编译 8~9 分钟，而 12-08 那轮 611 条编译错里
有相当一部分属于"看一眼就知道"的形态错，没必要付一次 CI 去买答案。

零误报原则（硬约束）：宁漏不误。误报一次，人就会习惯性跳过这个脚本。
判据来源：core/src 现在能编译通过，所以在这个目录下命中任何一条都算误报；
脚本在 core/src 上必须输出 0 命中，才允许接进提交钩子。

用法：python3 data_scripts/check-precommit-rules.py [路径...]（默认 core/src app/src）
退出码：0 无命中；1 有命中。
"""

import os
import re
import sys

# 规则一：反引号函数名里的非法字符。Kotlin 反引号标识符禁用 . ; [ ] / < > : \
# 为什么保留：这是 12-08 那轮里最典型的一类（25+ 条），正则判定精确、无误报。
RULE_BACKTICK = re.compile(r"fun\s+`[^`\n]*[.;\[\]/<>:\\][^`\n]*`")

# 规则二：fun 后跟含空格且未加反引号的名字，例如 `fun four marks on same spot(`。
# 为什么保留：语法级硬错，判定精确。判据只需"fun 后面紧跟两个以上标识符"——
# 正常声明是 `fun name(`，`(` 紧贴名字；一旦出现空格分隔的第二个词，就是忘加反引号。
RULE_FUN_SPACE = re.compile(r"\bfun\s+(?!interface\b)[A-Za-z_]\w*\s+[A-Za-z_]\w*")

# 规则三：const val 出现在函数体或普通 class/interface 体内。
# const 只允许放顶层、object、companion object 里；放错位置是硬错，
# 但反向判定需要"知道当前在哪个作用域"，所以用一个轻量的花括号作用域栈，
# 而不是缩进猜测——缩进猜测会把 companion object 里的常量全部误报（实测 10869 处）。
RULE_CONST = re.compile(r"^\s*const\s+val\s+[A-Za-z_][A-Za-z0-9_]*")

SCOPE_OPEN = [
    (re.compile(r"\bcompanion\s+object\b"), "object"),
    (re.compile(r"\bobject\b"), "object"),
    (re.compile(r"\binterface\b"), "class"),
    (re.compile(r"\bclass\b"), "class"),
    (re.compile(r"\bfun\b"), "fun"),
    (re.compile(r"^\s*(init|constructor)\b"), "fun"),
]

DEFAULT_ROOTS = ["core/src", "app/src"]
SKIP_DIRS = {".git", "build", ".gradle", ".idea"}


def strip_code(line):
    """去掉行尾注释与字符串字面量，只留结构字符，避免字符串里的 { } 干扰作用域判断。"""
    out = []
    in_str = False
    in_chr = False
    i = 0
    while i < len(line):
        ch = line[i]
        if in_str:
            if ch == "\\":
                i += 2
                continue
            if ch == '"':
                in_str = False
            i += 1
            continue
        if in_chr:
            if ch == "\\":
                i += 2
                continue
            if ch == "'":
                in_chr = False
            i += 1
            continue
        if ch == '"':
            in_str = True
            i += 1
            continue
        if ch == "'":
            in_chr = True
            i += 1
            continue
        if ch == "/" and i + 1 < len(line) and line[i + 1] == "/":
            break
        out.append(ch)
        i += 1
    return "".join(out)


def classify(code):
    for rx, kind in SCOPE_OPEN:
        if rx.search(code):
            return kind
    return "block"


def iter_kt(roots):
    for root in roots:
        if os.path.isfile(root):
            yield root
            continue
        for dirpath, dirnames, filenames in os.walk(root):
            dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
            for name in filenames:
                if name.endswith(".kt"):
                    yield os.path.join(dirpath, name)


def check_file(path, report):
    stack = []  # [(depth, kind)]
    depth = 0
    with open(path, encoding="utf-8", errors="replace") as fh:
        for no, raw in enumerate(fh, 1):
            code = strip_code(raw)
            if RULE_BACKTICK.search(raw):
                report.append((path, no, "backtick-illegal",
                               "反引号函数名含 . ; [ ] / < > : \\ 之一，Kotlin 不允许", raw.strip()))
            if RULE_FUN_SPACE.search(code):
                report.append((path, no, "fun-name-space",
                               "fun 后跟含空格且未加反引号的名字，语法错", raw.strip()))
            if RULE_CONST.search(code):
                inner = None
                for d, kind in reversed(stack):
                    if kind != "block":
                        inner = kind
                        break
                if inner in ("fun", "class"):
                    report.append((path, no, "const-in-body",
                                   "const val 不能在函数体或普通 class 体内（只允许顶层/object/companion）",
                                   raw.strip()))
            for ch in code:
                if ch == "{":
                    stack.append((depth, classify(code)))
                    depth += 1
                elif ch == "}":
                    depth -= 1
                    while stack and stack[-1][0] >= depth:
                        stack.pop()


def main(argv):
    roots = argv[1:] or DEFAULT_ROOTS
    report = []
    for f in iter_kt(roots):
        try:
            check_file(f, report)
        except OSError as e:
            print("读不到 %s：%s" % (f, e), file=sys.stderr)
    for path, no, name, desc, text in report:
        print("%s:%d [%s] %s" % (path, no, name, text[:160]))
        print("    规则：%s" % desc)
    if report:
        print("\nPRECOMMIT: FAIL 命中 %d 处" % len(report))
        return 1
    print("PRECOMMIT: PASS 无形态错")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
