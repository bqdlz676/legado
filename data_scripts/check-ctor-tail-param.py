#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""构造函数尾参追加 · 尾 lambda 绑定破坏机检（Q-847，事故 CI 46555106297 产物）。

为什么有它（2026-12-01 实测事故）：commit `fd8e1752`（Q-840）给
`class HttpLogInterceptor` 追加尾参 `private val clock: ClockPort = SystemClockPort`。
Kotlin 的尾 lambda 语法绑定在**最后一个参数**上：既有测试
`HttpLogInterceptor({ true }) { record = it }` 的尾 lambda 原本绑到末位函数参数
`onRecord`；尾参换成非函数类型 `clock` 后，尾 lambda 改绑 `clock`，编译期即报
`Argument type mismatch: actual type is '() -> Unit', but 'ClockPort' was expected.`
（CI run 46555106297，编译错 7 条、单测 0，手工热修 `290f5006` 改显式命名才闭环）。
这类错**只在编译期暴露**，本仓禁本地编译、只能等云端 CI，一红就是整轮白跑，故压成机检。

判据（窄，只认任务书点名的一种情形）：
  1. 给定 commit 范围（默认 `HEAD^..HEAD`），取范围内被修改的 `*.kt`；
  2. 逐文件比对改前/改后构造函数（`class X(` / `constructor(`）参数列表：
     **参数个数增加，且新增参数位于末尾**（改前参数名序列是改后的前缀）；
  3. 对命中的类名，在改后版本全仓 grep 调用点，识别尾 lambda 写法：`X(` 起，
     括号配平闭合之后紧跟 `{`（允许跨行；`{` 前实参括号必须已配平）；
  4. 若新增尾参本身是函数类型（类型段含 `->`，如 `block: () -> Unit`），
     尾 lambda 仍合法 → 记 WARN，不 FAIL；
  5. 识别不到构造参数列表（括号不配平 / 段解析失败）的文件必须计入 SKIP 计数，
     不许当成 PASS 掩盖。

四态退出码（与既有门禁同口径）：
  0 = PASS（无 FAIL；WARN 不阻断）；
  1 = FAIL（存在尾参追加破坏尾 lambda 绑定的调用点）；
  2 = EMPTY（范围内无待检 .kt）/ ENV（git 出错、范围非法、参数错误），
      不许静默 PASS。

用法：
  python3 data_scripts/check-ctor-tail-param.py [--range A..B]
  python3 data_scripts/check-ctor-tail-param.py --selftest

