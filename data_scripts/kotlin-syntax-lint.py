#!/usr/bin/env python3
"""Kotlin 语法级预检（2026-11-26 事故产物）。

为什么要有它：沙箱没有 Android 编译链（禁本地编译），语法错误只能由云端 CI 抓；
而一次语法错误会让 Verify + Screenshot 两路同时红（实测 38960a6 红：
SearchPagingOrchestrator.kt:75 `),` 后接 `)`，if 条件里多了一个逗号），
代价是两轮 runner + 两轮人工排查。压成脚本，push 前必跑，把「编译才能发现的
最低级错误」提前到本地零成本拦掉。

只做能确定判死的两条（宁缺不误杀）：
  S1 括号不配平（去注释/字符串后，{} () [] 三类）
  S2 if/while 条件内多余尾逗号（Kotlin 允许实参列表尾逗号，但不允许在
     条件表达式里跟 ),  —— 这是本仓真实踩到的坑）

用法：python3 data_scripts/kotlin-syntax-lint.py [--git-rel <仓库相对路径>] [文件...]
（不给文件时：只查 git 本轮改动/新增的 .kt，避免历史文件误伤）
--git-rel：显式给出被验文件在仓库内的相对路径，S4 跟踪态判定用它问 HEAD；
  快照模式（文件落在 /tmp 临时目录）从路径猜不出 rel，必须由调用方传。
  不传时退回原有「路径 → 仓库相对路径」推断，旧调用方零影响（向后兼容）。
退出码：0 = 无硬错；1 = 有硬错（不推）。
"""
# 只读判定不得抢 .git/index.lock：满槽并发下主控提交会被判据的 git status 撞锁。
# 为什么在脚本顶部设：GIT_OPTIONAL_LOCKS=0 让 git 放弃刷新索引（只读足够）。
import os as _os; _os.environ.setdefault('GIT_OPTIONAL_LOCKS', '0')
import glob
import json
import os
import re
import subprocess
import sys


def strip_noise(src: str) -> str:
    """去掉注释与字符串内容，保留换行以便回源行号；保留引号占位避免误配括号。"""
    out = []
    i, n = 0, len(src)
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
                    # 原始串结尾常见 `"""...""""`：连续 3+ 个引号一并算作收尾，
                    # 多出的引号是内容里的引号，不能当成重新开串（实测误报来源）。
                    run = 0
                    while i + run < n and src[i + run] == '"':
                        run += 1
                    if run >= 3:
                        i += run
                        break
                    out.append(' ')
                    i += 1
                    continue
                if i >= 0 and src[i] == '"':
                    i += 1
                    break
                if not triple and src[i] == '$' and i + 1 < n and src[i + 1] == '{':
                    # 模板 ${...} 里可以跨行，内容自成配平：整段按不可见处理，
                    # 否则规范串被换行截断，模板代码被当成真代码 → 括号失衡误报（实测）。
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
                if src[i] == '\\':  # 转义：\" 不是字符串结束（实测误报来源）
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
            # 反引号标识符（测试函数名常见，如 `M4 ... 不误判 ASSET`）：整段按不可见处理，
            # 否则名字里的大写词会被 S8 当成无出处符号误报（实测 HeightMapDecoderTest.kt:374）。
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


PAIRS = {'{': '}', '(': ')', '[': ']'}


def check_balance(clean: str):
    stack, errs = [], []
    line = 1
    for ch in clean:
        if ch == '\n':
            line += 1
        elif ch in PAIRS:
            stack.append((ch, line))
        elif ch in PAIRS.values():
            if not stack or PAIRS[stack[-1][0]] != ch:
                errs.append((line, '闭合符 %s 不匹配' % ch))
                continue
            stack.pop()
    for op, ln in stack[-3:]:
        errs.append((ln, '未闭合的 %s' % op))
    return errs


IF_HEAD = re.compile(r'(?:^|[^\w.])if\s*\(|(?:^|[^\w.])while\s*\(')


def check_cond_trailing_comma(clean: str):
    """S2：if/while 条件文本以逗号结尾 —— Kotlin 语法硬错。"""
    errs = []
    for m in IF_HEAD.finditer(clean):
        start = m.end() - 1  # 指向 (
        depth, i = 0, start
        while i < len(clean):
            if clean[i] in '([':
                depth += 1
            elif clean[i] in ')]':
                depth -= 1
                if depth == 0:
                    break
            i += 1
        inner = clean[start + 1:i].rstrip()
        if inner.endswith(','):
            errs.append((clean.count('\n', 0, i) + 1, '条件表达式内多余尾逗号（,)）'))
    return errs


