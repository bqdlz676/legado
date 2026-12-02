#!/usr/bin/env python3
"""门禁取值口径自证一致性体检闸（W322）。

背景（2026-12-02 连踩三次，根因同一条）：闸门脚本读「真值」的方式没有自证——
门禁不打印「我从哪个文件、哪张表、哪一列取的数」，读错也没人看得见，于是同一
缺陷换了三张脸：假满（台账写运行中、agent 早死 6 小时）、假空（open_count 取 Q
体系队列行数，W 体系下恒 0，调度层误判槽位全空重复派单）、双表歧义（两张槽位表
人手读串、机器双计）。

本闸对 ``data_scripts/`` 下的 ``check-*.py`` 与 ``gate-*.py`` 逐个做**静态**体检
（不执行被检脚本，只读源码 AST），机检四类：

  ① 取值来源可打印（k 无来源）：脚本里有显式来源常量（SRC/SOURCE/LEDGER/PATH/
     ASSETS/MANIFEST/REGISTRY/BASELINE…），或存在读文件调用，或 print 出路径痕迹，
     能看出读哪个文件；三者皆无判负。
  ② 退出码三态（l 退出码乱）：必须同时具备放行出口 0 与失败出口 1；「读不到 /
     缺文件 / 空集」分支不许 return 0 当 PASS。作者在 docstring 显式声明为只做信息
     汇总、不参与拦截的闸，豁免缺 FAIL 出口，单列标注。
  ③ 末行契约（m 无末行）：有固定末行标识 ``TAG: PASS/FAIL（…）``，且放行态与
     失败态用同一 TAG、同一行格式。
  ④ 无静默兜底（j 静默兜底）：except 块后不许 ``pass`` 或 ``return 0`` 了事，
     必须有 WARN / FAIL / raise / 非零出口路径。

退出码：0=全部合规 PASS；1=存在不合规 FAIL；2=目录缺失 / 无被检脚本（无法判定，
不许当 PASS）。

边界兜底：bash / 非 .py 闸跳过并登记，不强行改造；被检脚本语法解析失败单列，不
误判为四类不合规。
"""
import ast
import glob
import os
import re
import sys
import tempfile
import shutil

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCRIPTS_DIR = os.path.join(ROOT, "data_scripts")

# 被检脚本名模式：门禁闸一律 check- 前缀；预留 gate- 前缀（当前仓无 gate-*.py）。
# 注意：收集不限扩展名，bash / 非 .py 闸分流到 skipped 登记，不静默漏掉（任务书
# 边界兜底：非 python 闸跳过并登记，不强行改造）。
NAME_GLOBS = ("check-*", "gate-*")

# ① 来源常量名：模块级字符串常量名命中即视为显式声明取值来源。
SRC_CONST_RE = re.compile(
    r"^(SRC|SOURCE|SOURCE_FILE|LEDGER|QUEUE|SLOT|PATH|DIR|FILE|ROOT|ASSETS_DIR|"
    r"ASSETS|MANIFEST_PATH|MANIFEST|REGISTRY|BASELINE|BASELINE_PATH|QUEUE_PATH|"
    r"LEDGER_PATH|SLOT_PATH|TABLE|TABLES)$"
)
# ① 读文件 / 路径构造调用名（os.path.join 只拼路径，作为弱来源线索计入）。
READ_CALL_NAMES = {
    "open", "read_text", "readlines", "walk", "listdir", "scandir",
    "json", "join", "dirname", "basename",
}
# ① print 字符串里的路径 / 来源痕迹关键词。
PATH_TRACE_WORDS = (
    "docs/", "assets/", "data_scripts/", ".tsv", ".json", ".md", ".txt",
    ".csv", ".bin", "台账", "账本", "清单", "注册表", "基线", "来源", "取自",
    "扫描根", "队列文件", "槽位",
)
# ② 有意「只登记不阻断」豁免词：命中则退出码缺 1 不计 l（统计型闸，非拦截闸）。
EXEMPT_WORDS = (
    "恒 exit 0", "只统计", "不做机械闸", "非拦截", "只登记不阻断",
    "只读统计", "不阻断", "恒 exit0",
)
# ③ 末行契约：大写 TAG + 冒号 + 状态词。
TAG_LINE_RE = re.compile(
    r"([A-Z][A-Z0-9-]{2,})\s*:\s*(PASS|FAIL|WARN|EMPTY|MISSING)"
)
# ② 「读不到」语义关键词：出现在缺文件 / 空集分支时，该分支出口不得为 0。
MISSING_WORDS = ("缺", "不存在", "无法判定", "MISSING", "EMPTY", "缺失", "读不到")