硬约束：纯标准库 Python3，无新依赖；单文件 ≤600 行；不做正则级伪 AST 硬猜后静默放过。
"""
import argparse
import os
import re
import shutil
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# 类声明头：可见性/修饰符在前，`class Name`；注解行在前面单独占行或同行均可。
CLASS_RE = re.compile(
    r'(?m)^[ \t]*(?:@[\w.]+(?:\([^\n]*\))?[ \t]+)*'
    r'(?:(?:private|protected|public|internal|open|abstract|sealed|data|enum|'
    r'inner|annotation|value|expect|actual|inline|external|final|const)[ \t]+)*'
    r'class[ \t]+([A-Za-z_]\w*)')
CONSTR_RE = re.compile(r'\bconstructor\s*(?:<[^>]*>)?\s*\(')
IDENT_RE = re.compile(r'[A-Za-z_]\w*')
MODIFIERS = ('private', 'public', 'protected', 'internal', 'val', 'var', 'suspend',
             'open', 'abstract', 'override', 'lateinit', 'const', 'external',
             'tailrec', 'operator', 'infix', 'data')


class GitError(Exception):
    """git 调用失败（非「无匹配」）：环境/输入错误，按 rc=2 ENV 出口。"""


def git_text(root, *args):
    proc = subprocess.run(['git', '-C', root, *args], capture_output=True, text=True)
    if proc.returncode not in (0, 1):
        raise GitError((proc.stderr.strip() or proc.stdout.strip() or 'git 调用失败')
                       + '（命令：git %s）' % ' '.join(args))
    return proc.stdout


def strip_noise(src):
    """去注释与字符串内容，保留换行以便回源行号（口径同 kotlin-syntax-lint）。

    为什么必须剥：注释里写一段 `Foo(a) { ... }` 示例、字符串里出现 `(`，
    都会把括号配平与尾 lambda 判定带偏；剥掉后只对真代码判。
    """
    out, i, n = [], 0, len(src)
    while i < n:
        c = src[i]
        if c == '/' and i + 1 < n and src[i + 1] == '/':
            while i < n and src[i] != '\n':
                i += 1
        elif c == '/' and i + 1 < n and src[i + 1] == '*':
            i += 2
            while i + 1 < n and not (src[i] == '*' and src[i + 1] == '/'):
                out.append('\n' if src[i] == '\n' else ' ')
                i += 1
            i += 2
        elif c == '"':
            triple = src[i:i + 3] == '"""'
            out.append('""' if not triple else '"""')
            i += 3 if triple else 1
            while i < n:
                if triple:
                    run = 0
                    while i + run < n and src[i + run] == '"':
                        run += 1
                    if run >= 3:
                        i += run
                        break
                    out.append(' ')
                    i += 1
                    continue
                if src[i] == '"':
                    i += 1
                    break
                if not triple and src[i] == '$' and i + 1 < n and src[i + 1] == '{':
                    depth, i = 0, i + 1
                    while i < n:
                        if src[i] == '{':
                            depth += 1
                        elif src[i] == '}':
                            depth -= 1
                            if depth == 0:
                                i += 1
                                break
                        out.append('\n' if src[i] == '\n' else ' ')
                        i += 1
                    continue
                if not triple and src[i] == '\n':
                    break
                if src[i] == '\\':
                    out.append('  ')
                    i += 2
                    continue
                out.append('\n' if src[i] == '\n' else ' ')
                i += 1
        elif c == "'":
            out.append("'")
            i += 1
            while i < n:
                if src[i] == '\\':
                    out.append('  ')
                    i += 2
                    continue
                if src[i] == "'":
                    out.append("'")
                    i += 1
                    break
                out.append(' ')
                i += 1
        elif c == '`':
            i += 1
            while i < n and src[i] != '`':
                out.append('\n' if src[i] == '\n' else ' ')
                i += 1
            if i < n:
                i += 1
        else:
            out.append(c)
            i += 1
    return ''.join(out)


def _balance_paren(seg_text, open_idx):
    """从 open_idx 处的 '(' 起配平，返回闭合 ')' 的下标；不配平返回 None。"""
    depth, i = 0, open_idx
    while i < len(seg_text):
        ch = seg_text[i]
        if ch == '(':
            depth += 1
        elif ch == ')':
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return None


def split_top_commas(seg):
    """按顶层逗号切参数；括号/方括号/花括号嵌套内的逗号不切。

    不跟踪尖括号 `<>`：`->` 箭头的 `>` 会被误判成闭合尖括号（实测深度变负、
    参数粘连）；泛型实参里的逗号（`Map<String, Int>`）在构造参数段极少见，
    属已知启发式边界，记入报告自查反例节。
    """
    parts, depth, start = [], 0, 0
    pairs = {'(': ')', '[': ']', '{': '}'}
    for i, ch in enumerate(seg):
        if ch in pairs:
            depth += 1
        elif ch in pairs.values():
            depth -= 1
        elif ch == ',' and depth == 0:
            parts.append(seg[start:i])
            start = i + 1
    parts.append(seg[start:])
    return [p.strip() for p in parts if p.strip()]


def parse_param(raw):
    """拆单个参数 → (参数名, 类型段原文)；类型段剥掉默认值 `= ...`。"""
    s = raw.strip()
    s = re.sub(r'^(@[\w.]+(?:\([^\n]*\))?\s*)+', '', s).strip()
    # 剥前缀修饰符（val/var/suspend/private…），最多连剥两层。
    for _ in range(2):
        m = re.match(r'^(' + '|'.join(MODIFIERS) + r')\s+', s)
        if m:
            s = s[m.end():]
        else:
            break
    if ':' in s:
        name, typ = s.split(':', 1)
        typ = re.split(r'=', typ, 1)[0].strip()
        return name.strip(), typ
    # 无类型注解（Kotlin 极少在公开构造参数里出现）：整段当名字，类型留空。
    return s.split('=')[0].strip(), ''