def check_template_glued_cjk(src: str):
    """S4：字符串模板 `$ident` 紧跟汉字 —— Kotlin 把汉字当标识符字符，整个粘连成
    一个未定义标识符（实测两次：`"$scopeLabel出场"`、`"$rareChar又笑了一声"`，
    均只由云端 CI 抓出）。判据精确到 CJK 统一表意文字块，不误伤 `$x，`（引号外）。"""
    errs = []
    for m in re.finditer(r'\$[A-Za-z_][A-Za-z0-9_]*([\u4e00-\u9fff])', src):
        ln = src.count('\n', 0, m.start()) + 1
        errs.append((ln, '字符串模板 %s%s 粘连汉字（须写成 ${%s}%s）'
                     % (m.group(0)[:-1], m.group(1), m.group(0)[1:-1], m.group(1))))
    return errs


_TOKEN_GUARD_TEST = 'app/src/test/java/io/legado/app/ui/components/DesignTokenGuardTest.kt'
_HEX8 = re.compile(r'(?<![0-9A-Fa-f])0x[0-9A-Fa-f]{8}(?![0-9A-Fa-fLu])')


def _token_guard_sets():
    """从设计令牌守护测试里读基线清单：它才是唯一事实源，脚本不另立一份（否则两处漂移）。"""
    try:
        src = open(_TOKEN_GUARD_TEST, encoding='utf-8').read()
    except OSError:
        return None
    baseline = set(re.findall(r'"(io/legado/app/ui/[^"]+\.kt)"', src))
    return baseline | {'io/legado/app/ui/components/ComponentPalette.kt'}


def check_inline_hex(path: str, src: str):
    """S5：ui 层基线外的 8 位裸色值 —— 会直接判红 DesignTokenGuardTest（实测 Q-807 新增自绘 View 踩到）。
    基线清单从守护测试自身解析，保证本地预检与云端单测同一口径。"""
    rel = path.replace('\\', '/')
    if 'app/src/main/java/io/legado/app/ui/' not in rel:
        return []
    idx = rel.find('io/legado/app/ui/')
    if idx < 0:
        return []
    rel_ui = rel[idx:]
    allowed = _token_guard_sets()
    if allowed is None or rel_ui in allowed:
        return []
    errs = []
    for m in _HEX8.finditer(src):
        errs.append((src.count('\n', 0, m.start()) + 1,
                     'ui 层基线外裸色值 %s（改走 ComponentPalette 令牌，否则 DesignTokenGuardTest 判红）' % m.group(0)))
    return errs


_INTERNAL_IMPORTS = {
    # RowScope.weight 是成员扩展，Row{ } 内直接可用；显式 import 会解析到 internal 的
    # RowColumnParentData?.weight → 云端编译 "Cannot access ... it is internal"（run 46533697558 实测）。
    'androidx.compose.foundation.layout.weight':
        'RowScope.weight 是成员扩展，删掉该 import 即可（Row{ } 内可直接 Modifier.weight）',
}


def check_internal_import(path: str, src: str):
    """S6：显式 import 了 Compose 的 internal 符号 —— 编译期必红，本地零成本拦。"""
    errs = []
    for m in re.finditer(r'^\s*import\s+([\w.]+)\s*$', src, re.M):
        hit = _INTERNAL_IMPORTS.get(m.group(1))
        if hit:
            ln = src.count('\n', 0, m.start()) + 1
            errs.append((ln, 'internal 符号 import：%s —— %s' % (m.group(1), hit)))
    return errs