# --------------------------------------------------------------------------- #
# AST 辅助
# --------------------------------------------------------------------------- #

def _str_constants(node) -> list[str]:
    """收集子树内所有字符串字面量（含 JoinedStr / f-string 内嵌片段）。"""
    out: list[str] = []
    for sub in ast.walk(node):
        if isinstance(sub, ast.Constant) and isinstance(sub.value, str):
            out.append(sub.value)
        elif isinstance(sub, ast.JoinedStr):
            for v in sub.values:
                if isinstance(v, ast.Constant) and isinstance(v.value, str):
                    out.append(v.value)
    return out


def _literal_codes(node) -> set[int]:
    """递归取出出口码字面量集合（含三元两侧、Tuple、一元负号）；变量返回空集。"""
    codes: set[int] = set()
    if node is None:
        return codes
    if isinstance(node, ast.Constant) and isinstance(node.value, int):
        codes.add(node.value)
    elif isinstance(node, ast.IfExp):
        codes |= _literal_codes(node.body)
        codes |= _literal_codes(node.orelse)
    elif isinstance(node, ast.Tuple):
        for elt in node.elts:
            codes |= _literal_codes(elt)
    elif isinstance(node, ast.UnaryOp) and isinstance(node.op, ast.USub):
        codes |= {-c for c in _literal_codes(node.operand)}
    return codes


def _exit_codes(tree: ast.AST) -> set[int]:
    """收集 return / sys.exit / exit 出口码字面量。"""
    codes: set[int] = set()
    for node in ast.walk(tree):
        if isinstance(node, ast.Return):
            codes |= _literal_codes(node.value)
        elif isinstance(node, ast.Call):
            fn = node.func
            is_exit = (
                (isinstance(fn, ast.Name) and fn.id == "exit")
                or (isinstance(fn, ast.Attribute) and fn.attr == "exit")
            )
            if is_exit and node.args:
                codes |= _literal_codes(node.args[0])
    return codes


def _has_read_call(tree: ast.AST) -> bool:
    for node in ast.walk(tree):
        if isinstance(node, ast.Call):
            fn = node.func
            name = None
            if isinstance(fn, ast.Name):
                name = fn.id
            elif isinstance(fn, ast.Attribute):
                name = fn.attr
            if name in READ_CALL_NAMES:
                return True
    return False


def _module_src_consts(tree: ast.AST) -> list[str]:
    """模块级赋值目标名命中来源常量正则的清单。"""
    names: list[str] = []
    for node in tree.body:
        if isinstance(node, ast.Assign):
            for tgt in node.targets:
                if isinstance(tgt, ast.Name) and SRC_CONST_RE.match(tgt.id):
                    names.append(tgt.id)
    return names


def _printed_strings(tree: ast.AST) -> list[str]:
    """收集 print(...) 调用参数里的字符串字面量（不含 docstring / 注释）。

    为什么只认 print 参数：docstring 里提到「来源 / 台账」只是说明文字，不代表
    运行时把取值对象打印出来；把注释算进来会造成无来源闸被误放（自测坏样本 A
    曾因此误判 src_ok）。
    """
    out: list[str] = []
    for node in ast.walk(tree):
        if not isinstance(node, ast.Call):
            continue
        fn = node.func
        is_print = isinstance(fn, ast.Name) and fn.id == "print"
        if not is_print:
            continue
        for arg in node.args:
            out.extend(_str_constants(arg))
    return out


