#!/usr/bin/env python3
# -*- coding: utf-8 -*-
r"""零残留守卫巡检器（星空 / 国学层跨态成对语义 · 静态存在性判定）。

为什么需要它：切片-27 冲突 13 与切片-26 §四 跨态约束要求「切回地图态时直射点、
回归线、卦条、历法牌、五方锚点全部摘除，skyBlend 归 0，选中态与视角逐位复原」。
A 段无编译、无真机，残留与否目前只有文档口径、没有机检兜；本巡检器在纯静态层
把「哪些内核件声明了进入语义、退出 / 失效 / 复位分支在源码里是否真实存在」逐件
登记，缺行即红。它只做源码存在性判定，不做运行时断言（运行时残留归 C 段真机验收）。

扫描根：`core/src/main/java/io/legado/app/core/**/*.kt`（主件，不含测试目录）。

进入态锚点（命中其一即登记为候选件；注释散文不计，只认代码标识）：
- `skyBlend` 进入混合标量；`enterSky`；`OPENING` 起兴段；`selectedId` 选中态；
- `data class ...(Window|State)(` 进入前基线记录；`excluded` 剔除清单属性声明。

退出态锚点（同文件内须能对上）：
- `exitSky`；`CLOSING` 收束段；`Reset` / `reset` / 复位；`失效` / `Inactive` / `Failed`；
- `摘除` / `emptySet` / `归零`；剔除清单留痕（`excluded +=` / `excluded.toList()`）。

口径边界：结果 DTO 形的 `...Snapshot`（求解结论 / 证据快照）不是进入态基线，不单独
登记为候选；复位快照件名须显式含 `Reset` 才进入字段差配对。

判红条件（任一命中即 FAIL，逐条给件路径与行号）：
- ① 缺退出：声明了进入语义，但全文件找不到对应退出 / 失效 / 复位分支。
- ② 退出分支把连续量写成非 0 常量却无注释说明：连续量限于 skyBlend / blend / alpha /
  magLimit / fovDeg / centerRaDeg / centerDecDeg；同行无尾注释、上一非空行也不是注释。
- ③ 复位快照字段差：进入记录字段集合未被复位快照 / 复位构造参数覆盖（视口几何量
  widthPx / heightPx / width / height 属投放面尺寸，非复原状态，豁免不计红；差额仍
  在清单里原样列出交人工复核）。

退出码：rc=0 PASS；rc=1 FAIL；rc=3 环境错误（扫描根不存在）。

用法：跑在仓库根。
    python3 data_scripts/check-zero-residue.py
    python3 data_scripts/check-zero-residue.py --self-test
"""
import os
import re
import shutil
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CORE_DIR = os.path.join(
    ROOT, "core", "src", "main", "java", "io", "legado", "app", "core"
)

# ── 锚点正则：进入态 / 退出态成对语义（行级匹配，注释在判定连续量时另行剥离） ──

# 强进入态锚点：声明「进入某态」的代码位置。基线数据类（Window/State/Snapshot）
# 不作为进入锚点登记候选，仅在 ③ 字段差配对时解析（见 analyze）。
ENTRY_PATTERNS = [
    ("blend-in", re.compile(r"\bskyBlend\b")),
    ("enter", re.compile(r"\benterSky\b")),
    ("opening", re.compile(r"\bOPENING\b")),
    ("selected", re.compile(r"\bselectedId\b")),
    ("excluded-list", re.compile(r"\bexcluded\b")),
]

# OPENING 是三段节奏（起兴—极盛—收束）的起手；须与 CLOSING 同现才计入进入态，
# 避免把战局时间轴里的通用枚举标签 OPENING 误判为星空进入态。
OPENING_REQUIRES_CLOSING = True

EXIT_PATTERNS = [
    ("exit-sky", re.compile(r"\bexitSky\b")),
    ("closing", re.compile(r"\bCLOSING\b")),
    ("reset", re.compile(r"Reset\b|reset\b|复位")),
    ("reset-action", re.compile(r"\b(ClearSelection|ResetCamera|clearSelection|resetCamera)\b")),
    ("clear-select", re.compile(r"selectedId\s*=\s*null")),
    ("invalidate", re.compile(r"失效|Inactive|Failed")),
    ("teardown", re.compile(r"摘除|emptySet|归零")),
    (
        "excluded-ledger",
        re.compile(r"excluded\.toList\(\)|excluded\s*\+="),
    ),
]