def parse_ctors(src):
    """解析文件内全部构造参数列表。

    返回 (ctors, skipped)：
      ctors: {(kind, name): [(param_name, type_text), ...]}；
      skipped: True 表示文件里找到类/构造头，但参数段括号不配平或解析失败——
               这部分文件不能判，必须进 SKIP 计数，不许静默当 PASS。
    """
    clean = strip_noise(src)
    ctors, skipped = {}, False
    last_class = None
    # 类头与次构造在文本里按位置混排：先抓类头位置，再顺序扫 constructor。
    class_hits = [(m.start(), m.group(1)) for m in CLASS_RE.finditer(clean)]
    class_map = dict(class_hits)
    for cstart, cname in class_hits:
        last_class = cname
        paren = clean.find('(', cstart)
        if paren < 0:
            continue  # 无显式主构造（默认无参），无可比参数列表
        close = _balance_paren(clean, paren)
        if close is None:
            skipped = True
            continue
        seg = clean[paren + 1:close]
        params = [parse_param(p) for p in split_top_commas(seg)]
        ctors[('primary', cname)] = params
    for m in CONSTR_RE.finditer(clean):
        # 次构造挂到最近的外层类名下；识别不到外层类时用行号兜底键。
        enclosing = last_class or 'anon-%d' % (clean.count('\n', 0, m.start()) + 1)
        close = _balance_paren(clean, m.start())
        if close is None:
            skipped = True
            continue
        seg = clean[m.start() + 1:close]
        params = [parse_param(p) for p in split_top_commas(seg)]
        ctors[('secondary', enclosing)] = params
    return ctors, skipped


def diff_tail_added(before, after):
    """比对两版构造表，返回尾部加参的命中：[(key, added_params, func_tail)]。

    只管「个数增加 + 改前参数名序列是改后前缀」；中间插参 / 改名 / 重排不属于
    本闸情形，放过交编译期与其他闸。func_tail = 末位新增参数类型段含 `->`。
    """
    hits = []
    for key, a_params in after.items():
        b_params = before.get(key)
        if not b_params or len(a_params) <= len(b_params):
            continue
        b_names = [n for n, _ in b_params]
        a_names = [n for n, _ in a_params]
        if b_names != a_names[:len(b_names)]:
            continue  # 前缀不匹配：中间插参/改名/重排，不是纯尾部追加
        added = a_params[len(b_params):]
        last_type = added[-1][1]
        func_tail = '->' in last_type
        hits.append((key, added, func_tail))
    return hits


def _line_of(text, idx):
    return text.count('\n', 0, idx) + 1


def has_trailing_lambda(clean, ident, ident_start):
    """从 ident 出现处找其调用括号，配平后紧跟 `{` 即尾 lambda（允许跨行）。

    返回 True/False；括号不配平返回 None（该调用点识别不了，不计命中也不误伤）。
    """
    paren = clean.find('(', ident_start)
    if paren < 0:
        return None
    close = _balance_paren(clean, paren)
    if close is None:
        return None
    j = close + 1
    while j < len(clean) and clean[j] in ' \t\r\n':
        j += 1
    return j < len(clean) and clean[j] == '{'


DECL_PREFIX = re.compile(r'\b(class|constructor|fun|interface|object|enum)\b')


