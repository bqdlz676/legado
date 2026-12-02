#!/usr/bin/env python3
# -*- coding: utf-8 -*-
""":core 公开入口签名快照与漂移检测（2026-12-02 A 段写码期）。

这份脚本干什么：把 `core/src/main/java/io/legado/app/core/**/*.kt` 里
顶层 object / class / interface（含其嵌套成员声明）中的**公开 fun** 签名
逐字抽出来，与 `docs/接线-签名快照-20261202.md` 里冻结的基线逐条比对；
新增函数、删除函数、签名改动三类漂移都报出来。

为什么需要这个闸：B 段接线按快照对端口与宿主签名咬合；后续单子若悄悄改了
公开 fun 的参数/返回类型/可见性，接线层会在编译期才炸。快照是契约基线，
任何签名改动必须先改快照再改代码（见快照文档「冻结声明」小节）。

纳入口径（与快照文档一致，两处不许分叉）：
- 容器：文件顶层的 object / class / interface / fun interface / sealed interface
  / sealed class / enum class / data object，以及它们内部嵌套的同类声明；
- 函数：容器内的公开 fun（默认可见性或显式 `public`）；
- 记录字段：域目录、文件相对路径、所属符号、函数名、泛型参数、接收器、
  完整参数列表（逐字）、返回类型（逐字）、是否 suspend、是否 inline。

排除口径（不进基线，只在快照「范围外与未抓到清单」计数留痕）：
- `private` / `protected` / `internal` 成员 fun；
- 顶层自由函数 / 顶层扩展函数（不属于任何 object/class/interface）；
- 成员函数函数体内声明的局部 fun（实现细节，按花括号深度识别，不构成对外契约）；
- `fun interface` 声明本身（它是接口，不是函数；其成员 fun 照常纳入）。

提取口径：注释与字符串先掩码（不计括号/花括号）；多行签名按括号配平累积；
参数列表与返回类型只做「空白归一」（折行并入单空格、去首尾空白），类型名
一律照抄源码，不做规范化、不补全限定名。

退出码：
- rc=0 无漂移；rc=1 有漂移；rc=2 快照文件缺失；rc=3 扫描根环境错误。

用法（跑在仓库根）：
    python3 data_scripts/check-signature-snapshot.py
    python3 data_scripts/check-signature-snapshot.py --selftest
"""
import os
import re
import shutil
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CORE_REL = os.path.join("core", "src", "main", "java", "io", "legado", "app", "core")
SNAPSHOT_REL = os.path.join("docs", "接线-签名快照-20261202.md")

SEP = "｜"  # 行内分隔符（全角竖线，快照与检测器共用）
DASH = "-"

# 声明：object / class / interface（含 sealed/data/enum/inner/value 等前缀）。
DECL_RE = re.compile(
    r"^\s*(?:@[\w.]+(?:\([^)]*\))?\s+)*"
    r"(?:(?:public|private|protected|internal)\s+)?"
    r"(?:open\s+|abstract\s+|sealed\s+|data\s+|enum\s+|inner\s+|value\s+|tailrec\s+)*"
    r"(?P<kind>object|class|interface)\s+(?P<name>[A-Za-z_]\w*)"
)
FUN_INTERFACE_RE = re.compile(
    r"^\s*fun\s+interface\s+(?P<name>[A-Za-z_]\w*)"
)
# companion object：可有具名或匿名（匿名记为 companion）；DECL_RE 前缀不含 companion。
COMPANION_RE = re.compile(
    r"^\s*(?:(?:public|private|protected|internal)\s+)?companion\s+object\s+(?P<name>[A-Za-z_]\w*)?"
)
# 函数声明：fun 前允许一串修饰符；可见性单独抓。
FUN_RE = re.compile(
    r"^\s*(?:(?P<vis>public|private|protected|internal)\s+)?"
    r"(?:@[\w.]+(?:\([^)]*\))?\s+)*"
    r"(?:open\s+|abstract\s+|override\s+|final\s+|suspend\s+|inline\s+|"
    r"tailrec\s+|operator\s+|infix\s+|external\s+)*fun\b"
)