# 跨态须逐位复原的连续量；视口几何量不在其内。
CONTINUOUS_IDS = (
    "skyBlend",
    "blend",
    "alpha",
    "magLimit",
    "fovDeg",
    "centerRaDeg",
    "centerDecDeg",
)

ASSIGN_RE = re.compile(r"^\s*(?:val|var)?\s*(\w+)\s*=\s*(.+?)\s*$")
LITERAL_RE = re.compile(r"^(-?\d+(?:\.\d+)?)(?:[fFdD])?\s*$")

# 视口几何量：投放面尺寸不是相机 / 选中态复原对象，字段差豁免不计红。
NON_STATE_FIELDS = {"widthPx", "heightPx", "width", "height"}

DATA_CLASS_RE = re.compile(r"data\s+class\s+(\w+)\s*\(")
FIELD_RE = re.compile(r"^\s*val\s+(\w+)\s*:")
INLINE_FIELD_RE = re.compile(r"val\s+(\w+)\s*:")
RESET_CTOR_RE = re.compile(r"(\w*Reset\w*Snapshot|\w*ResetSnapshot)\s*\(")
RESET_ARG_RE = re.compile(r"(?:^|[,(\s])(\w+)\s*=")
FUN_RE = re.compile(r"\bfun\s+(\w+)\s*\(")
# 退出 / 复位语境的函数名（与退出锚点同义，覆盖函数体内部赋值）。
EXIT_FUN_RE = re.compile(r"exit|reset|close|invalidate|teardown|clear", re.I)


def strip_kotlin_comment(line: str) -> str:
    """剥掉行尾 `//` 注释；字符串内 `//` 不在 A 段内核出现，保守按首个 `//` 切。"""
    return line.split("//", 1)[0]


def hit_patterns(line: str, patterns):
    """返回本行命中的锚点标签列表。"""
    hits = []
    for token, rx in patterns:
        if rx.search(line):
            hits.append(token)
    return hits


def parse_data_classes(lines):
    """返回 {类名: [字段名...]}，兼容内联单行声明与多行字段两种写法。"""
    classes = {}
    current = None
    for raw in lines:
        m = DATA_CLASS_RE.search(raw)
        if m:
            current = m.group(1)
            classes.setdefault(current, [])
            classes[current].extend(
                fm.group(1) for fm in INLINE_FIELD_RE.finditer(raw)
            )
            if ")" in raw:
                current = None
            continue
        if current is not None:
            fm = FIELD_RE.match(raw)
            if fm:
                classes[current].append(fm.group(1))
            elif raw.strip().startswith(")"):
                current = None
    return classes


def _args_in_fragment(fragment: str):
    """从构造括号内片段抽取 `字段 =` 形参名，避开左侧 `val x =` 声明。"""
    return [am.group(1) for am in RESET_ARG_RE.finditer(fragment)]


def parse_reset_ctor_args(lines):
    """复位快照构造调用里显式回填的字段名（`字段 = 来源.字段`，兼容行内 / 多行参数）。"""
    args = {}
    current = None
    for raw in lines:
        m = RESET_CTOR_RE.search(raw)
        if m:
            current = m.group(1)
            args.setdefault(current, [])
            fragment = raw[m.end():]
            args[current].extend(_args_in_fragment(fragment))
            if ")" in fragment:
                current = None
            continue
        if current is not None:
            am = RESET_ARG_RE.search(raw)
            if am:
                args[current].append(am.group(1))
            elif raw.strip().startswith(")"):
                current = None
    return args


def is_zero_literal(rhs: str) -> bool:
    m = LITERAL_RE.match(rhs)
    if not m:
        return False
    return float(m.group(1)) == 0.0