def check_style_only_params(clean: str):
    """S3：BasicText/Text 不接 fontFamily —— 它只能写在 TextStyle 里。

    实测 2026-11-26：B10 接线在 `BasicText(text=..., style=..., fontFamily=...)`
    上把 fontFamily 当参数直传，两路 CI 编译红。自定义壳 `InkText`/`SpanStyle`
    确实接这个参数，所以只对 BasicText/Text 两个真不接的名字判死，避免误杀。
    """
    errs = []
    for m in re.finditer(r'[Ff]ontFamily\s*=', clean):
        pre = clean[:m.start()]
        depth, i = 0, len(pre) - 1
        while i >= 0:
            c = pre[i]
            if c == ')':
                depth += 1
            elif c == '(':
                if depth == 0:
                    name = re.search(r'([A-Za-z_]\w*)\s*$', pre[:i])
                    if name and name.group(1) in ('BasicText', 'Text'):
                        errs.append((clean.count('\n', 0, m.start()) + 1,
                                     '%s 不接受 fontFamily 参数（应写进 TextStyle）' % name.group(1)))
                    break
                depth -= 1
            i -= 1
    return errs



LINE_WARN = 600  # 与 check-frankenstein.py 的 LINE_WARN 同口径（p95，只作审计告警）
NEW_FILE_FAIL = 900  # 新增文件物理行硬顶，与 W20b 的 900 有效行硬顶同一数量级


def check_new_oversized(path: str, git_rel: str = None):
    """S4：新增文件 >=900 物理行 -> FAIL。

    为什么从 600 放宽到 900（2026-12-02，用户令「让行数预算这些机制更加灵活一些」）：
    600 与 W20b 的 900 上限互相打架，子代理按规则本该放行，却撞 lint 红，
    W297 因此把 776 行压到 536 行（删注释与空行），属于为数字改结构；
    预算的裁量权归 W20b 与派单 R 值，lint 只兜住真正的巨型文件。

    为什么仍只管"新增"：仓内既有 50 个 >=600 行文件是历史包袱（棘轮在册），
    只对新文件设顶，才既止血又不误杀存量。

    git_rel：被验文件在仓库内的相对路径（快照模式由调用方显式传入）。HEAD 跟踪态
    判定只认这个路径；不传时退回从传入路径猜仓库相对路径（旧行为，向后兼容）。
    """
    try:
        lines = sum(1 for _ in open(path, encoding='utf-8', errors='ignore'))
    except OSError:
        return []
    if lines < NEW_FILE_FAIL:
        return []
    # 绝对路径会让 `git cat-file HEAD:<abs>` 永远失败 → 跟踪文件被误判为新增（假红）。
    # 快照模式（/tmp/evidence-rev-*）路径不在仓库树内，前缀匹配必然失败；2026-12-01
    # 第二次实证（Q-830 后复发）：证据包透传快照绝对路径，754 行在册包袱被误判新增。
    if git_rel:
        rel = git_rel
    else:
        rel = path
        top = subprocess.run(['git', 'rev-parse', '--show-toplevel'],
                             capture_output=True, text=True).stdout.strip()
        if top and path.startswith(top + '/'):
            rel = os.path.relpath(path, top)
    in_head = subprocess.run(['git', 'cat-file', '-e', 'HEAD:%s' % rel],
                             capture_output=True).returncode == 0
    if in_head:
        return []
    return [(1, '新增文件 %d 行 >= %d，会顶高债务棘轮（先拆再交）' % (lines, LINE_WARN))]


STDLIB = set('''String Int Long Float Double Boolean Char Byte Short Any Unit Nothing Array
List MutableList Map MutableMap Set MutableSet Pair Triple Sequence Iterator Collection
Exception Throwable Error Regex StringBuilder IntArray BooleanArray FloatArray ByteArray
CharArray DoubleArray LongArray ShortArray Comparable Number CharSequence Runnable
Object Class Void Enum Math System Thread
Deprecated Suppress JvmStatic JvmField JvmName JvmOverloads Volatile Synchronized
IllegalArgumentException IllegalStateException UnsupportedOperationException
NullPointerException IndexOutOfBoundsException InterruptedException ArithmeticException
Override Deprecated Suppress JvmInline OptIn ExperimentalStdlibApi'''.split())

DECL_RE = re.compile(r'\b(?:class|object|interface|fun|val|var|typealias|enum\s+class|annotation\s+class)\s+([A-Z][A-Za-z0-9_]*)')
USE_RE = re.compile(r'(?<![\w.])([A-Z][A-Za-z0-9_]{2,})')

# 同包声明表 / 可见性表 / 全量兜底扫描覆盖的源集：app 与 core 的 main、test 都要收。
# 为什么按完整包名建索引：core 包前缀 io.legado.app.core.*、app 包前缀 io.legado.app.ui.*，
# 二者无同名包（实测 comm 交集为空），按包名字典 key 归并不会把跨源集同名符号并到一起。
SOURCE_ROOTS = ['app/src', 'core/src']


