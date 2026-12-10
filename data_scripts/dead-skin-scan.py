#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
旧皮不可达闭包扫描（T16）。

口径（只做可达性判断，不按"名字看起来旧"点名）：
1. 入口集 = AndroidManifest 声明的 activity/service/receiver/activity-alias
   + Application(.App) + Kotlin 中 Intent(this, X::class.java) / startActivity<X> /
   X.newIntent( 引用到的组件 + App.kt 直接引用到的类。
2. 引用图：每个 main 下 .kt 抽取 import 的 io.legado.app.* 类名与正文出现的
   io.legado.app.* 全限定名，边方向 = 引用方 -> 被引用方。
3. 从入口集 BFS 得可达集；不可达集 = main 下 .kt 中不属于可达集者。
4. 每个不可达文件标注：是否被 manifest 声明、是否被 core 模块引用、是否被
   app/src/test 或 androidTest 引用（被测试引用者豁免，单列）。

本脚本只读仓库 + 写报告/JSON，不做 git 写操作、不编译、不改 gradle、不改 core/。
重跑：python3 data_scripts/dead-skin-scan.py
"""

import json
import os
import re
from collections import defaultdict, deque

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MAIN_ROOT = os.path.join(ROOT, "app", "src", "main", "java", "io", "legado", "app")
MANIFEST = os.path.join(ROOT, "app", "src", "main", "AndroidManifest.xml")
TEST_DIRS = [
    os.path.join(ROOT, "app", "src", "test"),
    os.path.join(ROOT, "app", "src", "androidTest"),
]
CORE_ROOT = os.path.join(ROOT, "core", "src")
DOCS_DIR = os.path.join(ROOT, "docs")
JSON_OUT = os.path.join(ROOT, "data_scripts", "dead-skin-scan.json")
REPORT_OUT = os.path.join(DOCS_DIR, "旧皮清单-T16-20261210.md")

# 硬保护目录：本轮禁碰，扫描时强制视为可达，不进待删候选。
PROTECTED_SUBSTR = ["/assembly/", "/ui/codex/", "/ui/config/b3/"]
# 硬保护类：新皮入口链上的组件及其依赖链，一律不许删。
PROTECTED_FQN_EXACT = {
    "io.legado.app.ui.book.info.BookInfoActivity",
    "io.legado.app.ui.book.import.local.ImportBookActivity",
    "io.legado.app.ui.browser.WebViewActivity",
    "io.legado.app.ui.book.read.ink.InkReadActivity",
    "io.legado.app.ui.welcome.WelcomeActivity",
    "io.legado.app.ui.main.MainActivity",
}

PKG_RE = re.compile(r"^package\s+([\w.]+)", re.M)
IMPORT_RE = re.compile(r"^import\s+([\w.*]+)(?:\s+as\s+\w+)?", re.M)
DECL_RE = re.compile(
    r"(?:^|\n)\s*(?:@[\w.]+\s*)*"
    r"(?:public|internal|private|protected|open|abstract|final|sealed|data|enum|"
    r"annotation|inner|tailrec|operator|infix|suspend|external|const)*\s*"
    r"(?:enum\s+class|class|interface|object)\s+([A-Za-z_]\w*)"
)
# 顶层函数/属性名（Compose 屏、扩展 helper 常以顶层函数声明，没有 class/object）
FUN_RE = re.compile(
    r"^\s*(?:@[\w.]+\s*)*"
    r"(?:public|internal|private|open|abstract|final|sealed|data|enum|annotation|"
    r"inner|tailrec|operator|infix|suspend|external|const|override|vararg|reified)*\s*"
    r"(?:fun|val|var)\s+([A-Za-z_]\w*)", re.M
)
FQN_RE = re.compile(r"io\.legado\.app(?:\.[A-Za-z0-9_]+)+")
INTENT_CLASS_RE = re.compile(r"[(\s]([A-Z][A-Za-z0-9_]*)\s*::class\.java")
START_ACT_RE = re.compile(r"startActivity<\s*([A-Z][A-Za-z0-9_]*)")
NEW_INTENT_RE = re.compile(r"\b([A-Z][A-Za-z0-9_]*)\.newIntent\(")
NAME_RE = re.compile(r'android:name="([^"]+)"')
LABEL_RE = re.compile(r'android:label="([^"]*)"')


def rel(path):
    return os.path.relpath(path, ROOT)


def read_text(path):
    with open(path, "r", encoding="utf-8") as f:
        return f.read()


def list_kt(root):
    out = []
    for dirpath, _, files in os.walk(root):
        for fn in files:
            if fn.endswith(".kt"):
                out.append(os.path.join(dirpath, fn))
    return sorted(out)


def parse_kt(path):
    text = read_text(path)
    pkg_m = PKG_RE.search(text)
    pkg = pkg_m.group(1) if pkg_m else ""
    imports = IMPORT_RE.findall(text)
    legado_imports = [i for i in imports if i.startswith("io.legado.app.")]
    declared = DECL_RE.findall(text)
    functions = FUN_RE.findall(text)
    # 去掉 import 行作为正文，避免 import 自身被算成引用
    body = IMPORT_RE.sub("", text)
    # 首条注释/KDoc 作为一句话说明
    doc = ""
    kdoc = re.search(r"/\*\*(.*?)\*/", text, re.S)
    if kdoc:
        for line in kdoc.group(1).splitlines():
            line = line.strip().lstrip("*").strip()
            if line:
                doc = line
                break
    if not doc:
        cm = re.search(r"^\s*//\s*(.+)$", text, re.M)
        if cm:
            doc = cm.group(1).strip()
    stem = os.path.splitext(os.path.basename(path))[0]
    fqns = [pkg + "." + d for d in declared if pkg]
    if not fqns and pkg:
        # 无类型声明（纯顶层函数/属性）：以文件名 stem 作为回退 FQN 参与索引
        fqns = [pkg + "." + stem]
    return {
        "path": path,
        "rel": rel(path),
        "pkg": pkg,
        "stem": stem,
        "imports": imports,
        "legado_imports": legado_imports,
        "declared": declared,
        "functions": functions,
        "body": body,
        "doc": doc,
        "fqns": fqns,
    }


def resolve_name(name):
    """manifest 短名解析：'.ui.X' -> io.legado.app.ui.X；全限定名原样返回。"""
    if name.startswith("."):
        return "io.legado.app" + name
    return name


MANIFEST_TAG_RE = re.compile(r"<(/?)([A-Za-z0-9_-]+)([^>]*?)(/?)>", re.S)
COMPONENT_TAGS = ("activity", "service", "receiver", "activity-alias")


def parse_manifest_components(text):
    """抽取 activity/service/receiver/activity-alias 块。

    用标签栈按深度配对：先识别开标签是否自闭合（/>），非自闭合入栈，
    遇到同标签闭标签出栈并截取整块。避免"自闭合块被相邻成对块的 .*? 跨块吞掉"。
    """
    blocks = []
    stack = []  # (tag, start_offset, start_line)
    for m in MANIFEST_TAG_RE.finditer(text):
        closing, tag, _attrs, selfclose = m.group(1), m.group(2), m.group(3), m.group(4)
        if closing:
            if stack and stack[-1][0] == tag:
                _t, start, start_line = stack.pop()
                if tag in COMPONENT_TAGS:
                    blocks.append({
                        "tag": tag,
                        "text": text[start:m.end()],
                        "line_start": start_line,
                        "line_end": text[:m.end()].count("\n") + 1,
                    })
        elif selfclose == "/":
            if tag in COMPONENT_TAGS:
                blocks.append({
                    "tag": tag,
                    "text": m.group(0),
                    "line_start": text[:m.start()].count("\n") + 1,
                    "line_end": text[:m.end()].count("\n") + 1,
                })
        else:
            stack.append((tag, m.start(), text[:m.start()].count("\n") + 1))
    for b in blocks:
        nm = NAME_RE.search(b["text"])
        b["name"] = nm.group(1) if nm else ""
        b["fqn"] = resolve_name(b["name"]) if nm else ""
        lb = LABEL_RE.search(b["text"])
        b["label"] = lb.group(1) if lb else ""
    blocks.sort(key=lambda b: b["line_start"])
    return blocks


def collect_external_refs(root, with_simple_tokens=False):
    """收集一个源码树下被引用到的 io.legado.app FQN 集合与简单名集合。

    with_simple_tokens=False 时只取 import 与正文全限定名（core 13k 文件用，避免
    全量大写词正则拖慢）；测试目录文件少，可开启简单名兜底匹配。
    """
    fqn_set = set()
    simple_set = set()
    if not os.path.isdir(root):
        return fqn_set, simple_set
    for path in list_kt(root):
        text = read_text(path)
        for imp in IMPORT_RE.findall(text):
            if imp.startswith("io.legado.app."):
                fqn_set.add(imp)
                simple_set.add(imp.rsplit(".", 1)[-1])
        for m in FQN_RE.finditer(text):
            fqn_set.add(m.group(0))
            simple_set.add(m.group(0).rsplit(".", 1)[-1])
        if with_simple_tokens:
            for tok in re.findall(r"\b([A-Z][A-Za-z0-9_]{2,})\b", text):
                simple_set.add(tok)
    return fqn_set, simple_set


def main():
    import time
    t0 = time.time()
    def stage(msg):
        print(f"[{time.time()-t0:6.1f}s] {msg}", flush=True)
    # 1. 装载 main 全部 .kt，建 FQN -> 文件索引
    kt_files = list_kt(MAIN_ROOT)
    recs = [parse_kt(p) for p in kt_files]
    stage(f"main parsed: {len(recs)}")
    fqn2path = {}
    simple2fqns = defaultdict(list)
    for r in recs:
        for fqn in r["fqns"]:
            fqn2path[fqn] = r["path"]
            simple2fqns[fqn.rsplit(".", 1)[-1]].append(fqn)

    # 2. 解析 manifest 组件
    manifest_text = read_text(MANIFEST)
    blocks = parse_manifest_components(manifest_text)
    stage(f"manifest blocks: {len(blocks)}")
    manifest_fqns = {b["fqn"] for b in blocks if b["fqn"]}
    manifest_blocks_by_fqn = defaultdict(list)
    for b in blocks:
        manifest_blocks_by_fqn[b["fqn"]].append(b)

    stage("roots start")
    # 3. 入口集
    roots = set()
    # 3a. Application 类
    app_m = re.search(r"<application\b[^>]*android:name=\"([^\"]+)\"", manifest_text)
    if app_m:
        app_fqn = resolve_name(app_m.group(1))
        if app_fqn in fqn2path:
            roots.add(fqn2path[app_fqn])
    # 3b. manifest 声明且能解析到 main 文件的组件
    unresolved_manifest = []
    for b in blocks:
        if not b["fqn"]:
            continue
        if b["fqn"] in fqn2path:
            roots.add(fqn2path[b["fqn"]])
        elif not b["fqn"].startswith("androidx.") and not b["fqn"].startswith("android."):
            unresolved_manifest.append({"fqn": b["fqn"], "tag": b["tag"],
                                        "line": b["line_start"]})

    # 3b2. 框架反射入口：@GlideModule 注解类由 Glide 注解处理器实例化，无代码引用，须列为根
    for r in recs:
        if "@GlideModule" in r["body"]:
            roots.add(r["path"])

    # 3c. Intent / startActivity<X> / X.newIntent( 显式引用到的组件
    def resolve_simple(simple, rec):
        # 先按 import 末尾段匹配
        for imp in rec["legado_imports"]:
            if imp.rsplit(".", 1)[-1] == simple and imp in fqn2path:
                return imp
        # 同包声明
        for fqn in rec["fqns"]:
            if fqn.rsplit(".", 1)[-1] == simple:
                return fqn
        # 全局简单名唯一匹配
        cands = simple2fqns.get(simple, [])
        if len(cands) == 1 and cands[0] in fqn2path:
            return cands[0]
        return None

    intent_targets = set()
    for r in recs:
        for rx in (INTENT_CLASS_RE, START_ACT_RE, NEW_INTENT_RE):
            for m in rx.finditer(r["body"]):
                fqn = resolve_simple(m.group(1), r)
                if fqn and fqn in fqn2path:
                    intent_targets.add(fqn2path[fqn])
    roots |= intent_targets
    stage(f"roots done: {len(roots)} roots, {len(intent_targets)} intent targets")

    # 4. 建引用图（引用方 -> 被引用方）
    # 性能：每个文件正文只抽一次词集合，简单名命中走集合查找，避免逐 import 跑正则。
    # 同包符号表：声明类型 + 顶层函数/属性名 + 文件名 stem（同包跨文件引用无需 import）。
    pkg2syms = defaultdict(list)  # pkg -> [(simple, fqn)]
    for r in recs:
        syms = set(r["declared"]) | set(r["functions"]) | {r["stem"]}
        for fqn in r["fqns"]:
            simple = fqn.rsplit(".", 1)[-1]
            for s in syms:
                pkg2syms[r["pkg"]].append((s, fqn))
    edges = defaultdict(set)
    WORD_RE = re.compile(r"\w+", re.UNICODE)

    def imp_fqns(imp):
        """import 解析：通配符 `pkg.*` 展开到该包下全部已索引 FQN。"""
        if imp.endswith(".*"):
            pfx = imp[:-2]
            return [f for f in fqn2path if f == pfx or f.startswith(pfx + ".")]
        return [imp] if imp in fqn2path else []

    for idx, r in enumerate(recs):
        if idx % 400 == 0:
            stage(f"edges progress {idx}/{len(recs)}")
        targets = set()
        words = set(WORD_RE.findall(r["body"]))
        # import 命中（含通配符展开）
        for imp in r["legado_imports"]:
            for fqn in imp_fqns(imp):
                targets.add(fqn2path[fqn])
        # 正文全限定名（最长前缀回退匹配）
        for m in FQN_RE.finditer(r["body"]):
            fqn = m.group(0)
            while fqn and fqn not in fqn2path:
                # 无点时 rsplit 不缩短，必须显式置空，否则死循环
                fqn = fqn.rsplit(".", 1)[0] if "." in fqn else ""
            if fqn:
                targets.add(fqn2path[fqn])
        # 正文简单名：import 进来的 legado 类型（含通配符成员）
        for imp in r["legado_imports"]:
            for fqn in imp_fqns(imp):
                simple = fqn.rsplit(".", 1)[-1]
                if simple in words:
                    targets.add(fqn2path[fqn])
        # 同包符号（无需 import）：声明类型 / 顶层函数 / stem
        for simple, fqn in pkg2syms.get(r["pkg"], []):
            if simple in words and fqn in fqn2path:
                targets.add(fqn2path[fqn])
        edges[r["path"]] = targets

    stage(f"edges built: {sum(len(v) for v in edges.values())}")
    # 5. BFS 可达性
    reachable = set(roots)
    dq = deque(roots)
    while dq:
        p = dq.popleft()
        for t in edges[p]:
            if t not in reachable:
                reachable.add(t)
                dq.append(t)
    stage(f"bfs done: reachable={len(reachable)}")

    # 6. 外部引用标记：core 模块 / 测试源码
    core_fqns, core_simple = collect_external_refs(CORE_ROOT)
    # core 自有包 io.legado.app.core.* 不算"被 core 引用"，避免自引用误标
    core_fqns = {f for f in core_fqns if not f.startswith("io.legado.app.core.")}
    test_fqns, test_simple = set(), set()
    for td in TEST_DIRS:
        f, s = collect_external_refs(td, with_simple_tokens=True)
        test_fqns |= f
        test_simple |= s
    stage(f"external refs: core={len(core_fqns)} test={len(test_fqns)}")

    def is_protected(path, fqn):
        if fqn in PROTECTED_FQN_EXACT:
            return True
        return any(sub in path for sub in PROTECTED_SUBSTR)

    unreachable = []
    protected_kept = []
    for r in recs:
        fqns = r["fqns"] or [r["pkg"] + "." + os.path.splitext(os.path.basename(r["path"]))[0]]
        fqn = fqns[0]
        if r["path"] in reachable:
            continue
        if is_protected(r["path"], fqn):
            protected_kept.append({"rel": r["rel"], "fqn": fqn, "reason": "protected"})
            continue
        in_manifest = fqn in manifest_fqns
        simple = fqn.rsplit(".", 1)[-1]
        in_core = fqn in core_fqns or simple in core_simple
        in_test = fqn in test_fqns or simple in test_simple
        # 说明：取首个声明类型与 manifest label
        kind = "文件"
        for d in r["declared"]:
            if d.endswith("Activity"):
                kind = "Activity"
            elif d.endswith("Fragment"):
                kind = "Fragment"
            elif d.endswith("Service"):
                kind = "Service"
            elif d.endswith("Receiver"):
                kind = "Receiver"
            else:
                kind = "类型"
        label = ""
        for b in manifest_blocks_by_fqn.get(fqn, []):
            label = b["label"]
        unreachable.append({
            "rel": r["rel"],
            "fqn": fqn,
            "kind": kind,
            "manifest": in_manifest,
            "core_ref": in_core,
            "test_ref": in_test,
            "label": label,
            "doc": r["doc"],
            "declared": r["declared"],
        })

    # 7. 聚类：按父目录
    clusters = defaultdict(list)
    for u in unreachable:
        parent = os.path.dirname(u["rel"])
        clusters[parent].append(u)

    exempt = [u for u in unreachable if u["test_ref"]]
    # core 引用保留：core 模块 import/引用到的类不删，避免编译期断裂（本轮禁改 core/）
    core_kept = [u for u in unreachable if u["core_ref"] and not u["test_ref"]]
    candidates = [u for u in unreachable if not u["test_ref"] and not u["core_ref"]]

    # 反向引用保留：候选虽不可达，但若被任何保留文件（可达 / 测试豁免 / core 保留 /
    # 硬保护）在代码里 import 或同包引用，删除会造成编译断裂，一并保留。
    STRIP_BLOCK = re.compile(r"/\*.*?\*/", re.S)
    STRIP_LINE = re.compile(r"//[^\n]*")
    STRIP_STR = re.compile(r"\"(?:[^\"\\]|\\.)*\"|\"\"\"[\s\S]*?\"\"\"|`[^`]*`")
    WORD_RE_LOCAL = re.compile(r"\w+", re.UNICODE)

    def code_words(txt):
        txt = STRIP_BLOCK.sub(" ", txt)
        txt = STRIP_LINE.sub(" ", txt)
        txt = STRIP_STR.sub(" ", txt)
        return set(WORD_RE_LOCAL.findall(txt))

    rec_by_rel = {r["rel"]: r for r in recs}
    base_kept = set(reachable)
    for u in exempt + core_kept:
        base_kept.add(fqn2path[u["fqn"]])
    for r in recs:
        if is_protected(r["path"], (r["fqns"][0] if r["fqns"] else "")):
            base_kept.add(r["path"])

    def body_fqns(rec):
        """referrer 正文出现的 legado 全限定名（最长前缀回退到已索引 FQN）。"""
        out = set()
        for m in FQN_RE.finditer(rec["body"]):
            fqn = m.group(0)
            while fqn and fqn not in fqn2path:
                fqn = fqn.rsplit(".", 1)[0] if "." in fqn else ""
            if fqn:
                out.add(fqn)
        return out

    def referenced_by(cand, rec_list):
        cr = rec_by_rel.get(cand["rel"])
        cand_syms = set(cand["declared"]) | ({cr["stem"]} if cr else set())
        for k in rec_list:
            if cand["fqn"] in k["legado_imports"]:
                return k["rel"]
            for imp in k["legado_imports"]:
                if imp.endswith(".*") and cand["fqn"].startswith(imp[:-2] + "."):
                    return k["rel"]
            if cand["fqn"] in body_fqns(k):
                return k["rel"]
            if cr and k["pkg"] == cr["pkg"] and cand_syms & code_words(k["body"]):
                return k["rel"]
        return None

    # 闭包：被基础保留方引用 -> 入 extra_kept；extra_kept 自身也是保留方，
    # 递归保护其依赖，直到没有新成员。
    remaining = list(candidates)
    extra_kept = []
    kept_paths = set(base_kept)
    while remaining:
        kept_recs = [rec_by_rel[rel(p)] for p in kept_paths]
        nxt = []
        for u in remaining:
            ref = referenced_by(u, kept_recs)
            if ref:
                u["referenced_by"] = ref
                extra_kept.append(u)
                kept_paths.add(fqn2path[u["fqn"]])
            else:
                nxt.append(u)
        if len(nxt) == len(remaining):
            break
        remaining = nxt
    deletable = remaining

    # manifest 根中可达的旧皮组件：本轮保留，列入后续换皮清单（不删）
    legacy_roots = []
    for b in blocks:
        if b["fqn"] in fqn2path and fqn2path[b["fqn"]] in reachable:
            legacy_roots.append({"fqn": b["fqn"], "tag": b["tag"], "label": b["label"],
                                 "rel": rel(fqn2path[b["fqn"]])})

    summary = {
        "main_kt_total": len(recs),
        "reachable_total": len(reachable),
        "unreachable_total": len(unreachable),
        "exempt_test_ref_total": len(exempt),
        "core_kept_total": len(core_kept),
        "extra_kept_total": len(extra_kept),
        "deletable_total": len(deletable),
        "protected_kept_total": len(protected_kept),
        "manifest_components": len(blocks),
        "unresolved_manifest": unresolved_manifest,
    }

    os.makedirs(DOCS_DIR, exist_ok=True)
    with open(JSON_OUT, "w", encoding="utf-8") as f:
        json.dump({
            "summary": summary,
            "roots": sorted(rel(p) for p in roots),
            "unreachable": unreachable,
            "exempt": exempt,
            "core_kept": core_kept,
            "extra_kept": extra_kept,
            "deletable": deletable,
            "legacy_roots": legacy_roots,
            "protected_kept": protected_kept,
            "manifest_blocks": [
                {"fqn": b["fqn"], "tag": b["tag"], "line_start": b["line_start"],
                 "line_end": b["line_end"], "label": b["label"], "text": b["text"]}
                for b in blocks
            ],
        }, f, ensure_ascii=False, indent=2)

    write_report(summary, clusters, exempt, core_kept, extra_kept, deletable,
                 protected_kept, legacy_roots, sorted(rel(p) for p in roots))
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    print("report:", rel(REPORT_OUT))
    print("json:", rel(JSON_OUT))


def _note(u):
    return u["label"] or u.get("doc") or "—"


def write_report(summary, clusters, exempt, core_kept, extra_kept, deletable,
                 protected_kept, legacy_roots, roots_rel):
    lines = []
    lines.append("# 旧皮不可达闭包清单 T16（2026-12-10）")
    lines.append("")
    lines.append("## 1. 概览")
    lines.append("")
    lines.append(f"- main 下 .kt 总数：{summary['main_kt_total']}")
    lines.append(f"- 从入口可达：{summary['reachable_total']}")
    lines.append(f"- 不可达总数：{summary['unreachable_total']}")
    lines.append(f"- 豁免·被测试引用（不许删）：{summary['exempt_test_ref_total']}")
    lines.append(f"- 豁免·被 core 模块引用（不删，避免 core 编译断裂）：{summary['core_kept_total']}")
    lines.append(f"- 豁免·被保留文件反向引用（不删，避免断裂）：{summary['extra_kept_total']}")
    lines.append(f"- 本轮可删候选（不可达 · 无测试引用 · 无 core 引用 · 无保留方引用）：{summary['deletable_total']}")
    lines.append(f"- 硬保护目录强制保留：{summary['protected_kept_total']}")
    lines.append(f"- manifest 声明组件块：{summary['manifest_components']}")
    if summary["unresolved_manifest"]:
        lines.append("- manifest 指向但 main 中找不到类的块：")
        for u in summary["unresolved_manifest"]:
            lines.append(f"  - {u['fqn']}（{u['tag']}，第 {u['line']} 行）")
    lines.append("")
    lines.append("## 2. 入口集")
    lines.append("")
    lines.append("manifest 组件 + Application(.App) + Intent/startActivity<X>/X.newIntent( 显式目标：")
    lines.append("")
    for r in roots_rel:
        lines.append(f"- {r}")
    lines.append("")

    def cluster_table(title, items, with_flags, show_ref=False):
        lines.append(f"## {title}")
        lines.append("")
        by_parent = defaultdict(list)
        for u in items:
            by_parent[os.path.dirname(u["rel"])].append(u)
        for parent in sorted(by_parent):
            its = sorted(by_parent[parent], key=lambda x: x["rel"])
            lines.append(f"### {parent}（{len(its)}）")
            lines.append("")
            if with_flags:
                head = "| 文件 | 类型 | manifest | core | test | 说明 |"
                sep = "| --- | --- | --- | --- | --- | --- |"
                if show_ref:
                    head = "| 文件 | 类型 | manifest | core | test | 被谁引用 | 说明 |"
                    sep = "| --- | --- | --- | --- | --- | --- | --- |"
                lines.append(head)
                lines.append(sep)
                for u in its:
                    ref = u.get("referenced_by") or "—"
                    row = (f"| {u['rel']} | {u['kind']} | {'是' if u['manifest'] else '否'} | "
                           f"{'是' if u['core_ref'] else '否'} | {'是' if u['test_ref'] else '否'} | {_note(u)} |")
                    if show_ref:
                        row = (f"| {u['rel']} | {u['kind']} | {'是' if u['manifest'] else '否'} | "
                               f"{'是' if u['core_ref'] else '否'} | {'是' if u['test_ref'] else '否'} | "
                               f"{ref.split('/app/')[-1]} | {_note(u)} |")
                    lines.append(row)
            else:
                lines.append("| 文件 | 类型 | 说明 |")
                lines.append("| --- | --- | --- |")
                for u in its:
                    lines.append(f"| {u['rel']} | {u['kind']} | {_note(u)} |")
            lines.append("")

    cluster_table("3. 待删清单（不可达 · 无测试引用 · 无 core 引用 · 无保留方引用，按目录聚类）",
                  deletable, True)
    cluster_table("4. 豁免清单 A：被 app/src/test 或 androidTest 引用（本轮及后续批次均不许删）",
                  exempt, True)
    cluster_table("5. 豁免清单 B：被 core 模块引用（不删，core/ 本轮禁改）", core_kept, True)
    cluster_table("5b. 豁免清单 C：被保留文件反向引用（不可达但删了会断裂，不删）",
                  extra_kept, True, show_ref=True)

    lines.append("## 6. 可达旧皮 manifest 根（保留，列入后续换皮清单，本轮不删）")
    lines.append("")
    lines.append("| FQN | 类型 | label | 文件 |")
    lines.append("| --- | --- | --- | --- |")
    for u in sorted(legacy_roots, key=lambda x: x["fqn"]):
        lines.append(f"| {u['fqn']} | {u['tag']} | {u['label'] or '—'} | {u['rel']} |")
    lines.append("")
    lines.append("## 7. 硬保护目录保留项")
    lines.append("")
    for u in protected_kept:
        lines.append(f"- {u['rel']}（{u['reason']}）")
    lines.append("")
    lines.append("## 8. 方法与口径")
    lines.append("")
    lines.append("- 入口集：manifest 全部 activity/service/receiver/activity-alias + Application 类 + "
                 "`Intent(this, X::class.java)`、`startActivity<X>`、`X.newIntent(` 解析到的目标类。")
    lines.append("- 引用边：import 的 io.legado.app.* 全限定名 + 正文全限定名 + 正文简单名（import/同包声明），"
                 "方向为引用方 → 被引用方；BFS 得可达闭包。")
    lines.append("- 判据是可达性而非命名：可达的旧界面一律保留，列入后续换皮清单，不在本轮删除。")
    lines.append("- 本轮只删 .kt 与 manifest 条目；资源 xml / drawable / layout 留待资源清理批次。")
    lines.append("- 禁碰目录：app/assembly、ui/codex、ui/config/b3、core/。")
    lines.append("")

    with open(REPORT_OUT, "w", encoding="utf-8") as f:
        f.write("\n".join(lines))


if __name__ == "__main__":
    main()
