#!/usr/bin/env python3
# 只读扫描：core/main 与 core/test 下 .kt，比对声明集合 vs import 集合。
# 不编译、不 git、不碰 app/ 与 build/。
import os, re, json

BASE = "/home/user/Doubao/chats/38454122521460994/legado"
MAIN = os.path.join(BASE, "core/src/main/java/io/legado/app/core")
TEST = os.path.join(BASE, "core/src/test/java/io/legado/app/core")
OUT_MD = os.path.join(BASE, "docs/未解析引用扫描-20261208.md")

MODIFIERS = {"public","internal","private","protected","open","abstract","sealed",
             "annotation","inline","tailrec","operator","infix",
             "external","const","suspend","final","actual","expect","override",
             "lateinit","companion"}  # 注意：enum/data 是声明关键字，不能当修饰符吃掉
DECL_KINDS = {"object","class","interface","typealias","fun"}
IDENT_RE = re.compile(r'^([A-Za-z_][A-Za-z0-9_]*)')
PKG_RE = re.compile(r'^\s*package\s+([\w.]+)')
IMPORT_RE = re.compile(r'^\s*import\s+(io\.legado\.[\w.]+)(\.\*)?\s*(?:as\s+[A-Za-z_]\w*)?\s*$')
PROP_RE = re.compile(
    r'^\s*(?:@[\w.]+\s+)*'
    r'(?:(?:public|internal|private|protected|open|abstract|sealed|data|enum|annotation|'
    r'inline|tailrec|operator|infix|external|const|suspend|final|actual|expect|override|'
    r'lateinit)\s+)*'
    r'(val|var)\s+([A-Za-z_][A-Za-z0-9_]*)'
)

def strip_noise(text):
    """剥离注释与字符串，避免其中的花括号干扰嵌套层级统计。"""
    out = []
    i, n = 0, len(text)
    while i < n:
        c = text[i]
        if c == '/' and i+1 < n and text[i+1] == '/':
            j = text.find('\n', i); i = n if j == -1 else j
        elif c == '/' and i+1 < n and text[i+1] == '*':
            j = text.find('*/', i+2); i = n if j == -1 else j+2
        elif c == '"' and i+2 < n and text[i+1] == '"' and text[i+2] == '"':
            j = text.find('"""', i+3); i = n if j == -1 else j+3
        elif c == '"':
            j = i+1
            while j < n:
                if text[j] == '\\': j += 2; continue
                if text[j] == '"': break
                j += 1
            i = j+1
        elif c == "'":
            j = i+1
            while j < n:
                if text[j] == '\\': j += 2; continue
                if text[j] == "'": break
                j += 1
            i = j+1
        else:
            out.append(c); i += 1
    return ''.join(out)

def walk(root):
    for dp, _, fns in os.walk(root):
        for fn in fns:
            if fn.endswith('.kt'):
                yield os.path.join(dp, fn)

def match_decl(line):
    """返回 (kind, name, is_companion)；非声明行返回 None。"""
    toks = line.split()
    i = 0
    while i < len(toks) and toks[i].startswith('@'):
        i += 1
    companion = False
    while i < len(toks) and toks[i].rstrip(':') in MODIFIERS:
        if toks[i] == "companion":
            companion = True
        i += 1
    if i >= len(toks): return None
    head = toks[i]
    if head == "fun" and i+1 < len(toks) and toks[i+1] == "interface":
        kind = "interface"; i += 2
    elif head in ("enum", "data", "value"):
        if i+1 < len(toks) and toks[i+1] == "class":
            kind = "enumclass" if head == "enum" else "class"; i += 2
        elif i+1 < len(toks) and toks[i+1] == "object":
            kind = "object"; i += 2
        else:
            return None
    elif head in DECL_KINDS:
        kind = head; i += 1
    else:
        return None
    # 匿名 companion object（companion object { ... }）无类型名，用 None 标记
    if i >= len(toks):
        return (kind, None, companion) if companion else None
    m = IDENT_RE.match(toks[i])
    if not m:
        return (kind, None, companion) if companion else None
    return kind, m.group(1), companion

def record_enum_entries(efq, line, side, path, idx, decl_index):
    """枚举体内裸标识符（可带括号构造参数），支持条目与声明同行。"""
    body = line.split('{', 1)[1] if '{' in line else line
    for seg in body.split(','):
        tok = seg.strip().split('(')[0].strip().rstrip('{}').strip()
        m = IDENT_RE.match(tok)
        if m and m.group(1) not in MODIFIERS:
            decl_index.setdefault(efq + '.' + m.group(1),
                {"side": side, "file": path, "line": idx, "kind": "enumentry"})

