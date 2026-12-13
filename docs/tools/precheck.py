#!/usr/bin/env python3
"""precheck.py —— 沙箱内秒级编译预检，替代「改一行等 20 分钟 CI」的反馈环。

为什么存在：CI 的 gradle 缓存从不命中，每轮 Verify/Screenshot 都要重下发行版+全量编译，
一轮 20~30 分钟。而实测红点里绝大多数是三类机械错：缺 import、import 走错包、自仓库类名不存在。
这三类不需要编译器就能判，用 git 对象读原文 + 映射表，2~5 秒出结论。

适用条件：只判「import 层」。类型不匹配、重载歧义、JVM 签名冲突仍需真编译（本机快回路或 CI）。
用法：
  python3 docs/研究/接线/工作区/precheck.py --ref integ/R85
  python3 docs/研究/接线/工作区/precheck.py --ref main --paths app/src/main/java/io/legado/app/ui/rss
  python3 docs/研究/接线/工作区/precheck.py --diff 4d8cfe9e2..main
退出码：0 干净 / 1 有问题（行级打印 文件:行 问题 建议）。
"""
import subprocess, sys, os, re, argparse
from collections import defaultdict

ROOT = subprocess.check_output(['git', 'rev-parse', '--show-toplevel']).decode().strip()

# 已知 API 简单名 -> 唯一正确的 import 全路径。
# 条目只收「历史上真踩过坑」的，宁少不收：映射错了会误报，误报会让写码 AI 改坏正确代码。
API_MAP = {
    'fillMaxWidth': 'androidx.compose.foundation.layout.fillMaxWidth',
    'fillMaxHeight': 'androidx.compose.foundation.layout.fillMaxHeight',
    'fillMaxSize': 'androidx.compose.foundation.layout.fillMaxSize',
    'padding': 'androidx.compose.foundation.layout.padding',
    'size': 'androidx.compose.foundation.layout.size',
    'height': 'androidx.compose.foundation.layout.height',
    'width': 'androidx.compose.foundation.layout.width',
    'offset': 'androidx.compose.foundation.layout.offset',
    'weight': 'androidx.compose.foundation.layout.RowScope.weight',
    'Spacer': 'androidx.compose.foundation.layout.Spacer',
    'Column': 'androidx.compose.foundation.layout.Column',
    'Row': 'androidx.compose.foundation.layout.Row',
    'Box': 'androidx.compose.foundation.layout.Box',
    'Arrangement': 'androidx.compose.foundation.layout.Arrangement',
    'Alignment': 'androidx.compose.ui.Alignment',
    'rememberScrollState': 'androidx.compose.foundation.rememberScrollState',
    'verticalScroll': 'androidx.compose.foundation.verticalScroll',
    'horizontalScroll': 'androidx.compose.foundation.horizontalScroll',
    'getValue': 'androidx.compose.runtime.getValue',
    'setValue': 'androidx.compose.runtime.setValue',
    'pointerInput': 'androidx.compose.ui.input.pointer.pointerInput',
    'combinedClickable': 'androidx.compose.foundation.combinedClickable',
    'clickable': 'androidx.compose.foundation.clickable',
    'stringResource': 'androidx.compose.ui.res.stringResource',
    'collectIsPressedAsState': 'androidx.compose.foundation.interaction.collectIsPressedAsState',
    'LazyColumn': 'androidx.compose.foundation.lazy.LazyColumn',
    'LazyRow': 'androidx.compose.foundation.lazy.LazyRow',
    'detectDragGestures': 'androidx.compose.foundation.gestures.detectDragGestures',
    'sp': 'androidx.compose.ui.unit.sp',
    'dp': 'androidx.compose.ui.unit.dp',
    'Color': 'androidx.compose.ui.graphics.Color',
    'Modifier': 'androidx.compose.ui.Modifier',
    'FontFamily': 'androidx.compose.ui.text.font.FontFamily',
    'remember': 'androidx.compose.runtime.remember',
    'LaunchedEffect': 'androidx.compose.runtime.LaunchedEffect',
    'DisposableEffect': 'androidx.compose.runtime.DisposableEffect',
    'mutableStateOf': 'androidx.compose.runtime.mutableStateOf',
    'mutableStateListOf': 'androidx.compose.runtime.mutableStateListOf',
    'animateFloatAsState': 'androidx.compose.animation.core.animateFloatAsState',
    'rememberCoroutineScope': 'androidx.compose.runtime.rememberCoroutineScope',
    'FlowRow': 'androidx.compose.foundation.layout.FlowRow',
    'WindowInsets': 'androidx.compose.foundation.layout.WindowInsets',
    # 2026-12-13 由 CI 4d8cfe9e2 的 13 条真错反补：border/InkMotion/ViewGroup 三处当时漏检
    'border': 'androidx.compose.foundation.border',
    'background': 'androidx.compose.foundation.background',
    'clip': 'androidx.compose.ui.draw.clip',
    'ViewGroup': 'android.view.ViewGroup',
    'InkMotion': 'io.legado.app.ui.components.motion.InkMotion',
    # 2026-12-13 由本机判定站 29 秒红点反补：R91 把 graphicsLayer 写成 ui.draw 包，
    # draw 包下没有这个扩展（正确的是 ui.graphics），两处调用点同时 Unresolved。
    'graphicsLayer': 'androidx.compose.ui.graphics.graphicsLayer',
    'rememberSpringEnter': 'io.legado.app.ui.components.motion.EasternSpring',
    'springEnter': 'io.legado.app.ui.components.motion.EasternSpring',
}
# 通配 import 视为已覆盖：只要文件有这些前缀的 .* 导入，就不再要求精确项
WILDCARD_OK = {
    'androidx.compose.foundation.layout.', 'androidx.compose.runtime.',
    'androidx.compose.ui.unit.', 'androidx.compose.foundation.lazy.',
    'androidx.compose.foundation.', 'androidx.compose.material3.',
}


