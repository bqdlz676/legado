#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""kotlin_sanity.py —— 换肤子单提交前的第二道静态体检（precheck 之后再跑本脚本）。

为什么存在：今天两轮 CI 白烧（各约 20 分钟），旧 precheck 只验「import 里有这个名字」，
不验三件更本质的事，本脚本把这三件事各自落成可机判的规则：

  1. WRONG_IMPORT        import 路径与真实包声明不一致。
                         历史坏例：`io.legado.app.ui.components.InkMotion`
                         真实包是 `io.legado.app.ui.components.motion`。
  2. NON_COMPOSABLE_CONTEXT  组合期调用落在没有 @Composable 标注的函数/属性 getter 里。
                         历史坏例：FrostMaterial.kt
                         `val blurRadius: Dp get() = LocalSkin.current...`。
  3. COMPOSE_SCOPE        BoxScope 成员越界使用；并直接禁掉不存在的顶层 import。
                         历史坏例：GroupManageSheet 在 Row { } 里用 matchParentSize()；
                         WarGallerySheet 写了
                         `import androidx.compose.foundation.layout.matchParentSize`。

约束：只用 git + Python 标准库；不跑全仓 grep（符号定位走 git ls-tree 路径索引，
声明包只读命中的那一个 .kt，批量取 blob 走 cat-file --batch）；
单次运行 30 秒量级；只读仓，不改任何 .kt。

用法：
  python3 docs/tools/kotlin_sanity.py --repo <仓根> --diff A..B
  python3 docs/tools/kotlin_sanity.py --repo <仓根> --diff A...B
  python3 docs/tools/kotlin_sanity.py --repo <仓根> --selftest