def has_explanation(lines, idx: int) -> bool:
    """赋值行是否带注释说明：同行尾注释，或上一非空行为注释行。"""
    if "//" in lines[idx]:
        return True
    for back in range(idx - 1, -1, -1):
        prev = lines[back].strip()
        if not prev:
            continue
        return prev.startswith("//") or prev.startswith("*") or prev.startswith("/*")
    return False


def scan_file(abs_path: str):
    """逐行抽取进入 / 退出锚点、数据类字段、复位构造回填、连续量赋值。"""
    with open(abs_path, encoding="utf-8", errors="ignore") as f:
        lines = f.read().splitlines()

    entry_hits = []  # (行号, 锚点标签, 行原文)
    exit_hits = []
    nonzero_assign = []  # (行号, 字段, 右值, 行原文, 所在函数名)
    current_fun = None

    for idx, raw in enumerate(lines):
        code = strip_kotlin_comment(raw)
        stripped = raw.strip()
        # 块注释散文（KDoc ` * `、`/*`、`//`）不作锚点命中，保证登记行号落在代码上。
        prose = stripped.startswith(("*", "/*", "//"))
        fm = FUN_RE.search(code)
        if fm:
            current_fun = fm.group(1)
        if not prose:
            for token in hit_patterns(code, ENTRY_PATTERNS):
                entry_hits.append((idx + 1, token, raw.strip()))
            for token in hit_patterns(code, EXIT_PATTERNS):
                exit_hits.append((idx + 1, token, raw.strip()))

        am = ASSIGN_RE.match(code)
        if am and am.group(1) in CONTINUOUS_IDS:
            rhs = am.group(2).strip().rstrip(",")
            if LITERAL_RE.match(rhs) and not is_zero_literal(rhs):
                nonzero_assign.append(
                    (idx + 1, am.group(1), rhs, raw.strip(), current_fun)
                )

    classes = parse_data_classes(lines)
    reset_args = parse_reset_ctor_args(lines)
    return {
        "lines": lines,
        "entry": entry_hits,
        "exit": exit_hits,
        "nonzero": nonzero_assign,
        "classes": classes,
        "reset_args": reset_args,
    }


def analyze(rel: str, abs_path: str):
    """单件判定，返回候选记录与红项列表。"""
    data = scan_file(abs_path)
    entry, exit_hits = data["entry"], data["exit"]
    reds = []

    # OPENING 闸：三段节奏须与 CLOSING 同现；否则不计进入态。
    has_closing = any(t == "closing" for _, t, _ in exit_hits)
    if OPENING_REQUIRES_CLOSING and not has_closing:
        entry = [h for h in entry if h[1] != "opening"]

    entry_line = entry[0][0] if entry else None
    exit_line = exit_hits[0][0] if exit_hits else None

    # ① 缺退出：有进入锚点、无任何退出 / 失效 / 复位分支。
    if entry and not exit_hits:
        reds.append(("缺退出", entry_line, "声明进入语义但全文件无退出 / 失效 / 复位分支"))

    # ② 退出语境（退出锚点行 / 退出复位函数体）里连续量写成非 0 常量且无注释说明。
    exit_line_nums = {ln for ln, _, _ in exit_hits}
    for ln, field, rhs, text, fun_name in data["nonzero"]:
        in_exit_ctx = ln in exit_line_nums or (
            fun_name is not None and EXIT_FUN_RE.search(fun_name)
        )
        if in_exit_ctx and not has_explanation(data["lines"], ln - 1):
            reds.append(
                ("非零常量", ln, f"退出分支连续量 `{field} = {rhs}` 无注释说明")
            )

    # ③ 复位快照字段差：进入记录未被复位快照 / 构造回填覆盖的状态字段。
    classes = data["classes"]
    reset_args = data["reset_args"]
    state_missing = []
    extra_fields = []
    geo_diff = []
    if entry and exit_hits:
        entry_classes = [
            (name, fields)
            for name, fields in classes.items()
            if re.search(r"Window|State", name)
        ]
        reset_classes = [
            (name, fields)
            for name, fields in classes.items()
            if "Reset" in name
        ]
        if entry_classes and reset_classes:
            entry_name, entry_fields = entry_classes[0]
            reset_name, reset_fields = reset_classes[-1]
            restored = reset_args.get(reset_name) or reset_fields
            missing = [f for f in entry_fields if f not in restored]
            state_missing = [f for f in missing if f not in NON_STATE_FIELDS]
            geo_diff = [f for f in missing if f in NON_STATE_FIELDS]
            extra_fields = [f for f in restored if f not in entry_fields]
            if state_missing:
                reds.append(
                    (
                        "复位字段差",
                        entry_line,
                        f"{entry_name} 状态字段未被 {reset_name} 复原："
                        + "、".join(state_missing),
                    )
                )

    return {
        "rel": rel,
        "entry_line": entry_line,
        "exit_line": exit_line,
        "entry_tokens": [t for _, t, _ in entry],
        "exit_tokens": [t for _, t, _ in exit_hits],
        "reds": reds,
        "missing_state": state_missing,
        "extra_fields": extra_fields,
        "geo_diff": geo_diff,
    }