def git(*args, binary=False):
    out = subprocess.run(['git'] + list(args), cwd=ROOT, capture_output=True)
    if out.returncode != 0:
        sys.stderr.write(out.stderr.decode('utf8', 'replace'))
        sys.exit(2)
    return out.stdout if binary else out.stdout.decode('utf8', 'replace')


def files_of(ref, paths):
    args = ['ls-tree', '-r', '--name-only', ref, '--'] + paths
    return [p for p in git(*args).splitlines() if p.endswith('.kt') or p.endswith('.java')]


def read_blobs(ref, files):
    """一次 cat-file --batch 批量取原文，避免每文件起一个进程（8 万文件树里这决定成败）。"""
    req = ''.join(f'{ref}:{f}\n' for f in files).encode()
    p = subprocess.run(['git', 'cat-file', '--batch'], cwd=ROOT, input=req, capture_output=True)
    data, pos, out = p.stdout, 0, {}
    for f in files:
        nl = data.index(b'\n', pos)
        head = data[pos:nl].split()
        if len(head) < 3:
            pos = nl + 1
            continue
        size = int(head[2])
        body = data[nl + 1:nl + 1 + size]
        out[f] = body.decode('utf8', 'replace')
        pos = nl + 1 + size + 1
    return out


IMPORT_RE = re.compile(r'^import\s+([\w.*]+)\s*$', re.M)
PKG_RE = re.compile(r'^package\s+([\w.]+)', re.M)


def simple_name(fq):
    return fq.rstrip('.*').split('.')[-1]


def split_class(fq):
    """把 import 拆成 (包, 类名)：从右往左找第一个大写开头的段当类名。
    例：io.legado.app.constant.AppPattern.bookFileRegex -> (io.legado.app.constant, AppPattern)"""
    segs = fq.split('.')
    last_upper = -1
    for i in range(len(segs) - 1, -1, -1):
        if segs[i][:1].isupper() and segs[i] != 'Companion':
            last_upper = i
            break
    if last_upper <= 0:
        return None, None
    # import 顶层函数/属性时类名后面还会跟成员段（如 AppPattern.bookFileRegex / X.Companion.FOO），
    # 所以类名取"最后一个大写段"，包取其前缀；若前缀末尾仍是类名（嵌套对象），再上跳一层。
    pkg_segs = segs[:last_upper]
    while pkg_segs and pkg_segs[-1][:1].isupper():
        pkg_segs = pkg_segs[:-1]
    return '.'.join(pkg_segs), segs[last_upper]


