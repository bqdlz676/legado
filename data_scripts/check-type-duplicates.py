#!/usr/bin/env python3
# -*- coding: utf-8 -*-
r"""类型副本巡检器（同名 / 近名类型副本 + 冲突矩阵 · 静态存在性判定）。

为什么需要它：W22 要求「同义实现并存必须出冲突矩阵」。本轮 W256 收口时自报：
异象类型枚举在词表件 / 编排件 / 本件三处本地副本并存，此前没有任何机检能发现
「同名类型在多文件重复声明」或「不同名但枚举常量集合近乎相同」的双轨；本巡检器
在纯静态层把这类副本逐条登记，缺源即红。它只做源码存在性判定，不做运行时断言，
也不替 B 段裁决保留哪件（建议唯一源只给规则性提示，收敛动作归 B 段接线单）。

扫描根：`core/src/main/java/io/legado/app/core/**/*.kt`（主件，不含测试目录）。

抽取的声明形态（跳过行注释与 KDoc 块注释）：
- `enum class X`；`sealed class X`；`sealed interface X`；`data class X`；`object X`
- `companion object` 不计入（伴生对象作用域归外层类，不是独立类型副本）；
  `typealias` 不计入（别名不是新声明）。

作用域口径（防结果态惯例名假阳，基线实测 171 条初稿命中里绝大多数是惯例名）：
- 顶层：声明行首列 0 无缩进；嵌套：行首有缩进。本仓风格统一缩进，按列判定，
  不做花括号配平（字符串 / 字符字面量内的花括号会干扰配平计数）。
- 嵌套的 sealed 结果态子类 / data class / 常量持有 `object`（Ready、Rejected、
  Contract 一类）是各外层层级自有的惯例名，跨件重名不判副本。
- 通用理由 / 方向枚举（RejectionReason、InsufficientReason、Direction、Phase 一类）
  各域自带一套互不相同的常量集合，属命名惯例沿用，不按同名判副本。

判红三类（硬冲突，计入 FAIL 冲突数；逐条给类型名 / 两处位置 / 重叠度 / 判定类型）：
- ① 同名跨文件：
  - 同包同名在 ≥2 个文件声明（同包重名无可争议，直接判红）；
  - 跨包同名枚举，常量名集合重叠 ≥80%（枚举连同常量被复制）判红；跨包
    惯例名重名降级候选。
  其一带 `@Deprecated` 注解的那一对豁免。
- ② 近名枚举副本：两个枚举类型名不同、较薄集合 ≥3 个常量，常量集合完全相同或
  重叠 ≥80%（重叠度 = 交集数 / 较薄集合的常量数；2 值方向 / 左右类通用小枚举
  不构成语义副本，设尺寸下限排除）。
- ③ 同文件同名：顶层且同种类声明在同一文件内同名出现 ≥2 次；object +
  data class 同件异种类是持有件 / DTO 惯例，嵌套结果态子类按外层成域，不计。

候选提示（列出但不计入冲突数，交 B 段人工复核）：嵌套枚举同名但常量低重叠；
嵌套 data / sealed / object 跨件重名；低于尺寸下限的小枚举近名对。

建议唯一源规则（只给提示，不替裁决）：路径段数更少者优先；段数相同取文件行数
更多者；再相同按路径字典序。

退出码：rc=0 PASS；rc=1 FAIL；rc=3 环境错误（扫描根不存在）。

用法：跑在仓库根。
    python3 data_scripts/check-type-duplicates.py
    python3 data_scripts/check-type-duplicates.py --self-test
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

# 重叠阈值：常量交集 / 较薄集合 ≥ 0.80 即判近名副本。
OVERLAP_THRESHOLD = 0.80
# 近名枚举尺寸下限：2 值方向 / 左右类通用小枚举不构成语义副本候选。
MIN_ENUM_SIZE = 3

# 声明正则：枚举 / sealed class / sealed interface / data class / 具名 object。
DECL_RE = re.compile(
    r"^\s*(?:"
    r"enum\s+class|sealed\s+class|sealed\s+interface|data\s+class|object"
    r")\s+([A-Za-z_]\w*)"
)
DEPRECATED_RE = re.compile(r"@Deprecated(?:\s*\([^)]*\))?")
COMPANION_RE = re.compile(r"\bcompanion\s+object\b")
# 枚举常量：行首大写或下划线开头的标识符，遇逗号 / 括号 / 等号 / 花括号 / 行尾截断。
CONST_RE = re.compile(r"^[A-Za-z_]\w*")
# 枚举体内的非常量成员行（嵌套类型 / 函数 / 属性）不抽常量。
ENUM_MEMBER_RE = re.compile(
    r"^\s*(?:val|var|fun|object|data\s+class|sealed\s+class|sealed\s+interface"
    r"|enum\s+class|interface|class)\b"
)


def strip_block_comments(lines):
    """把 KDoc / 块注释区间整段替换为等长空行；返回纯代码行列表（行号保持对齐）。"""
    out = []
    in_block = False
    for raw in lines:
        if in_block:
            if "*/" in raw:
                in_block = False
                tail = raw.split("*/", 1)[1]
                out.append(strip_line_comment(tail))
            else:
                out.append("")
            continue
        if "/*" in raw:
            head, _, tail = raw.partition("/*")
            if "*/" not in tail:
                in_block = True
                out.append(strip_line_comment(head))
            else:
                _, _, after = tail.partition("*/")
                out.append(strip_line_comment(head + after))
        else:
            out.append(strip_line_comment(raw))
    return out


def strip_line_comment(line: str) -> str:
    """剥掉行尾 `//` 注释；字符串内 `//` 不在 A 段内核出现，保守按首个 `//` 切。"""
    return line.split("//", 1)[0]


def file_line_count(abs_path: str) -> int:
    with open(abs_path, encoding="utf-8", errors="ignore") as f:
        return sum(1 for _ in f)


def _constants_from_fragment(fragment: str):
    """从花括号内片段逐段抽常量名；遇嵌套类型 / 函数行跳过。"""
    out = []
    for piece in fragment.split(","):
        piece = piece.strip()
        if not piece or ENUM_MEMBER_RE.match(piece):
            continue
        m = CONST_RE.match(piece)
        if m:
            out.append(m.group(0))
    return out


def extract_enum_constants(code_lines, start_idx: int):
    """抽枚举常量：声明行内花括号后的内联常量先收，再续到下一行闭合 `}`。"""
    constants = []
    decl_line = code_lines[start_idx]
    decl_indent = len(decl_line) - len(decl_line.lstrip())
    if "{" in decl_line:
        _, _, tail = decl_line.partition("{")
        if "}" in tail:
            tail = tail.split("}", 1)[0]
        constants.extend(_constants_from_fragment(tail))
    for nxt in range(start_idx + 1, len(code_lines)):
        line = code_lines[nxt]
        stripped = line.strip()
        if not stripped:
            continue
        indent = len(line) - len(line.lstrip())
        if stripped == "}" and indent <= decl_indent:
            break
        constants.extend(_constants_from_fragment(line))
    return constants


def scan_file(abs_path: str, rel: str):
    """抽取单件全部声明；返回声明列表与文件行数。"""
    with open(abs_path, encoding="utf-8", errors="ignore") as f:
        raw_lines = f.read().splitlines()
    code_lines = strip_block_comments(raw_lines)
    package = ""
    for raw in raw_lines:
        pm = re.match(r"^\s*package\s+([\w.]+)", raw)
        if pm:
            package = pm.group(1)
            break
    declarations = []

    for idx, code in enumerate(code_lines):
        stripped = code.strip()
        if not stripped or COMPANION_RE.search(code):
            continue
        m = DECL_RE.match(code)
        if not m:
            continue
        name = m.group(1)
        kind = (
            "enum class" if "enum class" in code
            else "sealed interface" if "sealed interface" in code
            else "sealed class" if "sealed class" in code
            else "data class" if "data class" in code
            else "object"
        )
        # @Deprecated 注解：声明行同行前置，或上一非空代码行。
        deprecated = bool(DEPRECATED_RE.search(code))
        if not deprecated:
            for back in range(idx - 1, -1, -1):
                prev = code_lines[back].strip()
                if not prev:
                    continue
                deprecated = bool(DEPRECATED_RE.search(prev))
                break
        top_level = len(code) - len(code.lstrip()) == 0
        constants = (
            extract_enum_constants(code_lines, idx) if kind == "enum class" else []
        )
        declarations.append(
            {
                "name": name,
                "kind": kind,
                "file": rel,
                "line": idx + 1,
                "package": package,
                "top_level": top_level,
                "deprecated": deprecated,
                "constants": constants,
            }
        )
    return declarations, len(raw_lines)


def overlap(a, b):
    """常量集合重叠度：交集 / 较薄集合；空集合按 0 计。"""
    if not a or not b:
        return 0.0
    inter = len(set(a) & set(b))
    return inter / min(len(a), len(b))


def suggest_source(records, file_line_map):
    """建议唯一源：路径段数更少 → 文件行数更多 → 路径字典序。"""
    def key(rec):
        depth = rec["file"].count("/")
        return (depth, -file_line_map.get(rec["file"], 0), rec["file"])

    return sorted(records, key=key)[0]


def detect(declarations, file_line_map):
    """返回 (硬冲突列表, 候选提示列表)；每条含类型名 / 位置 / 重叠度 / 判定类型。"""
    conflicts = []
    candidates = []

    # ③ 同文件同名：顶层且同种类同名重复判红；object + data class 同件异种类是
    #    Kotlin 持有件 / DTO 惯例，嵌套结果态子类按外层成域，均豁免。
    by_file_kind_name = {}
    for rec in declarations:
        by_file_kind_name.setdefault(
            (rec["file"], rec["kind"], rec["name"]), []
        ).append(rec)
    for (_, _, name), recs in by_file_kind_name.items():
        tops = [r for r in recs if r["top_level"]]
        if len(tops) > 1:
            conflicts.append(
                {
                    "type": "同文件同名",
                    "name": name,
                    "locs": tops,
                    "overlap": "同件内顶层同种类重复",
                    "suggest": suggest_source(tops, file_line_map),
                }
            )

    # ① 同名跨文件：
    #    - 同包同名 ≥2 文件：直接判红（同包重名无可争议）。
    #    - 跨包同名：枚举常量重叠 ≥80% 判红；其余跨包惯例名（理由 / 方向 /
    #      状态枚举、data/sealed/object）列候选，交人工复核。
    by_name = {}
    for rec in declarations:
        by_name.setdefault(rec["name"], []).append(rec)
    for name, recs in by_name.items():
        files = {r["file"] for r in recs}
        if len(files) < 2:
            continue
        kept = [r for r in recs if not r["deprecated"]]
        if len({r["file"] for r in kept}) < 2:
            continue  # 其余副本均带弃用注解，豁免。

        tops = [r for r in kept if r["top_level"]]
        nested = [r for r in kept if not r["top_level"]]

        # 顶层：同包同名 ≥2 文件判红；跨包同名按枚举常量重叠度分流。
        by_pkg = {}
        for r in tops:
            by_pkg.setdefault(r["package"], []).append(r)
        hard_pkg = {pkg for pkg, rs in by_pkg.items() if len({x["file"] for x in rs}) >= 2}
        for pkg in sorted(hard_pkg):
            pkg_recs = by_pkg[pkg]
            pair_locs = []
            seen = set()
            for r in pkg_recs:
                if r["file"] not in seen:
                    pair_locs.append(r)
                    seen.add(r["file"])
            conflicts.append(
                {
                    "type": "同名跨文件",
                    "name": f"{name}（包 {pkg}）",
                    "locs": pair_locs,
                    "overlap": "顶层同包同名跨文件",
                    "suggest": suggest_source(pair_locs, file_line_map),
                }
            )

        cross_tops = [r for r in tops if r["package"] not in hard_pkg]
        cross_enums = [r for r in cross_tops if r["kind"] == "enum class"]
        if len(cross_enums) >= 2:
            ov = overlap(cross_enums[0]["constants"], cross_enums[1]["constants"])
            if ov >= OVERLAP_THRESHOLD:
                conflicts.append(
                    {
                        "type": "同名跨文件",
                        "name": name,
                        "locs": cross_enums,
                        "overlap": "跨包枚举同名（常量重叠度 %.0f%%）" % (ov * 100),
                        "suggest": suggest_source(cross_enums, file_line_map),
                    }
                )
            else:
                candidates.append(
                    {
                        "type": "跨包枚举同名（常量低重叠，待复核）",
                        "name": name,
                        "locs": cross_enums,
                        "overlap": "常量重叠度 %.0f%%" % (ov * 100),
                    }
                )
        elif len(cross_tops) >= 2:
            candidates.append(
                {"type": "跨包类型同名（惯例名待复核）", "name": name, "locs": cross_tops}
            )

        # 嵌套：仅枚举带常量证据判红；嵌套 data/sealed/object 惯例名列候选。
        nested_enums = [r for r in nested if r["kind"] == "enum class"]
        if len({r["file"] for r in nested_enums}) >= 2:
            ov = overlap(nested_enums[0]["constants"], nested_enums[1]["constants"])
            if ov >= OVERLAP_THRESHOLD:
                conflicts.append(
                    {
                        "type": "同名跨文件",
                        "name": name,
                        "locs": nested_enums,
                        "overlap": "嵌套枚举同名（常量重叠度 %.0f%%）" % (ov * 100),
                        "suggest": suggest_source(nested_enums, file_line_map),
                    }
                )
            else:
                candidates.append(
                    {
                        "type": "嵌套枚举同名（常量低重叠，待复核）",
                        "name": name,
                        "locs": nested_enums,
                        "overlap": "常量重叠度 %.0f%%" % (ov * 100),
                    }
                )
        elif nested:
            candidates.append(
                {"type": "嵌套类型同名（惯例名待复核）", "name": name, "locs": nested}
            )

    # ② 近名枚举副本：名不同、较薄集合 ≥3、常量 ≥80% 重叠；与 ① 不重复计。
    enum_recs = [r for r in declarations if r["kind"] == "enum class"]
    for i in range(len(enum_recs)):
        for j in range(i + 1, len(enum_recs)):
            a, b = enum_recs[i], enum_recs[j]
            if a["file"] == b["file"] or a["name"] == b["name"]:
                continue
            if min(len(a["constants"]), len(b["constants"])) < MIN_ENUM_SIZE:
                continue  # 2 值通用小枚举不进近名副本判定。
            ov = overlap(a["constants"], b["constants"])
            if ov < OVERLAP_THRESHOLD:
                continue
            conflicts.append(
                {
                    "type": "近名枚举副本",
                    "name": f"{a['name']} ↔ {b['name']}",
                    "locs": [a, b],
                    "overlap": "常量重叠度 %.0f%%（交集 %d / 较薄 %d）"
                    % (
                        ov * 100,
                        len(set(a["constants"]) & set(b["constants"])),
                        min(len(a["constants"]), len(b["constants"])),
                    ),
                    "suggest": suggest_source([a, b], file_line_map),
                }
            )
    return conflicts, candidates


def check(core_dir: str):
    """全量扫描；返回退出码、输出行列表与统计计数。"""
    if not os.path.isdir(core_dir):
        print(f"✗ 环境错误：扫描根不存在或不是目录：{core_dir}")
        return 3, [], {"files": 0, "types": 0, "conflicts": 0}

    kt_files = []
    for base, _, files in os.walk(core_dir):
        for fn in files:
            if fn.endswith(".kt"):
                kt_files.append(os.path.join(base, fn))
    kt_files.sort()

    declarations = []
    file_line_map = {}
    for abs_path in kt_files:
        rel = os.path.relpath(abs_path, ROOT).replace(os.sep, "/")
        decls, line_count = scan_file(abs_path, rel)
        declarations.extend(decls)
        file_line_map[rel] = line_count

    conflicts, candidates = detect(declarations, file_line_map)

    out = []
    out.append(f"扫描根：{os.path.relpath(core_dir, ROOT).replace(os.sep, '/')}")
    out.append(f"类型副本冲突 {len(conflicts)} 条（内核 .kt {len(kt_files)} / 抽取类型 {len(declarations)}）：")
    for c in conflicts:
        out.append(f"  ✗ [{c['type']}] {c['name']}")
        for loc in c["locs"]:
            out.append(f"      - {loc['file']}:{loc['line']}（{loc['kind']}）")
        out.append(f"      重叠度：{c['overlap']}")
        out.append(f"      建议唯一源：{c['suggest']['file']}:{c['suggest']['line']}"
                   "（路径最浅 / 行数最多规则）")

    if candidates:
        out.append(f"候选提示 {len(candidates)} 条（不计冲突数，交人工复核）：")
        for c in candidates:
            locs = "；".join(f"{r['file']}:{r['line']}" for r in c["locs"])
            ov = c.get("overlap", "惯例名重名")
            out.append(f"  · [{c['type']}] {c['name']}｜{locs}｜{ov}")

    if not conflicts:
        out.append(
            f"TYPE-DUP: PASS（文件 {len(kt_files)} / 类型 {len(declarations)} / 冲突 0）"
        )
        return 0, out, {"files": len(kt_files), "types": len(declarations), "conflicts": 0}

    out.append(f"TYPE-DUP: FAIL（冲突 {len(conflicts)}）")
    return 1, out, {
        "files": len(kt_files),
        "types": len(declarations),
        "conflicts": len(conflicts),
    }


def _write_kt(root: str, name: str, src: str) -> str:
    os.makedirs(root, exist_ok=True)
    p = os.path.join(root, name)
    with open(p, "w", encoding="utf-8") as f:
        f.write(src)
    return p


def selftest() -> int:
    """双向自测：四类夹具各判各的；正样本零误报；夹具临时目录自删。"""
    # 夹具一：同名两份枚举 → ① 同名跨文件判红。
    dup_name = tempfile.mkdtemp(prefix="type-dup-selftest-")
    try:
        _write_kt(
            dup_name, "Alpha.kt",
            "package io.legado.app.core.demo\n\n"
            "enum class AnomalyType { MARS, COMET, SOLAR, LUNAR, GUEST }\n",
        )
        _write_kt(
            dup_name, "Beta.kt",
            "package io.legado.app.core.demo\n\n"
            "enum class AnomalyType { MARS, COMET, SOLAR, LUNAR, GUEST }\n",
        )
        rc, out, stats = check(dup_name)
        assert rc == 1 and stats["conflicts"] >= 1, (
            f"同名两份应 FAIL 且冲突 ≥1，rc={rc}，输出：\n" + "\n".join(out)
        )
        assert any(c["type"] == "同名跨文件" for c in _conflicts(dup_name)), (
            "夹具一应命中「同名跨文件」（W5 正向计数）"
        )
        print("[selftest] 同名两份红通路 OK")
    finally:
        shutil.rmtree(dup_name, ignore_errors=True)

    # 夹具二：近名枚举，常量 4/5=80% 重叠 → ② 近名枚举副本判红。
    near = tempfile.mkdtemp(prefix="type-dup-selftest-")
    try:
        _write_kt(
            near, "Foo.kt",
            "package io.legado.app.core.demo\n\n"
            "enum class Foo { A, B, C, D, E }\n",
        )
        _write_kt(
            near, "Bar.kt",
            "package io.legado.app.core.demo\n\n"
            "enum class Bar { A, B, C, D, F }\n",
        )
        rc, out, stats = check(near)
        assert rc == 1 and stats["conflicts"] >= 1, (
            f"近名枚举应 FAIL 且冲突 ≥1，rc={rc}，输出：\n" + "\n".join(out)
        )
        assert any(c["type"] == "近名枚举副本" for c in _conflicts(near)), (
            "夹具二应命中「近名枚举副本」（W5 正向计数）"
        )
        print("[selftest] 近名枚举重叠红通路 OK")
    finally:
        shutil.rmtree(near, ignore_errors=True)

    # 夹具三：同一文件内同名 data class 重复 → ③ 同文件同名判红。
    same_file = tempfile.mkdtemp(prefix="type-dup-selftest-")
    try:
        _write_kt(
            same_file, "Same.kt",
            "package io.legado.app.core.demo\n\n"
            "data class Dup(val x: Int)\n\n"
            "data class Dup(val x: Int, val y: String)\n",
        )
        rc, out, stats = check(same_file)
        assert rc == 1 and stats["conflicts"] >= 1, (
            f"同文件重复应 FAIL 且冲突 ≥1，rc={rc}，输出：\n" + "\n".join(out)
        )
        assert any(c["type"] == "同文件同名" for c in _conflicts(same_file)), (
            "夹具三应命中「同文件同名」（W5 正向计数）"
        )
        print("[selftest] 同文件重复红通路 OK")
    finally:
        shutil.rmtree(same_file, ignore_errors=True)

    # 夹具四：仅一份、类型名互不重复 → 零冲突不误报。
    single = tempfile.mkdtemp(prefix="type-dup-selftest-")
    try:
        _write_kt(
            single, "Only.kt",
            "package io.legado.app.core.demo\n\n"
            "enum class Mode { LIGHT, MEDIUM, HEAVY }\n\n"
            "sealed interface Outcome\n\n"
            "data class Entry(val label: String) : Outcome\n\n"
            "object Registry\n",
        )
        rc, out, stats = check(single)
        assert rc == 0 and stats["conflicts"] == 0, (
            f"仅一份正样本应 PASS 且冲突 0，rc={rc}，输出：\n" + "\n".join(out)
        )
        print("[selftest] 仅一份正样本绿通路 OK（零误报）")
    finally:
        shutil.rmtree(single, ignore_errors=True)

    print("[selftest] 夹具已自删，四类双向自测通过。")
    print("SELF-TEST: PASS")
    return 0


def _conflicts(root: str):
    """自测辅助：直接取 detect 硬冲突列表，便于按判定类型断言。"""
    declarations = []
    line_map = {}
    for base, _, files in os.walk(root):
        for fn in sorted(files):
            if fn.endswith(".kt"):
                p = os.path.join(base, fn)
                rel = os.path.relpath(p, ROOT).replace(os.sep, "/")
                decls, lines = scan_file(p, rel)
                declarations.extend(decls)
                line_map[rel] = lines
    conflicts, _ = detect(declarations, line_map)
    return conflicts


if __name__ == "__main__":
    if "--self-test" in sys.argv or "--selftest" in sys.argv:
        sys.exit(selftest())
    rc, lines, _ = check(CORE_DIR)
    print("\n".join(lines))
    sys.exit(rc)