def check(core_dir: str):
    """全量扫描；返回退出码、输出行列表与统计计数。"""
    if not os.path.isdir(core_dir):
        print(f"✗ 环境错误：扫描根不存在或不是目录：{core_dir}")
        return 3, [], {"kernel": 0, "candidates": 0, "missing_exit": 0, "nonzero": 0, "field_diff": 0}

    kt_files = []
    for base, _, files in os.walk(core_dir):
        for fn in files:
            if fn.endswith(".kt"):
                kt_files.append(os.path.join(base, fn))
    kt_files.sort()

    records = []
    for abs_path in kt_files:
        rel = os.path.relpath(abs_path, ROOT).replace(os.sep, "/")
        rec = analyze(rel, abs_path)
        if rec["entry_line"] is not None:
            records.append(rec)

    missing_exit = sum(1 for r in records if any(x[0] == "缺退出" for x in r["reds"]))
    nonzero = sum(1 for r in records if any(x[0] == "非零常量" for x in r["reds"]))
    field_diff = sum(1 for r in records if any(x[0] == "复位字段差" for x in r["reds"]))
    red_total = missing_exit + nonzero + field_diff

    out = []
    out.append(f"扫描根：{os.path.relpath(core_dir, ROOT).replace(os.sep, '/')}")
    out.append(f"候选件 {len(records)} 件（内核 .kt 共 {len(kt_files)} 件）：")
    for r in records:
        exit_disp = r["exit_line"] if r["exit_line"] is not None else "缺失"
        verdict = "红" if r["reds"] else "绿"
        out.append(
            f"  - {r['rel']}｜进入行 {r['entry_line']}｜退出行 {exit_disp}｜{verdict}"
        )
        for cond, ln, detail in r["reds"]:
            out.append(f"      ✗ [{cond}] {r['rel']}:{ln} {detail}")

    stats = {
        "kernel": len(kt_files),
        "candidates": len(records),
        "missing_exit": missing_exit,
        "nonzero": nonzero,
        "field_diff": field_diff,
    }

    if red_total == 0:
        out.append(
            f"ZERO-RESIDUE: PASS（内核 {len(kt_files)} / 候选 {len(records)} / 缺退出 0）"
        )
        return 0, out, stats

    out.append(
        f"ZERO-RESIDUE: FAIL（内核 {len(kt_files)} / 候选 {len(records)} / "
        f"缺退出 {missing_exit} / 非零常量 {nonzero} / 复位字段差 {field_diff}）"
    )
    return 1, out, stats


def _write_kt(root: str, name: str, src: str) -> str:
    os.makedirs(root, exist_ok=True)
    p = os.path.join(root, name)
    with open(p, "w", encoding="utf-8") as f:
        f.write(src)
    return p