def _exempt_nonblocking(tree: ast.AST) -> bool:
    """是否为有意「只登记不阻断」的统计型闸（仅认模块 docstring 声明）。

    为什么不扫行内注释：规则注释里列举「只登记不阻断 / 恒 exit 0」是在描述豁免
    词表，不是本闸作者声明自己不阻断；扫注释会把体检闸自身误豁免（自测曾踩）。
    """
    doc = ast.get_docstring(tree) or ""
    return any(w in doc for w in EXEMPT_WORDS)


def _missing_branch_returns_zero(tree: ast.AST) -> bool:
    """「缺文件 / 空集」判定分支内 return 0：读不到被当 PASS（并入退出码乱）。"""
    for node in ast.walk(tree):
        if not isinstance(node, ast.If):
            continue
        # 测试表达式里出现 isfile/isdir 缺失判断，或分支打印含缺失关键词。
        test_txt = ast.unparse(node.test) if hasattr(ast, "unparse") else ""
        branch_txt = " ".join(_str_constants(node))
        if not (("isfile" in test_txt or "isdir" in test_txt)
                or any(w in branch_txt for w in MISSING_WORDS)):
            continue
        for stmt in node.body:
            if isinstance(stmt, ast.Return) and _literal_codes(stmt.value) == {0}:
                return True
    return False


def _silent_except(tree: ast.AST) -> list[str]:
    """返回静默兜底的 except 位置说明清单；空清单表示无静默兜底。"""
    bad: list[str] = []
    for node in ast.walk(tree):
        if not isinstance(node, ast.ExceptHandler):
            continue
        body = node.body
        only_pass = all(isinstance(s, ast.Pass) for s in body) and bool(body)
        only_return_zero = (
            len(body) == 1 and isinstance(body[0], ast.Return)
            and _literal_codes(body[0].value) == {0}
        )
        if only_pass:
            bad.append("except 块仅 pass 了事")
        elif only_return_zero:
            bad.append("except 块 return 0 吞异常当放行")
    return bad


def _line_contract(printed: list[str]) -> tuple[bool, str]:
    """末行契约体检：返回 (是否合规, 说明)。只认 print 字符串，不认 docstring。"""
    tags: dict[str, set[str]] = {}
    matched = 0
    for txt in printed:
        for m in TAG_LINE_RE.finditer(txt):
            matched += 1
            tags.setdefault(m.group(1), set()).add(m.group(2))
    if matched == 0:
        return False, "无 TAG: PASS/FAIL 末行标识"
    # 同一 TAG 必须同时出现放行态(PASS/WARN)与失败态(FAIL)。
    for tag, states in tags.items():
        if "FAIL" in states and ({"PASS", "WARN"} & states):
            return True, ""
    pass_tags = {t for t, s in tags.items() if {"PASS", "WARN"} & s}
    fail_tags = {t for t, s in tags.items() if "FAIL" in s}
    if pass_tags and fail_tags and not (pass_tags & fail_tags):
        return False, "PASS 与 FAIL 使用不同 TAG（格式不统一）"
    return False, "放行态与失败态未在同一 TAG 下成对出现"


# --------------------------------------------------------------------------- #
# 单脚本体检
# --------------------------------------------------------------------------- #