def _kt_files():
    """跨源集收集 .kt（相对 CWD）；替代旧版只扫 app/src 的单源集 glob。"""
    out = []
    for rel in SOURCE_ROOTS:
        out.extend(glob.glob(os.path.join(rel, '**/*.kt'), recursive=True))
    return out


_PKG = {}


def pkg_decls():
    """package -> 该包下声明过的顶层名集合（S8 判"同包可见"用）。"""
    if _PKG:
        return _PKG
    for f in _kt_files():
        try:
            src = open(f, encoding='utf-8', errors='ignore').read()
        except OSError:
            continue
        pm = re.search(r'^package\s+([\w.]+)', src, re.M)
        pkg = pm.group(1) if pm else ''
        _PKG.setdefault(pkg, set()).update(DECL_RE.findall(strip_noise(src)))
    return _PKG


UNIT_EXT = {'dp': 'androidx.compose.ui.unit.dp',
            'sp': 'androidx.compose.ui.unit.sp',
            'em': 'androidx.compose.ui.unit.em',
            'pt': 'androidx.compose.ui.unit.pt'}
UNIT_USE_RE = re.compile(r'(?<![\w.])\d+(?:\.\d+)?\.(dp|sp|em|pt)\b(?!\s*\()')
UNIT_SELF_DECL = re.compile(r'(?m)^\s*(?:internal\s+|private\s+|public\s+)?'
                            r'val\s+(?:Int|Float|Double)\.(dp|sp|em|pt)\b')


def check_unit_ext_import(path: str, clean: str):
    """S8b：小写扩展属性 .dp/.sp/.em/.pt 必须能在 import 里找到出处。

    为什么：S8 只判大写符号、S6 只扫 import 行，`fun f() = 8.dp` 这种小写扩展属性
    漏 import 两路都看不见（2026-11-26 复核实测：KOTLIN-LINT PASS + DEP-SYMBOLS PASS，
    编译器却必红）。这条按"使用点 ↔ import"补出处，只在小写扩展属性上生效，不误伤大写符号。
    例外：星号导入 `androidx.compose.ui.unit.*`、同文件自定义 `val Int.dp` 不判（归属不唯一）。
    """
    errs = []
    if not UNIT_USE_RE.search(clean):
        return errs
    if re.search(r'(?m)^import\s+androidx\.compose\.ui\.unit\.\*\s*$', clean):
        return errs
    if UNIT_SELF_DECL.search(clean):
        return errs
    for name in sorted(set(UNIT_USE_RE.findall(clean))):
        pat = r'(?m)^import\s+' + re.escape(UNIT_EXT[name]) + r'\s*$'
        if re.search(pat, clean):
            continue
        m = re.search(r'(?<![\w.])\d+(?:\.\d+)?\.' + name + r'\b', clean)
        ln = clean.count('\n', 0, m.start()) + 1 if m else 1
        errs.append((ln, 'S8b 扩展属性 .%s 无 import（需 %s，编译必错）' % (name, UNIT_EXT[name])))
    return errs