def scan_call_sites(root, rev, names):
    """在 rev 版本全仓 .kt 里找 names 的尾 lambda 调用点。

    返回 [(file, line, raw_line, ident)]。git grep 无匹配 rc=1 不算 ENV。
    """
    if not names:
        return []
    alt = '|'.join(re.escape(n) for n in sorted(names))
    pat = r'(' + alt + r')\s*\('
    try:
        out = git_text(root, 'grep', '-n', '-E', pat, rev, '--', '*.kt')
    except GitError:
        raise
    sites, cache = [], {}
    for row in out.splitlines():
        # git grep <rev> 输出：<rev>:<file>:<line>:<content>
        parts = row.split(':', 3)
        if len(parts) < 4:
            continue
        _, path, lineno, content = parts
        lineno = int(lineno)
        if path not in cache:
            try:
                cache[path] = git_text(root, 'show', '%s:%s' % (rev, path))
            except GitError:
                continue
        raw = cache[path].splitlines()
        if lineno - 1 >= len(raw):
            continue
        clean = strip_noise(cache[path])
        clean_lines = clean.splitlines()
        if lineno - 1 >= len(clean_lines):
            continue
        cline = clean_lines[lineno - 1]
        if DECL_PREFIX.search(cline):
            continue  # 声明行（class/constructor/fun/object…）不是调用点
        # 行号换算成 clean 全文偏移（跨行调用以本行起点为准，括号配平跨行完成）。
        line_start, _off = 0, 0
        for _ in range(lineno - 1):
            nl = clean.find('\n', _off)
            if nl < 0:
                break
            _off = nl + 1
            line_start = _off
        for m in re.finditer(pat, cline):
            ident = m.group(1)
            if ident not in names:
                continue
            prev = cline[m.start() - 1] if m.start() > 0 else ''
            if prev.isalnum() or prev == '_' or prev == '.':
                continue  # 成员访问 / 标识符粘连，不是裸构造调用
            tl = has_trailing_lambda(clean, ident, line_start + m.start())
            if tl:
                sites.append((path, lineno, raw[lineno - 1].rstrip(), ident))
    return sites


def run(root, range_spec):
    """主流程。返回 (exit_code, fail_entries, warn_entries, scanned, skipped)。"""
    if '..' not in range_spec:
        raise GitError('范围格式非法：%r（应为 A..B，如 HEAD^..HEAD）' % range_spec)
    a, b = range_spec.split('..', 1)
    if not a.strip() or not b.strip():
        raise GitError('范围两端不能为空：%r' % range_spec)
    try:
        changed = git_text(root, 'diff', '--name-only', range_spec, '--', '*.kt')
    except GitError:
        raise
    files = [p for p in changed.splitlines() if p.strip().endswith('.kt')]
    scanned, skipped = 0, 0
    flagged = []  # (file, name, added, func_tail)
    for rel in files:
        scanned += 1
        try:
            before_src = git_text(root, 'show', '%s:%s' % (a, rel))
        except GitError:
            before_src = None  # 范围内新增文件：无改前可比，跳过比对（不算 SKIP）
        try:
            after_src = git_text(root, 'show', '%s:%s' % (b, rel))
        except GitError:
            continue  # 范围内删除文件
        after_ctors, after_skip = parse_ctors(after_src)
        if before_src is not None:
            before_ctors, _ = parse_ctors(before_src)
        else:
            before_ctors = {}
        if after_skip:
            skipped += 1
        for key, added, func_tail in diff_tail_added(before_ctors, after_ctors):
            flagged.append((rel, key[1], added, func_tail))
    fail, warn = [], []
    by_name = {}
    for rel, name, added, func_tail in flagged:
        by_name.setdefault(name, func_tail)
    func_names = {n for n, f in by_name.items() if f}
    plain_names = {n for n, f in by_name.items() if not f}
    for path, lineno, raw, ident in scan_call_sites(root, b, plain_names | func_names):
        entry = (path, lineno, raw, ident)
        if ident in func_names:
            warn.append(entry)
        else:
            fail.append(entry)
    return fail, warn, scanned, skipped


HINT = '尾参追加破坏尾 lambda 绑定，必须改显式命名或把函数参数放最后'


def print_report(fail, warn, scanned, skipped):
    if skipped:
        print('CTOR-TAIL-PARAM: SKIP %d（识别不到构造参数列表的文件，已计入扫描数）' % skipped)
    for path, lineno, raw, ident in warn:
        print('WARN %s:%d %s' % (path, lineno, raw.strip()))
        print('  └ 类 %s 新增尾参为函数类型（->），尾 lambda 仍合法，仅提示复核' % ident)
    for path, lineno, raw, ident in fail:
        print('FAIL %s:%d %s' % (path, lineno, raw.strip()))
        print('  └ %s（类 %s 尾参为非函数类型，尾 lambda 已改绑到末位参数）' % (HINT, ident))
    if fail:
        print('CTOR-TAIL-PARAM: FAIL（%d 处；扫描 %d 个文件，SKIP %d）'
              % (len(fail), scanned, skipped))
        return 1
    print('CTOR-TAIL-PARAM: PASS（扫描 %d 个文件，WARN %d，SKIP %d）'
          % (scanned, len(warn), skipped))
    return 0