def audit_script(path: str) -> dict:
    """体检单个脚本，返回四类结论与原因明细。"""
    result = {
        "path": path, "parse_ok": True, "src_ok": True, "exit_ok": True,
        "line_ok": True, "quiet_ok": True, "exempt": False,
        "reasons": [],
    }
    try:
        source = open(path, encoding="utf-8").read()
    except OSError as exc:
        result["parse_ok"] = False
        result["reasons"].append(f"源码读取失败：{exc}")
        return result

    try:
        tree = ast.parse(source, filename=path)
    except SyntaxError as exc:
        result["parse_ok"] = False
        result["reasons"].append(f"语法解析失败：{exc}")
        return result

    # ① 取值来源可打印
    consts = _module_src_consts(tree)
    has_read = _has_read_call(tree)
    printed = _printed_strings(tree)
    trace = any(w in " ".join(printed) for w in PATH_TRACE_WORDS)
    if not (consts or has_read or trace):
        result["src_ok"] = False
        result["reasons"].append("无来源常量 / 无读文件调用 / 无路径打印（看不出读哪个文件）")

    # ② 退出码三态
    codes = _exit_codes(tree)
    result["exempt"] = _exempt_nonblocking(tree)
    if result["exempt"]:
        result["exit_ok"] = True  # 有意只登记不阻断，豁免缺 FAIL 出口
    elif not ({0} <= codes and {1} <= codes):
        result["exit_ok"] = False
        result["reasons"].append(f"退出码缺双出口（实测字面量 {sorted(codes) or '变量出口'}，需 0 与 1）")
    if _missing_branch_returns_zero(tree):
        result["exit_ok"] = False
        result["reasons"].append("缺文件 / 空集分支 return 0（读不到被当 PASS）")

    # ③ 末行契约
    line_ok, line_reason = _line_contract(printed)
    result["line_ok"] = line_ok
    if not line_ok:
        result["reasons"].append(line_reason)

    # ④ 无静默兜底
    silent = _silent_except(tree)
    if silent:
        result["quiet_ok"] = False
        result["reasons"].extend(silent)

    return result


def collect_scripts(scripts_dir: str) -> tuple[list[str], list[str]]:
    """返回 (python 闸路径, 跳过的非 py 脚本路径)，按文件名排序。

    只收脚本扩展名 .py / .sh；.json/.md/.txt 等是配置与文档数据，不是闸脚本，
    直接忽略（gate-levels.json 曾被 gate-* 误收进跳过清单）。
    """
    py: list[str] = []
    skipped: list[str] = []
    for pattern in NAME_GLOBS:
        for p in sorted(glob.glob(os.path.join(scripts_dir, pattern))):
            if not os.path.isfile(p):
                continue
            if p.endswith(".py"):
                py.append(p)
            elif p.endswith(".sh"):
                skipped.append(p)
    return sorted(set(py)), sorted(set(skipped))


def audit(scripts_dir: str) -> dict:
    """体检整目录，返回计数 / 明细 / 跳过清单 / rc。"""
    report = {
        "dir": scripts_dir, "py": [], "skipped": [], "results": [],
        "counts": {"k": 0, "l": 0, "m": 0, "j": 0}, "rc": 0, "note": "",
    }
    if not os.path.isdir(scripts_dir):
        report["rc"] = 2
        report["note"] = f"目录缺失：{scripts_dir}（无法判定，不许当 PASS）"
        return report

    py, skipped = collect_scripts(scripts_dir)
    report["py"] = py
    report["skipped"] = skipped
    if not py:
        report["rc"] = 2
        report["note"] = "目录下无 check-*.py / gate-*.py 闸脚本（空集，rc=2，不许当 PASS）"
        return report

    for path in py:
        r = audit_script(path)
        report["results"].append(r)
        if not r["parse_ok"]:
            continue  # 解析失败单列，不计四类不合规
        if not r["src_ok"]:
            report["counts"]["k"] += 1
        if not r["exit_ok"]:
            report["counts"]["l"] += 1
        if not r["line_ok"]:
            report["counts"]["m"] += 1
        if not r["quiet_ok"]:
            report["counts"]["j"] += 1

    bad = sum(report["counts"].values())
    report["rc"] = 1 if bad > 0 else 0
    return report