def check_symbol_origin(path: str, clean: str):
    """S8：用到的每个大写符号必须有出处（import / 同文件声明 / 同包声明）。

    为什么：2026-11-26 把 731 行面板拆成 4 个文件，import 没随迁（Orientation、
    TextFieldValue 抄错包，另两处漏 dp），两路 CI 同红 24 条。这类"用了但没 import"
    的错误 S1~S5 全看不见，因为文本层面完全合法，只有编译器认得出。
    只看不是成员访问（前面不是 '.'）的大写标识符；泛型/注解/标准库走白名单。
    """
    errs = []
    # 星号导入（import java.io.* / androidx.compose.layout.*）无法逐个判出处，整文件跳过
    if re.search(r'(?m)^import\s+[\w.]+\*', clean):
        return []
    imports = set()
    for line in clean.splitlines():
        t = line.strip()
        if t.startswith('import '):
            q = t[7:].split(' as ')[-1].strip()
            imports.add(q.split('.')[-1])
    declared = set(DECL_RE.findall(clean))
    # 枚举常量（KEEP_OPEN 这类全大写条目）也算本文件声明，否则整仓误报
    # 文件里只要有 enum class，就把全部"全大写"名字当作枚举条目（Kotlin 枚举条目不能跨包
    # 单独使用，只有 import Enum.ENTRY 这种反式用法，机检抓不全且不值得；宁可放过不误杀）
    if 'enum class' in clean:
        declared.update(re.findall(r'\b([A-Z][A-Z0-9_]{2,})\b', clean))
        # 枚举条目除全大写外还有 CamelCase 形式（DelHTag / RefreshToc）：条目位置为
        # '{' 或逗号之后、后跟 ( , ; =。这些条目声明在本文件，S8 不得判无出处。
        declared.update(re.findall(r'(?:^|[,{])\s*([A-Z][A-Za-z0-9_]*)\s*(?:\(|,|;|=)', clean, re.M))
    pm = re.search(r'^package\s+([\w.]+)', clean, re.M)
    same_pkg = pkg_decls().get(pm.group(1) if pm else '', set())
    seen = set()
    tol = load_tolerance()
    for m in USE_RE.finditer(clean):
        name = m.group(1)
        if name in imports or name in declared or name in same_pkg or name in STDLIB or name in tol:
            continue
        if name in seen:
            continue
        seen.add(name)
        errs.append((clean.count('\n', 0, m.start()) + 1,
                     '符号 %s 无 import / 同文件声明 / 同包声明出处（拆分搬迁最常漏）' % name))
    return errs[:12]


_VIS = {}


def internal_types():
    """typeName -> 'internal'/'private'（全局收集，S7 判可见性传递用）。"""
    if _VIS:
        return _VIS
    for f in _kt_files():
        try:
            src = open(f, encoding='utf-8', errors='ignore').read()
        except OSError:
            continue
        clean = strip_noise(src)
        pm = re.search(r'^package\s+([\w.]+)', clean, re.M)
        pkg = pm.group(1) if pm else ''
        for m in re.finditer(r'\b(internal|private)\s+(?:data\s+)?(?:sealed\s+)?'
                             r'(?:class|object|interface|typealias)\s+([A-Z][A-Za-z0-9_]*)', clean):
            # 只收 internal/private 且按包登记：同名 Cell 在别的包是 private，跨包误判会白白判死
            _VIS[(pkg, m.group(2))] = m.group(1)
    return _VIS


def check_visibility(path: str, clean: str):
    """S7：public 函数不得把 internal/private 类型放在参数或返回类型上。

    实测 2026-11-26：拆出的 InkContentEditRules.kt 里 `fun projectEdit(projection: internal class ContentEditProjection)`
    直接编译失败（'public' function exposes its 'internal' parameter type）。这类错文本完全合法，
    只有编译器认，所以必须在 push 前用声明表比对。只看非 internal/private 的 fun。
    """
    errs = []
    vis = internal_types()
    if not vis:
        return errs
    pm = re.search(r'^package\s+([\w.]+)', clean, re.M)
    pkg = pm.group(1) if pm else ''
    lines = clean.splitlines()
    for m in re.finditer(r'(?m)^(?!\s*(?:internal|private))((?:[\w@<>]+\s+)*?)fun\s+'
                         r'([A-Za-z_]\w*)\s*\(([^)]*)\)\s*(?::\s*([^={\n]+))?', clean):
        # 修饰符常写在上一行（@Composable 下面一行 private fun），必须回看两行
        ln = clean.count('\n', 0, m.start())
        prev = ' '.join(lines[max(0, ln - 1):ln + 4])
        if re.search(r'\b(internal|private)\b', prev):
            continue
        types = set(re.findall(r'\b([A-Z][A-Za-z0-9_]*)\b', m.group(3) or ''))
        ret = m.group(4) or ''
        types |= set(re.findall(r'\b([A-Z][A-Za-z0-9_]*)\b', ret))
        hit = [t for t in types if vis.get((pkg, t))]
        if hit:
            errs.append((clean.count('\n', 0, m.start()) + 1,
                         'public 函数 %s 暴露 %s 类型 %s（改 internal 或提升类型可见性）'
                         % (m.group(2), vis[(pkg, hit[0])], hit[0])))
    return errs[:10]


TOLERANCE = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'symbol-tolerance.json')