def parse_file(path, side, decl_index, packages, import_records):
    with open(path, encoding='utf-8', errors='replace') as f:
        raw = f.read()
    lines = raw.splitlines()
    pkg = ""
    for ln in lines:
        m = PKG_RE.match(ln)
        if m:
            pkg = m.group(1); break
    if pkg:
        packages.add(pkg)

    clean = strip_noise(raw)
    clean_lines = clean.splitlines()

    # 栈元素：(fqname, open_brace_depth, is_companion, kind)
    stack = []
    depth = 0
    pending = None  # 构造签名跨多行、左花括号在后续行的声明
    for idx, line in enumerate(clean_lines, start=1):
        d = match_decl(line)
        if d:
            kind, name, is_companion = d
            parent = stack[-1][0] if stack else pkg
            if name is None:
                fq = parent + '.Companion'
            else:
                fq = name if not parent else parent + '.' + name
            decl_index[fq] = {"side": side, "file": path, "line": idx, "kind": kind}
            pending = None
            if '{' in line:
                stack.append((fq, depth, is_companion, kind))
            else:
                pending = (fq, depth, is_companion, kind)
            if kind == "enumclass":
                record_enum_entries(fq, line, side, path, idx, decl_index)
        else:
            if pending is not None and '{' in line:
                stack.append(pending)
                pending = None
            pm = PROP_RE.match(line)
            if pm:
                pname = pm.group(2)
                if stack:
                    cfq, _, ccomp, _ = stack[-1]
                    member_fq = cfq + '.' + pname
                    decl_index.setdefault(member_fq, {"side": side, "file": path, "line": idx, "kind": "property"})
                    if ccomp:
                        # companion 成员可经 Outer.Member 与 Outer.Companion.Member 两种形式导入
                        outer = cfq[:-len('.Companion')] if cfq.endswith('.Companion') else cfq
                        decl_index.setdefault(outer + '.' + pname, {"side": side, "file": path, "line": idx, "kind": "property"})
                else:
                    decl_index[pkg + '.' + pname] = {"side": side, "file": path, "line": idx, "kind": "property"}

            # enum 条目：枚举体内裸标识符（可带括号构造参数）
            if stack and stack[-1][3] == "enumclass":
                record_enum_entries(stack[-1][0], line, side, path, idx, decl_index)

        opens = line.count('{')
        closes = line.count('}')
        depth += opens - closes
        while stack and stack[-1][1] >= depth:
            stack.pop()

    for idx, line in enumerate(lines, start=1):
        mi = IMPORT_RE.match(line)
        if not mi: continue
        fq = mi.group(1)
        wildcard = mi.group(2) == '.*'
        if not fq.startswith('io.legado.app.core'):
            continue
        import_records.append({
            "fq": fq + (".*" if wildcard else ""), "wildcard": wildcard, "side": side,
            "file": path, "line": idx,
        })

def main():
    decl_index = {}
    packages = set()
    imports = []
    n_main = n_test = 0
    for root, side in ((MAIN, "main"), (TEST, "test")):
        for p in walk(root):
            parse_file(p, side, decl_index, packages, imports)
            if side == "main": n_main += 1
            else: n_test += 1

    unresolved = []
    wildcards = []
    for rec in imports:
        if rec["wildcard"]:
            wildcards.append(rec); continue
        fq = rec["fq"]
        if fq in decl_index: continue
        if any(d.startswith(fq + '.') for d in decl_index): continue
        if fq in packages: continue
        unresolved.append(rec)

    main_unres = [r for r in unresolved if r["side"] == "main"]
    test_unres = [r for r in unresolved if r["side"] == "test"]

    def fmt(rec):
        return f"- `{rec['fq']}` — `{rec['file']}:{rec['line']}`"

    os.makedirs(os.path.dirname(OUT_MD), exist_ok=True)
    with open(OUT_MD, 'w', encoding='utf-8') as f:
        f.write("# 未解析引用静态扫描（2026-12-08）\n\n")
        f.write(f"- 扫描范围：`core/src/main/java/io/legado/app/core/`、`core/src/test/java/io/legado/app/core/`\n")
        f.write(f"- main 侧 .kt 文件数：{n_main}；test 侧 .kt 文件数：{n_test}\n")
        f.write(f"- 声明索引条目数：{len(decl_index)}；core 前缀 import 条目数：{len(imports)}\n")
        f.write("- 判定口径：仅比对 `io.legado.app.core.**` 前缀的单类型 import；非 core 前缀（app/data 等跨模块类）按白名单跳过；通配 import 不计入未解析。\n")
        f.write("- 索引覆盖：顶层/嵌套 class/object/interface/enum class/data class/value class/fun interface/typealias/顶层 fun，顶层属性、object/companion 成员属性、enum 条目；局部声明、类型参数、构造参数不在索引内。\n")
        f.write("- 说明：本扫描为 CI 红取不到日志时的替代手段，只找最可能的编译错误源；静态文本比对可能存在误报，命中后需回源文件确认。\n\n")

        f.write("## 一、未解析 import\n\n")
        f.write(f"main 侧未解析：{len(main_unres)}；test 侧未解析：{len(test_unres)}。\n\n")
        f.write("### main 侧\n\n")
        if main_unres:
            for r in main_unres: f.write(fmt(r) + "\n")
        else:
            f.write("（无）\n")
        f.write("\n### test 侧\n\n")
        if test_unres:
            for r in test_unres: f.write(fmt(r) + "\n")
        else:
            f.write("（无）\n")

        f.write("\n## 二、通配 import 清单\n\n")
        f.write(f"共 {len(wildcards)} 条（不计入未解析）。\n\n")
        if wildcards:
            for r in wildcards: f.write(fmt(r) + "\n")
        else:
            f.write("（无）\n")

    print(json.dumps({
        "main_unresolved": len(main_unres),
        "test_unresolved": len(test_unres),
        "wildcards": len(wildcards),
        "main_files": n_main, "test_files": n_test,
        "decls": len(decl_index),
        "out": OUT_MD,
    }, ensure_ascii=False))

if __name__ == "__main__":
    main()