# --------------------------------------------------------------------------- #
# 输出
# --------------------------------------------------------------------------- #

def _print_report(report: dict) -> None:
    if report["note"]:
        print("GATE-CONSISTENCY: " + report["note"])
        return

    for s in report["skipped"]:
        print("SKIP  非 Python 闸（跳过不改造）：%s" % os.path.basename(s))

    for r in report["results"]:
        rel = os.path.relpath(r["path"], ROOT)
        if not r["parse_ok"]:
            print("PARSE-FAIL  %s：%s" % (rel, "；".join(r["reasons"])))
            continue
        if r["exempt"]:
            print("EXEMPT  %s：有意只登记不阻断（豁免退出码双出口）" % rel)
        if not (r["src_ok"] and r["exit_ok"] and r["line_ok"] and r["quiet_ok"]):
            print("BAD   %s" % rel)
            for why in r["reasons"]:
                print("        · %s" % why)

    c = report["counts"]
    n = len(report["py"])
    if report["rc"] == 0:
        print("GATE-CONSISTENCY: PASS（闸 %d / 无来源 %d / 退出码乱 %d / 无末行 %d / 静默兜底 %d）"
              % (n, c["k"], c["l"], c["m"], c["j"]))
    else:
        print("GATE-CONSISTENCY: FAIL（闸 %d / 无来源 %d / 退出码乱 %d / 无末行 %d / 静默兜底 %d）"
              % (n, c["k"], c["l"], c["m"], c["j"]))


# --------------------------------------------------------------------------- #
# 双向自测
# --------------------------------------------------------------------------- #

GOOD_SCRIPT = '''#!/usr/bin/env python3
"""好样本：四类全合规。"""
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LEDGER = os.path.join(ROOT, "docs", "派单台账.md")


def main() -> int:
    fails = []
    if not os.path.isfile(LEDGER):
        fails.append("缺台账")
    try:
        text = open(LEDGER, encoding="utf-8").read()
    except OSError:
        fails.append("台账读取失败")
    if fails:
        print("SAMPLE-GATE: FAIL（%d 条问题）" % len(fails))
        return 1
    print("SAMPLE-GATE: PASS（台账 %d 行）" % len(text.splitlines()))
    return 0


if __name__ == "__main__":
    sys.exit(main())
'''

BAD_SRC_SCRIPT = '''#!/usr/bin/env python3
"""坏样本 A：无来源常量、无读文件调用、无路径打印。"""
import sys


def main() -> int:
    print("SAMPLE-SRC: PASS（一切正常）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
'''

BAD_EXIT_SCRIPT = '''#!/usr/bin/env python3
"""坏样本 B：退出码全 0，无 FAIL 出口。"""
import os

LEDGER = os.path.join(os.getcwd(), "docs", "x.md")


def main() -> int:
    if not os.path.isfile(LEDGER):
        print("SAMPLE-EXIT: PASS（缺文件也放行）")
        return 0
    print("SAMPLE-EXIT: PASS（台账在位）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
'''

BAD_LINE_SCRIPT = '''#!/usr/bin/env python3
"""坏样本 C：PASS 用 TAG 行，FAIL 用裸格式，末行契约不统一。"""
import os

LEDGER = os.path.join(os.getcwd(), "docs", "x.md")


def main() -> int:
    if not os.path.isfile(LEDGER):
        print("FAIL 裸行：台账不存在")
        return 1
    print("SAMPLE-LINE: PASS（台账在位）")
    return 0


if __name__ == "__main__":
    import sys
    sys.exit(main())
'''

BAD_QUIET_SCRIPT = '''#!/usr/bin/env python3
"""坏样本 D：except 块 return 0 吞异常当放行。"""
import os

LEDGER = os.path.join(os.getcwd(), "docs", "x.md")


def main() -> int:
    try:
        text = open(LEDGER, encoding="utf-8").read()
    except OSError:
        return 0
    print("SAMPLE-QUIET: PASS（%d 行）" % len(text.splitlines()))
    return 0


if __name__ == "__main__":
    import sys
    sys.exit(main())
'''