def load_tolerance():
    """HEAD 里"本就解析不了但一直编译正常"的符号集合（JDK 默认导入、注解、继承常量等）。

    为什么需要：S8 白名单靠枚举 JDK 类型是打地鼠（System/ArrayList/Throws/RESULT_OK…），
    全仓一跑 300+ 条误报，脚本就被自己废掉。改成"存量容忍、增量判死"：从 HEAD 基线
    生成容忍集，只有**新出现**的无出处符号才 FAIL——正好命中拆分/搬迁漏 import。
    """
    try:
        with open(TOLERANCE, encoding='utf-8') as f:
            return set(json.load(f))
    except (OSError, ValueError):
        return set()


PACK_MAP = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'import-pack-map.json')


def load_pack_map():
    """S5 的判据来源：从 CI 绿基线（16bc12b）生成的 符号->包 种子。

    为什么不用"扫当前工作树"：错误的 import 本身就在树里（88e62bc 已推红），
    自举会把错包算成合法用法。种子来自干净基线 + 人工维护，才判得动。
    为什么不覆盖非 compose 符号：同名跨域太密（Canvas 有 android.graphics 版），
    全量比对误报 2300+ 条，实测不可用；compose 面才是手抄错包的重灾区。

    值形态：单源条目是 "包名" 字符串；同名多源条目是 {"pkgs": [...], "note": "..."}
    对象（如 SpringSpec 同时存在 Compose 泛型版与契约层 data class 版），判据按
    pkgs 集合成员比对，两个已核实来源之间放行，第三来源仍判不符。
    """
    try:
        with open(PACK_MAP, encoding='utf-8') as f:
            return json.load(f)
    except (OSError, ValueError):
        return {}


def check_import_package(path: str, pmap):
    """S5：import 的包与种子登记不一致 -> FAIL。

    实测 2026-11-26 拆 731 行面板：`Orientation` 抄成 foundation（应 gestures）、
    `TextFieldValue` 抄成 ui.text（应 ui.text.input）、两文件漏 `dp`，两路 CI 同红。
    S1~S4 只看括号/参数/行数，看不见"包错了"；S5 用种子表当场判死。
    未知符号不判（新依赖合法，交由 CI 编译兜底），避免误杀。
    """
    errs = []
    try:
        lines = open(path, encoding='utf-8', errors='ignore').read().splitlines()
    except OSError:
        return errs
    for i, line in enumerate(lines, 1):
        t = line.strip()
        if not t.startswith('import ') or ' as ' in t:
            continue
        q = t[7:].strip()
        if '.' not in q:
            continue
        pkg, name = q.rsplit('.', 1)
        want = pmap.get(name)
        if not want:
            continue
        # 同名多源条目值为对象（pkgs 白名单）；单源条目仍是字符串包名。
        if isinstance(want, dict):
            allowed = want.get('pkgs') or []
            if not allowed:
                continue  # 种子条目缺来源清单，按未知符号交 CI 编译兜底，不硬判
        else:
            allowed = [want]
        if pkg not in allowed:
            errs.append((i, 'import %s 的包与基线登记不符（基线：%s）' % (q, ' 或 '.join(allowed))))
    return errs


def gen_tolerance():
    """从 HEAD 生成容忍集：跑同一套判据，把"无出处但存量如此"的名字收进 json。"""
    files = [f for f in subprocess.run(['git', 'ls-tree', '-r', '--name-only', 'HEAD', '--',
                                        'app/src', 'core/src'],
                                       capture_output=True, text=True).stdout.split() if f.endswith('.kt')]
    with open(TOLERANCE, 'w', encoding='utf-8') as fh:
        fh.write('[]')  # 先清空：否则旧容忍集会把本应新收集的符号全吞掉（实测踩过）
    tol = set()
    for f in files:
        src = subprocess.run(['git', 'show', 'HEAD:' + f], capture_output=True, text=True).stdout
        clean = strip_noise(src)
        for _, why in check_symbol_origin(f, clean):
            m = re.search(r'符号 (\w+) ', why)
            if m:
                tol.add(m.group(1))
    with open(TOLERANCE, 'w', encoding='utf-8') as fh:
        json.dump(sorted(tol), fh, ensure_ascii=False, indent=0)
    print('TOLERANCE: %d 个存量容忍符号写入 %s' % (len(tol), TOLERANCE))