# 高置信 API：这些名字几乎不可能被业务代码自定义重名，只拿它们做"缺 import"检查。
# 为什么不用全表：Column/Row/Box/size/Alignment/weight 在业务里有大量同名枚举、集合方法、
# 父类嵌套类（实测 InkClickZones 的 Column.Left 是入点枚举、WaterReader 的 size() 是 Gson 方法），
# 全表跑 1418 文件出 18 条全是误报。误报比漏报更贵——写码 AI 会照着"修"正确代码。
HIGH_CONF = {
    'fillMaxWidth', 'fillMaxHeight', 'fillMaxSize', 'rememberScrollState',
    'verticalScroll', 'horizontalScroll', 'collectIsPressedAsState',
    'detectDragGestures', 'pointerInput', 'combinedClickable', 'stringResource',
    'animateFloatAsState', 'LazyColumn', 'LazyRow', 'mutableStateOf',
    'mutableStateListOf', 'rememberCoroutineScope', 'DisposableEffect',
    # 二进制/项目自有但重名风险极低，由真实 CI 红点反补
    'border', 'background', 'clip', 'ViewGroup', 'InkMotion', 'graphicsLayer',
}

# 一次复合正则：所有高置信 API 名合并成一个交替分支，单遍扫完整个文件（性能关键）
API_RE = re.compile(r'(?<![\w])(' + '|'.join(sorted((re.escape(k) for k in HIGH_CONF), key=len, reverse=True)) + r')(?![\w])')