def mask_lines(text):
    """把注释与字符串字面量掩码掉（逐行处理，块注释状态跨行保持）。

    只用于括号 / 花括号配平与修饰符识别；不保留其文本。逐行处理是为了
    保证输出行数与源码严格一致，避免行号位移让后续定位对错行。
    """
    out = []
    in_block = False
    for line in text.splitlines():
        res = []
        i, n = 0, len(line)
        state = "code"  # code / str / char
        while i < n:
            c = line[i]
            if in_block:
                if c == "*" and i + 1 < n and line[i + 1] == "/":
                    in_block = False
                    i += 2
                else:
                    i += 1
                continue
            if state == "code":
                if c == "/" and i + 1 < n and line[i + 1] == "/":
                    break
                if c == "/" and i + 1 < n and line[i + 1] == "*":
                    in_block = True
                    i += 2
                    continue
                if c == '"':
                    state = "str"
                    i += 1
                    continue
                if c == "'":
                    state = "char"
                    i += 1
                    continue
                res.append(c)
                i += 1
                continue
            # 字符串 / 字符字面量内部不计括号
            if c == "\\":
                i += 2
                continue
            if (state == "str" and c == '"') or (state == "char" and c == "'"):
                state = "code"
            i += 1
        out.append("".join(res))
    return out


def _balanced(text, open_ch, close_ch):
    depth = 0
    for c in text:
        if c == open_ch:
            depth += 1
        elif c == close_ch:
            depth -= 1
    return depth == 0


def _match_balanced(text, start, open_ch, close_ch):
    """从 start 的开括号起，返回收紧括号的下标；不配平返回 -1。"""
    depth = 0
    for i in range(start, len(text)):
        if text[i] == open_ch:
            depth += 1
        elif text[i] == close_ch:
            depth -= 1
            if depth == 0:
                return i
    return -1


def _collapse_ws(text):
    return re.sub(r"\s+", " ", text).strip()


def parse_signature(text):
    """从 fun 声明整段（多行已并入单空格）解析签名字段；失败返回 None。"""
    m = FUN_RE.search(text)
    if not m:
        return None
    tail = text[m.end():].lstrip()
    generics = DASH
    receiver = DASH
    # 泛型 <...>（可嵌套）
    if tail.startswith("<"):
        end = _match_balanced(tail, 0, "<", ">")
        if end < 0:
            return None
        generics = _collapse_ws(tail[1:end])
        tail = tail[end + 1:].lstrip()
    # 先定位参数开括号；括号前是「接收器.函数名」或裸函数名。
    paren = tail.find("(")
    if paren < 0:
        return None
    head = tail[:paren].strip()
    rest = tail[paren:]
    if "." in head:
        receiver, name = head.rsplit(".", 1)
        receiver = _collapse_ws(receiver)
        name = name.strip()
    else:
        name = head
    if not re.match(r"^[A-Za-z_]\w*$", name):
        return None
    # 参数列表：配平括号
    close = _match_balanced(rest, 0, "(", ")")
    if close < 0:
        return None
    params = _collapse_ws(rest[1:close])
    after = rest[close + 1:].strip()
    # 返回类型：冒号起，到 = 或 { 或 where 止
    returns = DASH
    if after.startswith(":"):
        after = after[1:].strip()
        cut = re.search(r"[={]|\bwhere\b", after)
        returns = _collapse_ws(after[:cut.start()] if cut else after)
    suspend = "是" if re.search(r"\bsuspend\b", text) else "否"
    inline = "是" if re.search(r"\binline\b", text) else "否"
    return {
        "name": name,
        "generics": generics,
        "receiver": receiver,
        "params": params,
        "returns": returns,
        "suspend": suspend,
        "inline": inline,
    }


def _domain_of(rel_file):
    # rel_file 形如 core/src/main/java/io/legado/app/core/<domain>/...
    marker = os.path.join("core", "src", "main", "java", "io", "legado", "app", "core")
    if rel_file.startswith(marker + os.sep):
        rest = rel_file[len(marker) + 1:]
        return rest.split(os.sep)[0]
    return DASH