退出码：0 = 全绿；1 = 有问题；2 = 用法错 / git 读取失败。
"""

import argparse
import os
import re
import subprocess
import sys

# 项目自有包前缀：只有这些 import 需要回仓比对真实包；androidx/java/kotlin 不解析。
PROJECT_PKG_PREFIX = 'io.legado.'

# 组合期调用指纹：出现在非 @Composable 函数/属性 getter 里即报 NON_COMPOSABLE_CONTEXT。
# 收窄原则：只收历史上真踩过坑、且业务代码不会在普通 JVM 上下文误用的名字；宁漏勿误报。
COMPOSABLE_TRIGGERS = [
    re.compile(r'LocalSkin\.current\b'),
    re.compile(r'MaterialTheme\.'),
    re.compile(r'\bremember\s*\('),
    re.compile(r'\banimateFloatAsState\s*\('),
]

# BoxScope 成员：词法上只允许出现在某个 Box 的内容 lambda 内。
BOX_SCOPE_MEMBERS = ('matchParentSize',)

# 该符号没有顶层版本，import 它本身就是编译错。
BANNED_IMPORT = 'androidx.compose.foundation.layout.matchParentSize'

# 内容 lambda 提供作用域的容器调用；Row/Column/Lazy* 不提供 BoxScope，越界必报。
CONTAINER_CALLS = {
    'Box', 'Row', 'Column', 'LazyColumn', 'LazyRow', 'FlowRow',
    'BoxWithConstraints',
}
# 明确不提供 BoxScope 的容器：在它们的内容 lambda 里用 BoxScope 成员必报。
NON_BOX_CONTAINERS = {'Row', 'Column', 'LazyColumn', 'LazyRow', 'FlowRow', 'BoxWithConstraints'}

IMPORT_RE = re.compile(r'^\s*import\s+([\w.]+)(?:\s+as\s+\w+)?\s*$')
PKG_RE = re.compile(r'^\s*package\s+([\w.]+)', re.M)
ANN_RE = re.compile(r'^\s*@([\w.]+)')
# 类型头：class/object/interface（含修饰前缀）。
TYPE_RE = re.compile(
    r'^\s*(?:@[\w.]+\s+)*'
    r'(?:private|internal|public|protected|sealed|abstract|data|enum|open|'
    r'actual|expect|annotation)?\s*(class|object|interface)\s+\w+'
)
# 声明头：fun/val/var + 名字；fun 允许接收者前缀 `fun Modifier.frostBase`。
DECL_RE = re.compile(
    r'^\s*(?:@[\w.]+\s+)*'
    r'(?:private|internal|public|protected|override|abstract|suspend|inline|'
    r'operator|tailrec|expect|actual|open|data|sealed|const|lateinit)?\s*'
    r'(fun|val|var)\s+(?:[\w.]+\.)?(\w+)'
)


# --------------------------------------------------------------------------- #
# git 读取（只读）
# --------------------------------------------------------------------------- #

def git(repo, *args):
    """跑 git，失败直接退出码 2；返回 stdout 文本。"""
    p = subprocess.run(['git'] + list(args), cwd=repo,
                       capture_output=True, text=True)
    if p.returncode != 0:
        sys.stderr.write(p.stderr.strip() + '\n')
        sys.exit(2)
    return p.stdout


def read_blobs(repo, ref, files):
    """cat-file --batch 批量取原文，避免每文件起一个 git 进程；不存在的文件给 None。"""
    if not files:
        return {}
    req = ''.join(f'{ref}:{f}\n' for f in files).encode()
    p = subprocess.run(['git', 'cat-file', '--batch'], cwd=repo,
                       input=req, capture_output=True)
    data, pos, out = p.stdout, 0, {}
    for f in files:
        nl = data.find(b'\n', pos)
        if nl < 0:
            out[f] = None
            continue
        head = data[pos:nl].split()
        if len(head) < 3 or head[1] == b'missing':
            out[f] = None
            pos = nl + 1
            continue
        size = int(head[2])
        out[f] = data[nl + 1:nl + 1 + size].decode('utf8', 'replace')
        pos = nl + 1 + size + 1
    return out


def build_index(repo, ref):
    """一次 ls-tree 拿全树 .kt 路径；返回 (路径列表, 文件名->路径列表)。不读文件内容。"""
    out = git(repo, 'ls-tree', '-r', '--name-only', ref)
    paths = [p for p in out.splitlines() if p.endswith('.kt')]
    by_base = {}
    for p in paths:
        by_base.setdefault(p.rsplit('/', 1)[-1], []).append(p)
    return paths, by_base


def blob_package(repo, ref, path, cache, blobs=None):
    """读某个 .kt 的 package 声明行；结果按路径缓存。优先用批量 blob，缺了再单点 show。"""
    if path in cache:
        return cache[path]
    if blobs is not None and blobs.get(path) is not None:
        txt = blobs[path]
    else:
        p = subprocess.run(['git', 'show', f'{ref}:{path}'], cwd=repo,
                           capture_output=True, text=True)
        txt = p.stdout if p.returncode == 0 else None
    real = None
    if txt is not None:
        m = PKG_RE.search(txt)
        real = m.group(1) if m else None
    cache[path] = real
    return real





# --------------------------------------------------------------------------- #
# 文本预处理
# --------------------------------------------------------------------------- #

def strip_comments(src):
    """把注释/字符串替换成等长空白，保留换行与行号；避免 KDoc 里的调用名误判。"""
    src = re.sub(r'/\*.*?\*/',
                 lambda m: re.sub(r'[^\n]', ' ', m.group(0)), src, flags=re.S)
    src = re.sub(r'//[^\n]*', lambda m: ' ' * len(m.group(0)), src)
    src = re.sub(r'"""(?:.|\n)*?"""',
                 lambda m: re.sub(r'[^\n]', ' ', m.group(0)), src)
    src = re.sub(r'"(?:\\.|[^"\\\n])*"',
                 lambda m: re.sub(r'[^\n]', ' ', m.group(0)), src)
    return src


def split_import(fq):
    """拆 import 为 (包, 符号)：从右往左第一个大写段当类名；全小写按顶层函数/属性处理。"""
    segs = fq.split('.')
    for i in range(len(segs) - 1, -1, -1):
        if segs[i][:1].isupper():
            return '.'.join(segs[:i]), segs[i]
    return '.'.join(segs[:-1]), segs[-1]


# --------------------------------------------------------------------------- #
# 检查 1：import 路径 != 真实包
# --------------------------------------------------------------------------- #

def collect_import_pending(path, src, index):
    """第一遍：抽出待核的项目内 import，返回 (待核条目, 需读包声明的路径集合)。"""
    paths, by_base = index
    pending = []
    decl_paths = set()
    for ln, line in enumerate(src.splitlines(), 1):
        m = IMPORT_RE.match(line)
        if not m:
            continue
        fq = m.group(1)
        if not fq.startswith(PROJECT_PKG_PREFIX) or fq.endswith('.*'):
            continue
        pkg, sym = split_import(fq)
        if not pkg or not sym:
            continue
        pkg_path = pkg.replace('.', '/')
        expected_suffix = f'{pkg_path}/{sym}.kt'

        hit = next((p for p in paths if p.endswith(expected_suffix)), None)
        if hit is None:
            cands = by_base.get(sym + '.kt', [])
            if len(cands) == 1:
                hit = cands[0]
        if hit is not None:
            decl_paths.add(hit)
        pending.append({'path': path, 'ln': ln, 'fq': fq,
                        'pkg': pkg, 'sym': sym, 'hit': hit})
    return pending, decl_paths


def _pkg_dir(path):
    return path.rsplit('/', 1)[0]


def eval_import_pending(repo, ref, pending, index, decl_blobs, pkg_cache, problems):
    """第二遍：比对真实包。

    文件名定位不到唯一声明（声明在异名文件里）时，回扫「被 import 声称的包目录」：
    若该目录直属文件里确有同名声明，说明 import 正确（异名文件收容），放行不报。
    注意只匹配直属目录，不能把同名子包目录（如 components.motion）误算进 components。
    """
    paths, _ = index
    verify_dirs = set()
    resolved = []
    for item in pending:
        pkg, sym, hit = item['pkg'], item['sym'], item['hit']
        real = blob_package(repo, ref, hit, pkg_cache, decl_blobs) if hit else None
        resolved.append((item, real))
        if real is not None and real != pkg:
            verify_dirs.add(pkg.replace('.', '/'))

    verify_files = sorted({
        p for d in verify_dirs for p in paths
        if _pkg_dir(p) == d or _pkg_dir(p).endswith('/' + d)
    })
    verify_blobs = read_blobs(repo, ref, verify_files)

    for item, real in resolved:
        pkg, sym = item['pkg'], item['sym']
        if real is None or real == pkg:
            continue
        dir_rel = pkg.replace('.', '/')
        pat = re.compile(r'(class|object|interface|fun|val|var)\s+'
                         + re.escape(sym) + r'\b')
        declared_here = any(
            txt is not None and pat.search(txt)
            for p, txt in verify_blobs.items()
            if _pkg_dir(p) == dir_rel or _pkg_dir(p).endswith('/' + dir_rel))
        if declared_here:
            continue
        problems.append((
            'WRONG_IMPORT', item['path'], item['ln'],
            f'symbol={sym} real={real} got={pkg}',
        ))


# --------------------------------------------------------------------------- #
# 检查 2：@Composable 上下文
# --------------------------------------------------------------------------- #

def check_composable(path, code, problems):
    lines = code.splitlines()
    depth = 0
    # 所有者帧：type / 块级 fun / 访问器 val。普通局部 val/var 与参数 val 不压帧。
    stack = [{'kind': 'file', 'name': '<file>', 'composable': False,
              'depth': 0, 'expr': False, 'accessor': False, 'override': False}]
    pending_ann = []

    def body_kind(idx):
        """判定 fun 体是块体 `{}` 还是表达式体 `=`。跨多行参数列表扫到签名右括号之后。"""
        depth = 0
        started = False
        # 为什么上界 400 而不是 60：长参数列表（如书架屏 65 行形参）会被 60 行窗口截断，
        # 块体被误判成表达式体，composable 帧被跳过、remember 错挂到前一个非组合 fun；400 行足够覆盖任意形参段。
        for j in range(idx, min(idx + 400, len(lines))):
            line = lines[j]
            for ch in line:
                if ch == '(':
                    depth += 1
                    started = True
                elif ch == ')':
                    depth -= 1
            if started and depth <= 0:
                rest = line[line.rindex(')') + 1:].strip() if ')' in line else ''
                if '{' in rest:
                    return 'block'
                if rest.startswith('='):
                    return 'expr'
                for nl in lines[j + 1:j + 3]:
                    s = nl.strip()
                    if not s:
                        continue
                    return 'block' if '{' in s else 'expr'
                return 'expr'
        return 'expr'

    for i, line in enumerate(lines, 1):
        am = ANN_RE.match(line)
        dm = DECL_RE.match(line)
        tm = TYPE_RE.match(line)

        if am and not dm and not tm:
            pending_ann.append(am.group(1))
            continue

        if tm or dm:
            # 新声明头：清掉上一个遗留的表达式体局部帧（无大括号，无法按深度弹出）。
            while len(stack) > 1 and stack[-1]['expr']:
                stack.pop()

        if tm:
            stack.append({'kind': 'type', 'name': 'type', 'composable': False,
                          'depth': depth, 'expr': False, 'accessor': False,
                          'override': False})
            pending_ann = []
            continue

        if dm:
            kind, name = dm.group(1), dm.group(2)
            anns = set(pending_ann)
            if '@Composable' in line:      # 同行注解，含 `: Dp @Composable get()` 修饰位写法
                anns.add('Composable')
            accessor = ('get()' in line or 'set()' in line)
            is_override = bool(re.search(r'\boverride\b', line))
            expr = body_kind(i - 1) == 'expr'
            if kind == 'fun':
                stack.append({'kind': 'fun', 'name': name,
                              'composable': 'Composable' in anns,
                              'depth': depth, 'expr': expr,
                              'accessor': False, 'override': is_override})
            elif accessor:
                # 属性 getter/setter 是组合期边界（历史坏例：blurRadius getter）。
                stack.append({'kind': 'val', 'name': name,
                              'composable': 'Composable' in anns,
                              'depth': depth, 'expr': False,
                              'accessor': True, 'override': is_override})
            # 普通局部 val/var（含参数 val）不压帧：归属看外层块级 fun/访问器。
            pending_ann = []

        for trig in COMPOSABLE_TRIGGERS:
            for tm2 in trig.finditer(line):
                # 形参类型 `content: @Composable () -> Unit` 不是调用点，放过。
                if re.search(r'@Composable\s*\(\)\s*->', line):
                    break
                # 向上找最近所有者：块级 fun（非 override、非表达式体局部 fun）或访问器 val。
                frame = None
                for fr in reversed(stack):
                    if fr['kind'] in ('file', 'type'):
                        continue
                    if fr['override'] or fr['expr']:
                        continue
                    frame = fr
                    break
                if frame is None:
                    problems.append((
                        'NON_COMPOSABLE_CONTEXT', path, i,
                        'fn=<top-level> trigger=' + tm2.group(0),
                    ))
                elif not frame['composable']:
                    problems.append((
                        'NON_COMPOSABLE_CONTEXT', path, i,
                        f"fn={frame['name']} trigger={tm2.group(0)}",
                    ))

        depth += line.count('{') - line.count('}')
        while len(stack) > 1 and depth < stack[-1]['depth']:
            stack.pop()


# --------------------------------------------------------------------------- #
# 检查 3：Compose 作用域（BoxScope 成员越界 + 禁顶层 import）
# --------------------------------------------------------------------------- #

def check_scope(path, code, problems):
    # 规则 3a：直接禁掉不存在的顶层 import。
    for ln, line in enumerate(code.splitlines(), 1):
        m = IMPORT_RE.match(line)
        if m and BANNED_IMPORT in m.group(1):
            problems.append((
                'COMPOSE_SCOPE', path, ln,
                'reason=banned-import matchParentSize 无顶层版本，它是 BoxScope 成员',
            ))

    # 规则 3b：matchParentSize() 调用点必须位于某个 Box 的内容 lambda 内。
    # import 行不参与词法作用域判定。
    code_no_import = '\n'.join(
        ln for ln in code.splitlines() if not IMPORT_RE.match(ln))
    n = len(code_no_import)
    i = 0
    paren_stack = []    # 调用帧：{name}
    lambda_stack = []   # 容器内容 lambda 帧：{container, depth}
    depth = 0
    last_word = None    # 最近的标识符（供 `(` 帧记容器名）

    while i < n:
        ch = code_no_import[i]

        if ch.isalpha() or ch == '_':
            j = i
            while j < n and (code_no_import[j].isalnum() or code_no_import[j] == '_'):
                j += 1
            word = code_no_import[i:j]
            last_word = word

            k = j
            while k < n and code_no_import[k] in ' \t\r\n':
                k += 1

            if word in CONTAINER_CALLS and k < n and code_no_import[k] == '{':
                # `Box {` 无参调用，内容 lambda 直接挂在该容器上。
                lambda_stack.append({'container': word, 'depth': depth})

            if word in BOX_SCOPE_MEMBERS:
                prev = code_no_import[max(0, i - 2):i].rstrip()
                if prev.endswith('.'):   # 只认成员调用 `.matchParentSize()`
                    lineno = code_no_import.count('\n', 0, i) + 1
                    frame = lambda_stack[-1] if lambda_stack else None
                    if frame is None:
                        problems.append((
                            'COMPOSE_SCOPE', path, lineno,
                            'reason=matchParentSize-outside-any-box',
                        ))
                    elif frame['container'] in NON_BOX_CONTAINERS:
                        problems.append((
                            'COMPOSE_SCOPE', path, lineno,
                            f"reason=matchParentSize-in-{frame['container']}",
                        ))
                    # 未知自定义容器无法判作用域，放行不误报。
            i = j
            continue

        if ch == '(':
            name = last_word if last_word in CONTAINER_CALLS else '?'
            paren_stack.append({'name': name})
            last_word = None
            i += 1
            continue

        if ch == ')':
            if paren_stack:
                fr = paren_stack.pop()
                k = i + 1
                while k < n and code_no_import[k] in ' \t\r\n':
                    k += 1
                if k < n and code_no_import[k] == '{':
                    lambda_stack.append({'container': fr['name'], 'depth': depth})
            last_word = None
            i += 1
            continue

        if ch == '{':
            depth += 1
            last_word = None
            i += 1
            continue

        if ch == '}':
            depth -= 1
            last_word = None
            if lambda_stack and depth < lambda_stack[-1]['depth']:
                lambda_stack.pop()
            i += 1
            continue

        if not ch.isspace():
            last_word = None
        i += 1


# --------------------------------------------------------------------------- #
# 调度
# --------------------------------------------------------------------------- #

def check_files(repo, ref, files):
    """对给定文件清单（读 ref 树版本）跑三类检查，返回 (检查件数, 问题列表)。"""
    files = [f for f in files if f.endswith('.kt')]
    blobs = read_blobs(repo, ref, files)
    index = build_index(repo, ref)
    pkg_cache = {}
    problems = []
    checked = 0

    # 第一遍：收集 import 待核条目与声明文件路径，批量取 blob。
    all_pending = []
    decl_paths = set()
    for f in files:
        src = blobs.get(f)
        if src is None:
            continue    # 删除文件：右侧无内容，跳过
        checked += 1
        pending, paths = collect_import_pending(f, src, index)
        all_pending.append(pending)
        decl_paths.update(paths)
    decl_blobs = read_blobs(repo, ref, sorted(decl_paths))

    # 第二遍：三类检查逐文件落地。
    for f in files:
        src = blobs.get(f)
        if src is None:
            continue
        code = strip_comments(src)
        pending = next((p for p in all_pending if p and p[0]['path'] == f), [])
        eval_import_pending(repo, ref, pending, index, decl_blobs, pkg_cache, problems)
        check_composable(f, code, problems)
        check_scope(f, code, problems)
    return checked, problems


def check_diff(repo, diff):
    """只查 diff 区间改动的 .kt；支持 A..B / A...B / 单提交 A（对 A^）。"""
    if '...' in diff:
        a, b = diff.split('...', 1)
    elif '..' in diff:
        a, b = diff.split('..', 1)
    else:
        a, b = diff + '^', diff
    files = [f for f in git(repo, 'diff', '--name-only', a, b).splitlines()
             if f.endswith('.kt')]
    return check_files(repo, b, files)


def report(checked, problems):
    by = {}
    for p in problems:
        by.setdefault(p[0], []).append(p)
    print(f'kotlin_sanity: checked={checked} kt files')
    for kind in ('WRONG_IMPORT', 'NON_COMPOSABLE_CONTEXT', 'COMPOSE_SCOPE'):
        items = by.get(kind, [])
        print(f'{kind}: {len(items)}')
        for _, path, ln, msg in items:
            print(f'  {path}:{ln} {msg}')
    return 1 if problems else 0


def discover_repo():
    d = os.getcwd()
    while True:
        p = subprocess.run(['git', 'rev-parse', '--show-toplevel'],
                           cwd=d, capture_output=True, text=True)
        if p.returncode == 0:
            return p.stdout.strip()
        nd = os.path.dirname(d)
        if nd == d:
            return None
        d = nd


# --------------------------------------------------------------------------- #
# 自测：历史坏例必须报出，修复提交与干净支必须零误报
# --------------------------------------------------------------------------- #

def selftest(repo):
    failures = []

    def expect(label, checked, problems, predicate, note):
        kinds = {}
        for p in problems:
            kinds.setdefault(p[0], []).append(p)
        ok = predicate(kinds)
        print(f'[{"PASS" if ok else "FAIL"}] {label}  checked={checked}  {note}')
        for kind, items in kinds.items():
            for _, path, ln, msg in items:
                print(f'    {kind} {path}:{ln} {msg}')
        if not ok:
            failures.append(label)

    # 坏例 A：f49064136 —— InkMotion 走错包（SecurityConsoleScreen）；
    #         WarGallerySheet 禁顶层 import；GroupManageSheet 在 Row 内用 matchParentSize。
    checked, problems = check_diff(repo, 'f49064136^..f49064136')
    expect(
        '坏例A f49064136：错包 import / 禁顶层 import / Row 内 matchParentSize',
        checked, problems,
        lambda k: (any(p[3].startswith('symbol=InkMotion') for p in k.get('WRONG_IMPORT', []))
                   and any(p[3].startswith('reason=banned-import') for p in k.get('COMPOSE_SCOPE', []))
                   and any('matchParentSize-in-Row' in p[3] for p in k.get('COMPOSE_SCOPE', []))),
        '应报 WRONG_IMPORT(InkMotion) + COMPOSE_SCOPE(banned-import / Row 越界)',
    )

    # 坏例 B：ad60dc85c（c08e49497 的父提交）——FrostMaterial 非组合期 getter / 修饰链工厂。
    frost = 'app/src/main/java/io/legado/app/ui/components/material/FrostMaterial.kt'
    checked, problems = check_files(repo, 'ad60dc85c', [frost])
    expect(
        '坏例B ad60dc85c：FrostMaterial 非组合期读 LocalSkin.current',
        checked, problems,
        lambda k: len(k.get('NON_COMPOSABLE_CONTEXT', [])) >= 2,
        '应报 NON_COMPOSABLE_CONTEXT ≥2（blurRadius getter + frostBase 工厂）',
    )

    # 正例 C：c08e49497（今天的修复）——四类改动全部补 @Composable，必须零问题。
    checked, problems = check_diff(repo, 'c08e49497^..c08e49497')
    expect(
        '正例C c08e49497：修复提交必须判绿',
        checked, problems,
        lambda k: not any(k.values()),
        '应零 WRONG_IMPORT / NON_COMPOSABLE_CONTEXT / COMPOSE_SCOPE',
    )

    # 正例 D：已交付的干净集成支 origin/main（main8=c08e 之后的合并）——必须零误报。
    # 备注：integ/GLOW 快照里仍带着 f4906 的两处旧伤（禁顶层 import / Row 内 matchParentSize），
    # 不是干净基线，故这里取已交付的 origin/main。
    checked, problems = check_diff(repo, 'main8..origin/main')
    expect(
        '正例D origin/main：干净集成支必须零误报',
        checked, problems,
        lambda k: not any(k.values()),
        '应三类问题全 0',
    )

    print()
    if failures:
        print(f'SELFTEST FAIL: {len(failures)} 组未通过 -> {failures}')
        return 1
    print('SELFTEST OK: 三组坏例全部报出，两组正例全部判绿，零误报。')
    return 0


def main(argv=None):
    ap = argparse.ArgumentParser(description='换肤子单 Kotlin 静态体检（只读仓）')
    ap.add_argument('--repo', help='仓根目录；缺省从 cwd 向上发现')
    ap.add_argument('--diff', help='区间 A..B（或 A...B / 单提交 A），只检改动 .kt')
    ap.add_argument('--selftest', action='store_true', help='跑内置历史坏例/正例自测')
    a = ap.parse_args(argv)

    repo = a.repo or discover_repo()
    if not repo:
        sys.stderr.write('用法错：发现不到 git 仓，请传 --repo <仓根>\n')
        return 2

    if a.selftest:
        return selftest(repo)

    if not a.diff:
        sys.stderr.write('用法错：需要 --diff A..B（或 --selftest）\n')
        return 2

    checked, problems = check_diff(repo, a.diff)
    return report(checked, problems)


if __name__ == '__main__':
    sys.exit(main())