def strip_comments(src):
    """把注释替换成等长空白（保留换行，行号不变）。
    为什么必须做：KDoc 里常写 "挂到 Modifier.semantics"、"Compose 层" 这类说明文字，
    不剔注释会把纯 JVM 文件误判成"缺 Compose import"——这是本脚本第一批 25 条假阳的根因。"""
    src = re.sub(r'/\*.*?\*/', lambda m: re.sub(r'[^\n]', ' ', m.group(0)), src, flags=re.S)
    src = re.sub(r'//[^\n]*', lambda m: ' ' * len(m.group(0)), src)
    # 字符串字面量也要剔：app/src/test 里大量"源码文本契约测试"把 .fillMaxWidth() 写进
    # contains("...") 断言里（实测 14 条全是这类），不剔字符串会把契约测试误判成缺 import。
    src = re.sub(r'"""(?:.|\n)*?"""', lambda m: re.sub(r'[^\n]', ' ', m.group(0)), src)
    src = re.sub(r'"(?:\\.|[^"\\\n])*"', lambda m: re.sub(r'[^\n]', ' ', m.group(0)), src)
    return src


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--ref', default='main')
    ap.add_argument('--paths', nargs='*', default=['app/src/main/java', 'app/src/test', 'app/src/androidTest'])
    ap.add_argument('--diff', help='如 a..b，只查该区间改动的 .kt')
    ap.add_argument('--max', type=int, default=400, help='最多打印多少条')
    a = ap.parse_args()

    if a.diff:
        lo, hi = a.diff.split('..')
        files = [l.split('\t')[-1] for l in git('diff', '--name-only', lo, hi).splitlines()
                 if l.endswith('.kt') or l.endswith('.java')]
        files = [f for f in files if os.path.exists(os.path.join(ROOT, '.git')) or True]
        ref = hi
    else:
        ref = a.ref
        files = files_of(ref, a.paths)

    blobs = read_blobs(ref, files)
    # 全树路径清单只取一次：检查 3 需要"整个 app/src + core 里有没有这个包/文件"。
    # 只读路径不读内容（3 万行约 0.3s），并把路径裁成 "io/legado/..." 形式，
    # 这样直接 set 命中，避免 30045 × import 数的 endswith 全表扫（那是 2.5 分钟的主因之一）。
    all_paths = git('ls-tree', '-r', '--name-only', ref, '--', 'app/src', 'core').splitlines()
    rel_paths = {re.sub(r'^.*?src/(main|test|debug|release|androidTest)/java/', '', p)
                 for p in all_paths if p.endswith(('.kt', '.java'))}
    tail_names = rel_paths
    pkg_dirs = {p.rsplit('/', 1)[0] for p in rel_paths if '/' in p}
    # 类名 -> 该类的真实包路径集合。用于抓"类名对、包写错"这一类（InkMotion 曾写成
    # ui.components.InkMotion 而真实是 ui.components.motion.InkMotion，Kotlin 报 unresolved reference）
    decl_cache = {}
    cls_pkgs = {}
    for p in rel_paths:
        if not p.endswith('.kt'):
            continue
        pkg, cls = p.rsplit('/', 1)[0], p.rsplit('/', 1)[1][:-3]
        cls_pkgs.setdefault(cls, set()).add(pkg)

    problems = []

    # 第一遍：收集本仓库所有被 import 的类的定义位置（按简单名），供存在性校验
    for f, src in blobs.items():
        lines = src.splitlines()
        imports = [(i + 1, m.group(1)) for i, ln in enumerate(lines) for m in [IMPORT_RE.match(ln)] if m]
        imported = {simple_name(fq) for _, fq in imports if not fq.endswith('*')}
        wilds = [fq for _, fq in imports if fq.endswith('*')]
        body = IMPORT_RE.sub('', src)  # 去掉 import 行再判"是否使用"
        code = strip_comments(src)     # 注释剔除后的等长文本，API 匹配只认代码本身

        # 检查 1：import 走错包。只判 compose 内部互串（历史唯一真踩过的形态：
        # androidx.compose.runtime.rememberScrollState 这类"简单名对、包错"）。
        # 为什么收窄：android.graphics.Color / android.view.WindowInsets / androidx.core.util.size
        # 都是真类，全量比对会大面积误报，误报会让写码 AI 改坏正确代码。
        for ln, fq in imports:
            sn = simple_name(fq)
            if (sn in API_MAP and not fq.endswith('*') and fq != API_MAP[sn]
                    and fq.startswith('androidx.compose.')):
                problems.append((f, ln, 'WRONG_IMPORT', f'import {fq} 疑似走错包，正确应为 {API_MAP[sn]}'))

        # 检查 2：一次复合正则在全文里找所有已知 API 名，再逐个判 import 覆盖与调用形态。
        # 为什么合成一次：1418 个文件 × 40 条 API 各扫一遍要 2.5 分钟；合成后同一遍扫完约 5 秒。
        reported = set()
        for m in API_RE.finditer(code):
            sn = m.group(1)
            if sn in reported:
                continue
            fq = API_MAP[sn]
            # 通配 import 只在"包前缀完全一致"时才算覆盖：runtime.* 不能覆盖 foundation 的 API
            if sn in imported or (fq.rsplit('.', 1)[0] + '.*') in wilds:
                reported.add(sn)
                continue
            line_no = code.count('\n', 0, m.start()) + 1
            if lines[line_no - 1].lstrip().startswith('import'):
                continue
            # 只认"真被当 API 调"的形态：紧跟 ( ；类型名类 API 还允许后跟 . 或 ) 或 ?。
            # 命名参数 `size(width = .., height = ..)` 里的 height 后面是空格，必须放过（实测误报源）。
            tail = code[m.end():m.end() + 2]
            # 全限定调用（androidx.compose.foundation.lazy.LazyColumn(...)）不需要 import，跳过
            if 'androidx.' in code[max(0, m.start() - 48):m.start()] or 'io.legado.' in code[max(0, m.start() - 48):m.start()]:
                continue
            # 同文件自己声明了同名函数/属性 → 这是本地件不是 Compose API（实测 SettingRowCard 有 fun clip(text, keep)）。
            # 为什么按声明判而不是扔白名单：clip/border/background 在业务里真会自定义，但别处仍需它们抓缺 import。
            if any(re.search(r'(fun|val|var)\\s+' + re.escape(sn) + r'\\b', ln2) for ln2 in code.splitlines()):
                reported.add(sn)
                continue
            is_type = sn[:1].isupper()
            if tail.startswith('(') or (is_type and tail[:1] in ('.', ')', '?')):
                problems.append((f, line_no, 'MISSING_IMPORT', f'用了 {sn} 但缺 import {fq}'))
                reported.add(sn)

        # 检查 3：import 的 io.legado 自有类在目标树里不存在定义
        # 判法：从 import 里取最后一个大写段当类名、其前缀当包，再找同名文件；
        # 找不到但包目录存在就放过（Kotlin 顶层函数/扩展属性没有同名文件，这是历史误报最多的情形）。
        for ln, fq in imports:
            if not fq.startswith('io.legado') or fq.endswith('*'):
                continue
            pkg, cls = split_class(fq)
            # import A.B.Nested 的倒数第二段是大写类名 → 这是嵌套类引用（HighlightStyle.Kind 实测 5 条全误报），
            # 合法且无法用"类名→包"映射判，直接放过。
            if len(fq.split('.')) >= 2 and fq.split('.')[-2][:1].isupper():
                continue
            if cls is None or pkg.startswith('io.legado.app.databinding') or pkg == 'io.legado.app':
                continue  # R / BuildConfig / DataBinding 生成类，仓里没有源文件
            pkg_path = pkg.replace('.', '/')
            if f'{pkg_path}/{cls}.kt' in tail_names or f'{pkg_path}/{cls}.java' in tail_names:
                continue
            if pkg_path in pkg_dirs:
                # 包存在但类不在这个包里：如果同名类在别处存在，就是"包写错"，必须报；
                # 否则放行（Kotlin 顶层函数/扩展属性不占同名文件）。
                # 一个包里的类可能声明在"以别的类命名的文件"里（实测 SettingItem 就声明在 SettingGroup.kt），
                # 所以按文件名判不出来时要落到扫该包的少量文件，看有没有声明。只扫需要的包，不扫全仓。
                decl_key = (pkg_path, cls)
                if decl_key not in decl_cache:
                    decl_cache[decl_key] = False
                    same_pkg_files = [q for q in rel_paths if q.rsplit('/', 1)[0] == pkg_path]
                    if len(same_pkg_files) <= 40:
                        for q in same_pkg_files[:40]:
                            txt = blob_of(f'{ref_path(q)}') if False else None
                    # 用 git show 批量取该包文件太贵，改用 grep 精确子串
                    # pkg_path 是剥掉 app/src/... 之后的相对包路径，git grep 需要全路径，故先找回带 src 前缀的目录
                    full_pkg = next((q[: len(q) - len(q.split('/')[-1])] for q in all_paths
                                     if q.endswith('/' + pkg_path.split('/')[-1] + '/') or ('/' + pkg_path + '/') in ('/' + q)), None)
                    search_ptr = None
                    for q in all_paths:
                        if q.endswith('.kt') and f'/{pkg_path}/' in q:
                            search_ptr = q[: q.rfind('/') + 1]
                            break
                    hit = ''
                    if search_ptr:
                        hit = subprocess.run(['git', 'grep', '-l', '-E',
                                              r'(class|object|interface|typealias)[[:space:]]+' + re.escape(cls) + r'([^A-Za-z0-9_]|$)',
                                              ref, '--', search_ptr],
                                             cwd=ROOT, capture_output=True).stdout.decode().strip()
                    decl_cache[decl_key] = bool(hit)
                if decl_cache[decl_key]:
                    continue
                others = cls_pkgs.get(cls, set()) - {pkg_path}
                if others:
                    hint = sorted(others)[0].replace('/', '.')
                    problems.append((f, ln, 'WRONG_PACKAGE', f'import {fq}：{cls} 不在 {pkg}，真实位置 {hint}.{cls}'))
                continue
            problems.append((f, ln, 'NO_SUCH_PACKAGE', f'import {fq}：该包目录下没有任何 .kt（类与包都可能不存在）'))

    problems = problems[:a.max]
    if not problems:
        print(f'PRECHECK OK  files={len(files)} ref={ref}')
        return 0
    print(f'PRECHECK {len(problems)} 条  files={len(files)} ref={ref}')
    for f, ln, kind, msg in problems:
        print(f'{f}:{ln}: {kind} {msg}')
    return 1


if __name__ == '__main__':
    sys.exit(main())