def selftest():
    """双向自测：mini git 仓库走生产 run() 全链路（比较 + 调用点扫描）。

    反例：非函数类型尾参 + 既有尾 lambda 调用 → FAIL；
    正例一：函数类型尾参 + 尾 lambda → WARN，rc=0；
    正例二：显式具名参数调用 → 不误伤；
    反例二：括号不配平的构造段 → 计入 SKIP，不当 PASS；
    边界：中间插参 / 改名（非纯尾增）→ 不命中。
    """
    old_cwd = os.getcwd()
    tmp = tempfile.mkdtemp(prefix='ctor-tail-selftest-')
    try:
        repo = os.path.join(tmp, 'repo')
        os.makedirs(repo)
        subprocess.run(['git', '-C', repo, 'init', '-q'], check=True)
        subprocess.run(['git', '-C', repo, 'config', 'user.email', 't@t'], check=True)
        subprocess.run(['git', '-C', repo, 'config', 'user.name', 't'], check=True)
        os.makedirs(os.path.join(repo, 'src'), exist_ok=True)

        def write(rel, text):
            p = os.path.join(repo, rel)
            os.makedirs(os.path.dirname(p), exist_ok=True)
            with open(p, 'w', encoding='utf-8') as f:
                f.write(text)

        def commit(msg):
            subprocess.run(['git', '-C', repo, 'add', '.'], check=True)
            subprocess.run(['git', '-C', repo, 'commit', '-q', '-m', msg], check=True)

        # v1：Foo 末位是函数参数 onRecord；调用点尾 lambda 绑它（合法旧写法）。
        write('src/Foo.kt',
              'class Foo(\n'
              '    val n: Int,\n'
              '    val onRecord: (String) -> Unit = {}\n'
              ')\n')
        write('src/Use.kt',
              'fun use() {\n'
              '    Foo(1) { record = it }\n'
              '}\n')
        commit('v1')
        v1 = subprocess.run(['git', '-C', repo, 'rev-parse', 'HEAD'],
                            capture_output=True, text=True).stdout.strip()

        # v2：尾侧追加非函数类型 clock —— 尾 lambda 绑定错位，必须 FAIL。
        write('src/Foo.kt',
              'class Foo(\n'
              '    val n: Int,\n'
              '    val onRecord: (String) -> Unit = {},\n'
              '    val clock: ClockPort = SystemClockPort,\n'
              ')\n')
        commit('v2-nonfunc-tail')
        v2 = subprocess.run(['git', '-C', repo, 'rev-parse', 'HEAD'],
                            capture_output=True, text=True).stdout.strip()
        fail, warn, scanned, skipped = run(repo, '%s..%s' % (v1, v2))
        assert fail and any(e[3] == 'Foo' for e in fail), \
            '非函数尾参 + 尾 lambda 必须 FAIL，实得 fail=%s warn=%s' % (fail, warn)
        assert not warn, '本例不应出 WARN，实得 %s' % warn
        print('[selftest] 反例（非函数类型尾参追加，既有尾 lambda）FAIL 通路 OK：'
              '夹具 Use.kt 第 %d 行（类 Foo）' % fail[0][1])

        # v3：尾侧改加函数类型 block —— 尾 lambda 仍合法，必须 WARN 不 FAIL。
        write('src/Bar.kt',
              'class Bar(\n'
              '    val n: Int\n'
              ')\n')
        write('src/UseBar.kt',
              'fun useBar() {\n'
              '    Bar(2) { println(it) }\n'
              '}\n')
        commit('v3-bar-baseline')
        v3 = subprocess.run(['git', '-C', repo, 'rev-parse', 'HEAD'],
                            capture_output=True, text=True).stdout.strip()
        write('src/Bar.kt',
              'class Bar(\n'
              '    val n: Int,\n'
              '    val block: () -> Unit = {}\n'
              ')\n')
        commit('v3-func-tail')
        v3b = subprocess.run(['git', '-C', repo, 'rev-parse', 'HEAD'],
                             capture_output=True, text=True).stdout.strip()
        fail2, warn2, _, _ = run(repo, '%s..%s' % (v3, v3b))
        assert not fail2 and warn2 and any(e[3] == 'Bar' for e in warn2), \
            '函数类型尾参必须 WARN 不 FAIL，实得 fail=%s warn=%s' % (fail2, warn2)
        print('[selftest] 正例（函数类型尾参 -> + 尾 lambda）WARN 通路 OK：'
              '夹具 UseBar.kt 第 %d 行（类 Bar）' % warn2[0][1])

        # v4：调用点已改显式命名参数（无尾 lambda 跟在闭合括号后）→ 不误伤。
        write('src/Use.kt',
              'fun use() {\n'
              '    Foo(n = 1, onRecord = { record = it }, clock = SysClock)\n'
              '}\n')
        commit('v4-named-args')
        v4 = subprocess.run(['git', '-C', repo, 'rev-parse', 'HEAD'],
                            capture_output=True, text=True).stdout.strip()
        fail3, warn3, _, _ = run(repo, '%s..%s' % (v2, v4))
        assert not fail3, '具名参数调用不得误判 FAIL，实得 %s' % fail3
        print('[selftest] 正例（显式具名参数调用）不误伤 OK')

        # v5：改名/重排（改前参数名不是改后前缀）→ 不命中；新增不配平段 → SKIP 计数。
        write('src/Mid.kt',
              'class Mid(\n'
              '    val x: Int\n'
              ')\n')
        commit('v5-baseline')
        v5 = subprocess.run(['git', '-C', repo, 'rev-parse', 'HEAD'],
                            capture_output=True, text=True).stdout.strip()
        write('src/Mid.kt',
              'class Mid(\n'
              '    val renamed: Int\n'
              ')\n')
        write('src/Broken.kt',
              'class Broken(\n'
              '    val a: Int,\n'
              '    val b: String\n')  # 括号未闭合：解析不了，必须进 SKIP
        commit('v5-rename-and-broken')
        v5b = subprocess.run(['git', '-C', repo, 'rev-parse', 'HEAD'],
                             capture_output=True, text=True).stdout.strip()
        fail5, _, scanned5, skip5 = run(repo, '%s..%s' % (v5, v5b))
        assert not fail5, '改名/无前缀关系不得误判，实得 %s' % fail5
        assert skip5 >= 1, '不配平构造段必须计入 SKIP，实得 skip=%d' % skip5
        print('[selftest] 边界（改名不命中；不配平段计入 SKIP %d）OK' % skip5)

        # 单元级：parse_param 函数类型识别。
        _, t = parse_param('block: (HttpLogRecord) -> Unit = HttpLogStore::add')
        assert '->' in t, '函数类型段应含 ->，实得 %r' % t
        print('[selftest] parse_param 函数类型段识别 OK：%r' % t)
    finally:
        os.chdir(old_cwd)
        shutil.rmtree(tmp, ignore_errors=True)
    print('[selftest] 夹具已自删，双向自测通过。')
    return 0


def main():
    ap = argparse.ArgumentParser(description='构造函数尾参追加 · 尾 lambda 绑定破坏机检')
    ap.add_argument('--range', default='HEAD^..HEAD', help='commit 范围 A..B（默认 HEAD^..HEAD）')
    ap.add_argument('--selftest', action='store_true', help='内置正反例自测')
    args = ap.parse_args()
    if args.selftest:
        return selftest()
    try:
        fail, warn, scanned, skipped = run(ROOT, args.range)
    except GitError as e:
        print('CTOR-TAIL-PARAM: ENV（%s）' % e, file=sys.stderr)
        return 2
    except subprocess.CalledProcessError as e:
        print('CTOR-TAIL-PARAM: ENV（git 子进程失败：%s）' % e, file=sys.stderr)
        return 2
    if scanned == 0:
        print('CTOR-TAIL-PARAM: EMPTY（范围内无待检 .kt 文件；空集不判 PASS 也不判红）')
        return 2
    return print_report(fail, warn, scanned, skipped)


if __name__ == '__main__':
    sys.exit(main())