def parse_file(path, repo_root):
    """解析单文件，返回 (records, excluded, missed, free_funcs, local_funcs)。

    local_funcs：成员函数函数体内声明的局部 fun（实现细节，不进公开基线）。
    """
    records, excluded, missed, free_funcs, local_funcs = [], [], [], [], []
    with open(path, encoding="utf-8", errors="ignore") as f:
        text = f.read()
    masked = mask_lines(text)
    raw = text.splitlines()
    rel_file = os.path.relpath(path, repo_root)

    decl_stack = []  # {name, open_depth}；open_depth=容器开括号后的深度
    pending = None   # 声明头已见、但尚未见到 { 的容器名（多行主构造期间挂起）
    depth = 0
    i, L = 0, len(masked)
    while i < L:
        line_m = masked[i]
        line_r = raw[i] if i < len(raw) else ""
        enter_depth = depth  # 进入本行时的花括号深度（用于区分成员 fun 与局部 fun）
        decl_m = DECL_RE.match(line_m)
        comp_m = COMPANION_RE.match(line_m)
        fun_m = FUN_RE.search(line_m)
        # 遇到下一个声明/函数行，前序仍无括号的挂起声明按无体声明丢弃，
        # 不压入容器栈（无体类/对象不持有成员函数）。
        if decl_m or comp_m or fun_m:
            pending = None
        if FUN_INTERFACE_RE.match(line_m):
            pending = FUN_INTERFACE_RE.match(line_m).group("name")
        elif comp_m:
            pending = comp_m.group("name") or "companion"
        elif decl_m and not fun_m:
            pending = decl_m.group("name")
        elif fun_m:
            vis_m = FUN_RE.search(line_m)
            vis = vis_m.group("vis") if vis_m and vis_m.group("vis") else "public"
            # 累积多行签名，直到括号配平
            buf = [line_m]
            j = i
            while not _balanced("".join(buf), "(", ")") and j + 1 < L:
                j += 1
                buf.append(masked[j])
            decl_text = _collapse_ws(" ".join(buf))
            parsed = parse_signature(decl_text)
            if vis in ("private", "protected", "internal"):
                excluded.append((i + 1, line_r.strip()))
            elif parsed is None:
                missed.append((i + 1, line_r.strip()))
            elif not decl_stack:
                free_funcs.append((i + 1, line_r.strip()))
            elif enter_depth > decl_stack[-1]["open_depth"]:
                # 落在某成员函数函数体内（深度比容器开括号更深），是局部 fun，不进基线。
                local_funcs.append((i + 1, line_r.strip()))
            else:
                symbol = ".".join(d["name"] for d in decl_stack)
                records.append({
                    "domain": _domain_of(rel_file),
                    "file": rel_file,
                    "symbol": symbol,
                    "name": parsed["name"],
                    "generics": parsed["generics"],
                    "receiver": parsed["receiver"],
                    "params": parsed["params"],
                    "returns": parsed["returns"],
                    "suspend": parsed["suspend"],
                    "inline": parsed["inline"],
                })
        depth += line_m.count("{") - line_m.count("}")
        # 挂起声明在本行见到开括号才正式压栈；容器深度回落到其开括号深度之下才弹出。
        if pending is not None and "{" in line_m:
            decl_stack.append({"name": pending, "open_depth": depth})
            pending = None
        while decl_stack and depth < decl_stack[-1]["open_depth"]:
            decl_stack.pop()
        i += 1
    return records, excluded, missed, free_funcs, local_funcs


def scan_source(core_root):
    """扫 core 源码，返回 (records, stats)。"""
    records = []
    excl_count = missed_count = free_count = local_count = 0
    kt_files = []
    for base, _, files in os.walk(core_root):
        for fn in files:
            if fn.endswith(".kt"):
                kt_files.append(os.path.join(base, fn))
    for path in sorted(kt_files):
        rec, excl, missed, free, local = parse_file(path, ROOT)
        records.extend(rec)
        excl_count += len(excl)
        missed_count += len(missed)
        free_count += len(free)
        local_count += len(local)
    stats = {
        "files": len(kt_files),
        "records": len(records),
        "excluded": excl_count,
        "missed": missed_count,
        "free": free_count,
        "local": local_count,
    }
    return records, stats


def _sig_tuple(r):
    return (r["generics"], r["receiver"], r["params"], r["returns"],
            r["suspend"], r["inline"])


def _index(records):
    idx = {}
    for r in records:
        idx.setdefault((r["file"], r["symbol"], r["name"]), []).append(r)
    return idx


def _fmt(r):
    head = "%s.%s" % (r["symbol"], r["name"])
    return "%s(%s): %s" % (head, r["params"] or DASH, r["returns"] or DASH)