def selftest() -> int:
    """双向自测：成对正样本绿；缺退出 / 非零常量 / 字段差三类负样本各判红；夹具自删。"""
    paired = tempfile.mkdtemp(prefix="zero-residue-selftest-")
    try:
        _write_kt(
            paired,
            "Paired.kt",
            "package io.legado.app.core.anomaly\n\n"
            "data class SkyWindow(val centerRaDeg: Double, val skyBlend: Float, val magLimit: Float)\n\n"
            "data class ResetSnapshot(val centerRaDeg: Double, val skyBlend: Float, val magLimit: Float)\n\n"
            "object Paired {\n"
            "    fun build(selectedId: String?) {\n"
            "        val opening = OPENING\n"
            "        val reset = ResetSnapshot(centerRaDeg = w.centerRaDeg, skyBlend = 0f, magLimit = w.magLimit) // 归基线\n"
            "        val closing = CLOSING\n"
            "    }\n"
            "}\n"
            "enum class OPENING { OPENING }\n"
            "enum class CLOSING { CLOSING }\n",
        )
        rc, out, stats = check(paired)
        assert rc == 0, f"成对正样本应 PASS，rc={rc}，输出：\n" + "\n".join(out)
        assert stats["candidates"] >= 1, "正样本须至少命中 1 个进入锚点（W5 正向计数）"
        print("[selftest] 成对正样本绿通路 OK（候选 %d）" % stats["candidates"])
    finally:
        shutil.rmtree(paired, ignore_errors=True)

    missing = tempfile.mkdtemp(prefix="zero-residue-selftest-")
    try:
        _write_kt(
            missing,
            "MissingExit.kt",
            "package io.legado.app.core.sky\n\n"
            "object MissingExit {\n"
            "    fun enter(selectedId: String?) {\n"
            "        val opening = OPENING\n"
            "        val blend = skyBlend\n"
            "    }\n"
            "}\n"
            "enum class OPENING { OPENING }\n",
        )
        rc, out, stats = check(missing)
        assert rc == 1 and stats["missing_exit"] == 1, (
            f"缺退出负样本应 FAIL 且缺退出=1，rc={rc}，输出：\n" + "\n".join(out)
        )
        print("[selftest] 缺退出负样本红通路 OK")
    finally:
        shutil.rmtree(missing, ignore_errors=True)

    nonzero_dir = tempfile.mkdtemp(prefix="zero-residue-selftest-")
    try:
        _write_kt(
            nonzero_dir,
            "Nonzero.kt",
            "package io.legado.app.core.sky\n\n"
            "object Nonzero {\n"
            "    fun exitSky() {\n"
            "        skyBlend = 0.5f\n"
            "    }\n"
            "}\n",
        )
        rc, out, stats = check(nonzero_dir)
        assert rc == 1 and stats["nonzero"] == 1, (
            f"非零常量负样本应 FAIL 且非零=1，rc={rc}，输出：\n" + "\n".join(out)
        )
        print("[selftest] 退出分支非零常量无注释红通路 OK")
    finally:
        shutil.rmtree(nonzero_dir, ignore_errors=True)

    mismatch = tempfile.mkdtemp(prefix="zero-residue-selftest-")
    try:
        _write_kt(
            mismatch,
            "Mismatch.kt",
            "package io.legado.app.core.sky\n\n"
            "data class SkyWindow(val centerRaDeg: Double, val skyBlend: Float, val magLimit: Float)\n\n"
            "data class ResetSnapshot(val centerRaDeg: Double)\n\n"
            "object Mismatch {\n"
            "    fun build() {\n"
            "        val reset = ResetSnapshot(centerRaDeg = w.centerRaDeg)\n"
            "        val closing = CLOSING\n"
            "    }\n"
            "}\n"
            "enum class CLOSING { CLOSING }\n",
        )
        rc, out, stats = check(mismatch)
        assert rc == 1 and stats["field_diff"] == 1, (
            f"字段差负样本应 FAIL 且字段差=1，rc={rc}，输出：\n" + "\n".join(out)
        )
        print("[selftest] 复位快照字段差红通路 OK")
    finally:
        shutil.rmtree(mismatch, ignore_errors=True)

    print("[selftest] 夹具已自删，四类双向自测通过。")
    print("SELF-TEST: PASS")
    return 0


if __name__ == "__main__":
    if "--self-test" in sys.argv or "--selftest" in sys.argv:
        sys.exit(selftest())
    rc, lines, _ = check(CORE_DIR)
    print("\n".join(lines))
    sys.exit(rc)