def selftest() -> int:
    """双向自测：坏样本各自命中对应类别；好样本四类全过；空目录 rc=2。

    夹具走 tempfile.mkdtemp + rmtree 自删；先断言夹具确实落盘被扫到（正向计数 ≥1），
    避免负向自测空集空转（W 条款 5）。
    """
    cases = {
        "good": GOOD_SCRIPT,
        "bad-src": BAD_SRC_SCRIPT,
        "bad-exit": BAD_EXIT_SCRIPT,
        "bad-line": BAD_LINE_SCRIPT,
        "bad-quiet": BAD_QUIET_SCRIPT,
    }
    tmp = tempfile.mkdtemp(prefix="gate-consistency-selftest-")
    try:
        scripts_dir = os.path.join(tmp, "data_scripts")
        os.makedirs(scripts_dir)
        for name, content in cases.items():
            with open(os.path.join(scripts_dir, f"check-{name}.py"), "w", encoding="utf-8") as f:
                f.write(content)

        report = audit(scripts_dir)
        # 正向计数：5 个夹具 .py 必须全部被扫到，否则本次自测空转不算数。
        assert len(report["py"]) == len(cases), \
            f"夹具未全被扫到：实测 {len(report['py'])} / 期望 {len(cases)}"

        by_name = {os.path.basename(r["path"]): r for r in report["results"]}

        good = by_name["check-good.py"]
        assert good["src_ok"] and good["exit_ok"] and good["line_ok"] and good["quiet_ok"], \
            f"好样本应四类全过：{good['reasons']}"
        print("[selftest] 好样本四类全合规 PASS 通路 OK")

        bad_src = by_name["check-bad-src.py"]
        assert not bad_src["src_ok"], "无来源坏样本应命中 k（无来源）"
        print("[selftest] 坏样本 A（无来源常量/读调用/路径打印）命中无来源 OK")

        bad_exit = by_name["check-bad-exit.py"]
        assert not bad_exit["exit_ok"], "退出码全 0 坏样本应命中 l（退出码乱）"
        print("[selftest] 坏样本 B（退出码全 0 + 缺文件放行）命中退出码乱 OK")

        bad_line = by_name["check-bad-line.py"]
        assert not bad_line["line_ok"], "末行格式不一致坏样本应命中 m（无末行契约）"
        print("[selftest] 坏样本 C（PASS/FAIL 行格式不统一）命中无末行 OK")

        bad_quiet = by_name["check-bad-quiet.py"]
        assert not bad_quiet["quiet_ok"], "except return 0 坏样本应命中 j（静默兜底）"
        print("[selftest] 坏样本 D（except return 0 吞异常）命中静默兜底 OK")

        # 空集出口：空目录 rc=2，不许当 PASS。
        empty_dir = os.path.join(tmp, "empty")
        os.makedirs(empty_dir)
        empty_report = audit(empty_dir)
        assert empty_report["rc"] == 2, f"空目录应 rc=2，实测 {empty_report['rc']}"
        print("[selftest] 空目录空集出口 rc=2 OK")

        # 目录缺失出口：不存在路径 rc=2。
        missing_report = audit(os.path.join(tmp, "no-such-dir"))
        assert missing_report["rc"] == 2, f"目录缺失应 rc=2，实测 {missing_report['rc']}"
        print("[selftest] 目录缺失出口 rc=2 OK")

        print("[selftest] 夹具已自删，双向自测通过。")
        return 0
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv: list[str]) -> int:
    if "--selftest" in argv:
        return selftest()
    target = SCRIPTS_DIR
    for arg in argv:
        if not arg.startswith("--"):
            target = arg
    report = audit(target)
    _print_report(report)
    return report["rc"]


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