def compare(src_records, snap_records):
    """返回 (report_lines, drift_count, added, removed, changed)。"""
    src_idx, snap_idx = _index(src_records), _index(snap_records)
    added, removed, changed = [], [], []
    lines = []

    for key, tuples in src_idx.items():
        if key not in snap_idx:
            added.extend(tuples)
            continue
        snap_pool = snap_idx[key][:]
        for t in tuples:
            match = next((x for x in snap_pool if _sig_tuple(x) == _sig_tuple(t)), None)
            if match is not None:
                snap_pool.remove(match)
            else:
                # 同名重载签名对不上：记为改动；消费同名旧签名，不重复计入删除。
                changed.append((key, t))
                if snap_pool:
                    snap_pool.pop(0)
        # 快照里有、源码里已无的重载，才是真删除。
        removed.extend(snap_pool)
    for key, tuples in snap_idx.items():
        if key not in src_idx:
            removed.extend(tuples)

    for r in added:
        lines.append("+ 新增函数: %s :: %s" % (r["file"], _fmt(r)))
    for r in removed:
        lines.append("- 删除函数: %s :: %s" % (r["file"], _fmt(r)))
    for key, t in changed:
        # 找快照里同名旧签名做对照
        old = next((x for x in snap_idx.get(key, [])), None)
        old_s = _fmt(old) if old else DASH
        lines.append("~ 签名改动: %s :: %s" % (t["file"], _fmt(t)))
        lines.append("    旧: %s" % old_s)
        lines.append("    新: %s" % _fmt(t))

    drift = len(added) + len(removed) + len(changed)
    return lines, drift, added, removed, changed


def parse_snapshot(md_text):
    """从快照 md 解析记录行；记录行格式：- 域｜文件｜符号｜函数名｜泛型｜接收器｜参数｜返回｜suspend｜inline。"""
    records = []
    for raw in md_text.splitlines():
        line = raw.strip()
        if not line.startswith("- "):
            continue
        body = line[2:].strip()
        parts = [p.strip() for p in body.split(SEP)]
        if len(parts) != 10:
            continue
        domain, file, symbol, name, generics, receiver, params, returns, suspend, inline = parts
        records.append({
            "domain": domain,
            "file": file,
            "symbol": symbol,
            "name": name,
            "generics": generics,
            "receiver": receiver,
            "params": params,
            "returns": returns,
            "suspend": suspend,
            "inline": inline,
        })
    return records


def main(argv):
    do_selftest = "--selftest" in argv
    if do_selftest:
        return selftest()

    core_root = os.path.join(ROOT, CORE_REL)
    snap_path = os.path.join(ROOT, SNAPSHOT_REL)
    if not os.path.isdir(core_root):
        print("✗ 环境错误：core 扫描根不存在：%s" % core_root)
        return 3
    if not os.path.isfile(snap_path):
        print("✗ 快照文件缺失：%s" % snap_path)
        return 2

    with open(snap_path, encoding="utf-8", errors="ignore") as f:
        snap_records = parse_snapshot(f.read())
    src_records, stats = scan_source(core_root)
    lines, drift, added, removed, changed = compare(src_records, snap_records)

    snap_files = sorted({r["file"] for r in snap_records})
    src_files = sorted({r["file"] for r in src_records})
    n_files = len(snap_files) if snap_files else len(src_files)

    if stats["missed"]:
        print("⚠ 正则未抓到的签名 %d 条（须人工核对是否漏纳基线）" % stats["missed"])
    if lines:
        print("签名漂移明细：")
        for ln in lines:
            print("  " + ln)
    print("快照基线函数 %d / 源码实抓函数 %d / 纳入基线文件 %d（源码扫描 .kt %d）"
          % (len(snap_records), len(src_records), n_files, stats["files"]))
    if drift == 0:
        print("SIGNATURE-SNAPSHOT: PASS（文件 %d / 函数 %d / 漂移 0）" % (n_files, len(snap_records)))
        return 0
    print("SIGNATURE-SNAPSHOT: FAIL（文件 %d / 函数 %d / 漂移 %d）" % (n_files, len(snap_records), drift))
    return 1


# --------------------------------------------------------------------------- #
# 双向自测：正样本绿、改签名红、加函数红、删函数红；夹具 tempfile 自删。
# --------------------------------------------------------------------------- #