def selftest() -> int:
    """双向自测（tempfile 迷你仓，判定走生产 check_symbol_origin，夹具自删）。

    正例：core/src/main 声明的类型，core/src/test 同包裸用 —— 同包声明表扩到 core 后
    必须收录，不得再判「无出处」（本次 O1 误报回归锁）。
    反例：app 文件引用仓内根本不存在的大写符号 —— 必须仍判红，防止修成全部放行。
    """
    import shutil
    import tempfile
    old_cwd = os.getcwd()
    t = tempfile.mkdtemp(prefix='kt-lint-selftest-')
    try:
        os.chdir(t)
        os.makedirs('core/src/main/java/io/legado/app/core/demo', exist_ok=True)
        os.makedirs('core/src/test/java/io/legado/app/core/demo', exist_ok=True)
        open('core/src/main/java/io/legado/app/core/demo/CoreState.kt', 'w', encoding='utf-8').write(
            'package io.legado.app.core.demo\n\n'
            'data class CoreState(val x: Int)\n')
        use = 'core/src/test/java/io/legado/app/core/demo/UseDemo.kt'
        open(use, 'w', encoding='utf-8').write(
            'package io.legado.app.core.demo\n\nfun demo() = CoreState(1)\n')
        _PKG.clear()
        _VIS.clear()
        clean = strip_noise(open(use, encoding='utf-8').read())
        errs = check_symbol_origin(use, clean)
        assert not errs, 'core 同包跨文件声明不得误报，实得：%s' % errs
        print('[selftest] 正例（core main/test 同包跨文件声明）不误报 OK')

        os.makedirs('app/src/main/java/io/legado/app/use', exist_ok=True)
        badf = 'app/src/main/java/io/legado/app/use/PhantomCall.kt'
        open(badf, 'w', encoding='utf-8').write(
            'package io.legado.app.use\n\nfun call() = PhantomWidget(1)\n')
        _PKG.clear()
        _VIS.clear()
        clean2 = strip_noise(open(badf, encoding='utf-8').read())
        errs2 = check_symbol_origin(badf, clean2)
        assert any('PhantomWidget' in why for _, why in errs2), \
            '真缺失符号必须判红，实得：%s' % errs2
        print('[selftest] 反例（仓内不存在的符号）仍判红 OK：%s' % errs2[0][1])
    finally:
        os.chdir(old_cwd)
        shutil.rmtree(t, ignore_errors=True)
    print('[selftest] 夹具已自删，双向自测通过。')
    return 0


def main() -> int:
    args = sys.argv[1:]
    if '--selftest' in args:
        return selftest()
    if '--gen-tolerance' in args:
        gen_tolerance()
        return 0
    # 抽取 --git-rel <rel>：显式仓库相对路径，仅供 S4 跟踪态判定；
    # 其余参数仍是被验文件。不传 git_rel 时 check_new_oversized 退回旧推断行为。
    git_rel = None
    files = []
    i = 0
    while i < len(args):
        if args[i] == '--git-rel':
            if i + 1 < len(args):
                git_rel = args[i + 1]
                i += 2
            else:
                i += 1
        else:
            files.append(args[i])
            i += 1
    if not files:
        files = []
        out = subprocess.run(['git', 'status', '--porcelain', '-uno'],
                             capture_output=True, text=True).stdout
        for row in out.splitlines():
            path = row[3:].strip().strip('"')
            if path.endswith('.kt'):
                files.append(path)
        if not files:
            files = _kt_files()
    bad = 0
    pmap = load_pack_map()
    for f in files:
        try:
            src = open(f, encoding='utf-8', errors='ignore').read()
        except OSError:
            continue
        clean = strip_noise(src)
        for ln, why in (check_balance(clean) + check_cond_trailing_comma(clean)
                         + check_template_glued_cjk(src) + check_inline_hex(f, src)
                         + check_internal_import(f, src)
                         + check_style_only_params(clean) + check_new_oversized(f, git_rel)
                         + check_import_package(f, pmap) + check_symbol_origin(f, clean)
                         + check_unit_ext_import(f, clean)
                         + check_visibility(f, clean)):
            print('FAIL %s:%d %s' % (f, ln, why))
            bad += 1
    print('KOTLIN-LINT: %s（%d 个文件）' % ('FAIL' if bad else 'PASS', len(files)))
    return 1 if bad else 0


if __name__ == '__main__':
    sys.exit(main())