def _write_kt(root, name, src):
    os.makedirs(root, exist_ok=True)
    p = os.path.join(root, name)
    with open(p, "w", encoding="utf-8") as f:
        f.write(src)
    return p


def _build_snapshot(records):
    lines = ["# 签名快照（自测夹具）", "", "## 签名清单", ""]
    for r in records:
        lines.append("- " + SEP.join([
            r["domain"], r["file"], r["symbol"], r["name"], r["generics"],
            r["receiver"], r["params"], r["returns"], r["suspend"], r["inline"],
        ]))
    return "\n".join(lines) + "\n"


def selftest():
    good_root = tempfile.mkdtemp(prefix="sig-snap-selftest-")
    try:
        core = os.path.join(good_root, CORE_REL)
        kt = ("package io.legado.app.core.demo\n\n"
              "interface DemoPort {\n"
              "    fun nowMillis(): Long\n"
              "    fun <T> pick(list: List<T>): T?\n"
              "}\n\n"
              "object DemoReducer {\n"
              "    fun reduce(state: String,\n"
              "               step: Int = 0): String = state\n"
              "    fun outer(): Int {\n"
              "        fun innerLocal(): Int = 2\n"
              "        return innerLocal()\n"
              "    }\n"
              "    private fun secret(): Int = 1\n"
              "}\n")
        _write_kt(core, "Demo.kt", kt)
        records, stats = scan_source(core)
        assert len(records) == 4, "应抓到 4 条公开成员 fun，实抓 %d" % len(records)
        assert stats["local"] == 1, "函数体内局部 fun 应剔出基线，实剔 %d" % stats["local"]
        snap_md = _build_snapshot(records)

        snap_dir = os.path.join(good_root, "docs")
        os.makedirs(snap_dir, exist_ok=True)
        snap_p = os.path.join(snap_dir, "接线-签名快照-20261202.md")
        with open(snap_p, "w", encoding="utf-8") as f:
            f.write(snap_md)

        # 临时改 ROOT 指向夹具：通过环境变量不可行，这里直接调内部函数比对。
        snap_records = parse_snapshot(snap_md)
        lines, drift, _, _, _ = compare(records, snap_records)
        assert drift == 0, "正样本应无漂移，明细：%s" % lines
        print("[selftest] 正样本（4 条公开成员 fun + 1 条局部 fun 剔出，与快照一致）绿通路 OK")

        # 改签名：返回类型 Long → Int，必须判改动。
        kt2 = kt.replace("fun nowMillis(): Long", "fun nowMillis(): Int")
        _write_kt(core, "Demo.kt", kt2)
        src2, _ = scan_source(core)
        lines2, drift2, _, _, _ = compare(src2, snap_records)
        assert drift2 == 1 and any("签名改动" in x for x in lines2), "改返回类型应报 1 条改动"
        print("[selftest] 改返回类型 Long→Int 红通路 OK")

        # 加函数：必须报新增（新函数加到 object 成员内，不是文件顶层）。
        kt3 = kt2.replace(
            "    private fun secret(): Int = 1\n}",
            "    fun extra(flag: Boolean): Unit = Unit\n    private fun secret(): Int = 1\n}")
        _write_kt(core, "Demo.kt", kt3)
        src3, _ = scan_source(core)
        lines3, drift3, added, _, _ = compare(src3, snap_records)
        assert len(added) == 1 and any("新增函数" in x for x in lines3), "加函数应报 1 条新增"
        print("[selftest] 新增函数红通路 OK")

        # 删函数：必须报删除。
        kt4 = kt.replace("    fun <T> pick(list: List<T>): T?\n", "")
        _write_kt(core, "Demo.kt", kt4)
        src4, _ = scan_source(core)
        lines4, drift4, _, removed, _ = compare(src4, snap_records)
        assert len(removed) == 1 and any("删除函数" in x for x in lines4), "删函数应报 1 条删除"
        print("[selftest] 删除函数红通路 OK")
    finally:
        shutil.rmtree(good_root, ignore_errors=True)

    # 环境错误：扫描根不存在。
    missing = os.path.join(tempfile.gettempdir(), "no-such-core-root-xyz")
    records_m, stats_m = scan_source(missing)
    assert records_m == [] and stats_m["files"] == 0, "不存在根应返回空集"
    print("[selftest] 边界·扫描根不存在空集 OK")
    print("[selftest] 夹具已自删，双向自测通过。")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
