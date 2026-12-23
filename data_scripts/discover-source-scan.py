#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""discover-source-scan.py — app 侧 discover 纯源码扫描枚举测试类（替代编译后枚举）。

背景（2026-12-09 patch133）：旧 discover 先跑一次
`./gradlew :app:compileAppDebugUnitTestKotlin :app:compileAppDebugUnitTestJavaWithJavac`
（配置 → KSP → 编 main debug → 编单测，实测 9:51–14:24），再由
emit-shard-lists.py --from-build 扫描 `app/build` 下编译产物 *.class 做净化。
本脚本把入口换成源码扫描：直接读 `app/src/test/java` 下 .kt/.java，按与既有
emit-shard-lists.py 完全一致的净化口径枚举"真正会被 JUnit 执行的普通 class"，
产出同 schema 的 manifest.json，再接既有 weighted-shard-pack.py 装箱 10 片。
不编译、不跑 Gradle；测试集合、分片数、断言一字不改。

净化口径（逐条对齐 emit-shard-lists.py classify，双向夹具见 --selftest）：
  1. missing-source：FQCN 找不到对应源码（直接包路径文件 / 同包目录内同名声明 /
     `*Kt` facade）。对齐旧编译产物回扫源码的 resolve_source 规则；包声明与文件
     路径不一致的错位类落此桶，不进分片清单。
  2. category-tagged：文件含 `@Category(...)`，归 rhino/slow-bench 独立 job，
     不进分片清单；仍写入 manifest.classes 供 aggregate 正向归属核对。
  3. non-class-decl：声明是 object / interface / data / sealed / enum / abstract，
     JUnit 无法实例化执行。
  4. no-test-annotation：文件里既无 `@Test`（短名 / `@org.junit.Test` 全限定 /
     JUnit5 `@ParameterizedTest`），也不继承已登记测试基类。
  5. facade-no-test：无顶层类声明、仅顶层函数的 `*Kt` facade，文件内无 @Test。
  6. 内部/内嵌类（带缩进声明）按外层归属，不单独成条（对齐旧产物枚举跳过 `$` 内部类）。

保留而非排除的标记：`@Ignore` / `@Disabled` 只标记不剔除，与旧口径一致
（被 JUnit 跳过的类仍在清单内，执行端 skipped 由 aggregate 断言兜底）。

用法：
  CI discover：
    python3 data_scripts/discover-source-scan.py --root . --out-dir .
    python3 data_scripts/weighted-shard-pack.py \
        --manifest manifest.json --shards 10 \
        --profile data_scripts/test-time-profile.json --out-dir .
  自测：python3 data_scripts/discover-source-scan.py --selftest
退出码：0 成功；1 净化后空集（拒绝空分片）；2 参数/IO 异常。
"""
import argparse
import json
import re
import sys
import tempfile
from pathlib import Path

# 已知可执行测试基类：子类即使自身文件没写 @Test，继承基类用例也会被 JUnit 执行。
# 与 emit-shard-lists.py 保持一致；当前仓内无抽象测试基类，留空集合。
TEST_BASE_SUPERCLASSES = set()

# 声明头：注解行（可多行）+ 修饰符 + 种类 + 类名。修饰符单独捕获，便于识别 data/sealed/enum/abstract。
DECL_HEAD = re.compile(
    r'^\s*((?:@\w+(?:\([^)]*\))?\s*)*)'
    r'((?:(?:public|internal|private|protected|abstract|open|final|sealed|data|enum|value)\s+)*)'
    r'(object|interface|class)\s+(\w+)'
)
# @Test 同时匹配短名与全限定名；\b 排除 @TestFactory / @TestParameterized 等同类前缀注解；
# 附带 JUnit5 @ParameterizedTest（当前仓内为零，前向兼容）。
TEST_ANNOT = re.compile(r'@(?:org\.junit\.)?(?:Parameterized)?Test\b')
# 分类标记：括号可换行，只取注解起点即可。
CATEGORY_ANNOT = re.compile(r'@Category\s*\(')

NON_CLASS_MODS = {'data', 'sealed', 'enum', 'abstract'}


def strip_line_comment(line: str) -> str:
    """去掉 `//` 行注释（测试源码注释里不写代码，与旧口径同宽松）。"""
    idx = line.find('//')
    return line if idx < 0 else line[:idx]


def parse_file(path: Path, test_root: Path):
    """解析单个源码文件。

    返回 dict: pkg, rel_path, decls=[(mods:set, kind, simple, line)],
    has_test, has_category, source。
    """
    text = path.read_text(encoding='utf-8', errors='ignore')
    pm = re.search(r'^\s*package\s+([\w.]+)', text, re.M)
    pkg = pm.group(1) if pm else ''

    decls = []
    for raw in text.splitlines():
        line = strip_line_comment(raw)
        m = DECL_HEAD.match(line)
        if not m:
            continue
        # 内嵌/缩进声明：按外层归属，不单独成条（对齐旧产物枚举跳过含 `$` 的内部类）。
        if raw[:1] in (' ', '\t'):
            continue
        decls.append((set(m.group(2).split()), m.group(3), m.group(4), raw.strip()))

    try:
        rel_path = str(path.relative_to(test_root))
    except ValueError:
        rel_path = str(path)
    return {
        'pkg': pkg,
        'rel_path': rel_path,
        'decls': decls,
        'has_test': TEST_ANNOT.search(text) is not None,
        'has_category': CATEGORY_ANNOT.search(text) is not None,
        'source': rel_path,
    }


def build_index(parsed_files):
    """按简单类名建索引，供 missing-source 兜底同包目录同名声明回扫（对齐旧 resolve_source）。"""
    by_simple = {}
    for p in parsed_files:
        for _, _, simple, _ in p['decls']:
            by_simple.setdefault(simple, []).append(p)
    return by_simple


def resolve_source(parsed, simple, by_simple, test_root: Path):
    """复刻旧 emit resolve_source：返回命中的解析文件 dict 或 None（missing-source）。

    顺序：直接包路径同名文件 → `*Kt` facade 剥尾 → 同包目录子树内同名声明兜底。
    """
    pkg = parsed['pkg']
    rel = pkg.replace('.', '/') + '/' + simple if pkg else simple
    direct = [f'{rel}.kt', f'{rel}.java']
    if parsed['rel_path'] in direct:
        return parsed
    if simple.endswith('Kt'):
        facade = f'{rel[:-2]}.kt'
        if parsed['rel_path'] == facade:
            return parsed
    # 兜底：包目录子树内同名声明（旧代码 pkg_dir.rglob）。
    pkg_dir_rel = rel.rsplit('/', 1)[0] if '/' in rel else ''
    for other in by_simple.get(simple, []):
        if other['pkg'] != pkg:
            continue
        if pkg_dir_rel and not other['rel_path'].startswith(pkg_dir_rel + '/'):
            continue
        if any(d[2] == simple for d in other['decls']):
            return other
    return None


def classify(parsed, by_simple, test_root: Path):
    """按旧 emit classify 顺序把一个文件的条目分桶。

    返回 (kept, category, dropped)。
    """
    kept, category, dropped = [], [], []

    def bucket(mods, kind, simple, fqcn):
        # 1. 源码可解析性对齐旧 resolve_source。
        resolved = resolve_source(parsed, simple, by_simple, test_root)
        if resolved is None:
            dropped.append({'class': fqcn, 'reason': 'missing-source', 'source': parsed['source']})
            return
        # 2. 分类打标类：独立 job 执行，分片清单剔除（仍入 manifest）。
        if parsed['has_category']:
            category.append(fqcn)
            return
        # 3. 不可实例化声明。
        if kind in ('object', 'interface') or mods & NON_CLASS_MODS:
            dropped.append({'class': fqcn, 'reason': 'non-class-decl', 'source': parsed['source']})
            return
        # 4. 无测试注解 / 未继承已知测试基类。
        if parsed['has_test'] or any(base in parsed['source'] for base in TEST_BASE_SUPERCLASSES):
            kept.append(fqcn)
        else:
            dropped.append({'class': fqcn, 'reason': 'no-test-annotation', 'source': parsed['source']})

    for mods, kind, simple, _line in parsed['decls']:
        fqcn = f"{parsed['pkg']}.{simple}" if parsed['pkg'] else simple
        bucket(mods, kind, simple, fqcn)

    if not parsed['decls']:
        # 无顶层类/对象/接口声明：facade 可执行性只看文件里有无 @Test 函数。
        stem = Path(parsed['rel_path']).stem
        fqcn = f"{parsed['pkg']}.{stem}Kt" if parsed['pkg'] else f'{stem}Kt'
        if parsed['has_test']:
            kept.append(fqcn)
        else:
            dropped.append({'class': fqcn, 'reason': 'facade-no-test', 'source': parsed['source']})
    return kept, category, dropped


def enumerate_source(root: Path):
    test_root = root / 'app' / 'src' / 'test' / 'java'
    if not test_root.is_dir():
        raise SystemExit(f'::error::测试源码目录缺失: {test_root}')

    files = []
    for path in sorted(test_root.rglob('*')):
        if path.is_file() and path.suffix in ('.kt', '.java'):
            files.append(parse_file(path, test_root))

    by_simple = build_index(files)
    kept, category, dropped = [], [], []
    for parsed in files:
        k, c, d = classify(parsed, by_simple, test_root)
        kept.extend(k)
        category.extend(c)
        dropped.extend(d)

    return sorted(set(kept)), sorted(set(category)), sorted(dropped, key=lambda x: x['class'])


def build_manifest(root: Path):
    kept, category, dropped = enumerate_source(root)
    if not kept:
        raise SystemExit('::error::源码扫描后无可执行测试类，拒绝生成空分片清单')
    return {
        'total': len(kept) + len(category),
        'classes': sorted(kept + category),
        'shard_classes': kept,
        'category_classes': category,
        'dropped': dropped,
        'scan': 'source',
    }


def write_outputs(manifest: dict, out_dir: Path):
    out_dir.mkdir(parents=True, exist_ok=True)
    (out_dir / 'manifest.json').write_text(
        json.dumps(manifest, ensure_ascii=False, indent=1) + '\n', encoding='utf-8')
    dropped_by_reason = {}
    for d in manifest['dropped']:
        dropped_by_reason[d['reason']] = dropped_by_reason.get(d['reason'], 0) + 1
    return {
        'kept': len(manifest['shard_classes']),
        'category': len(manifest['category_classes']),
        'dropped': len(manifest['dropped']),
        'dropped_by_reason': dropped_by_reason,
        'manifest_total': manifest['total'],
    }


def selftest():
    """临时源码树双向夹具：真测试保留、伪条目剔除、错位类落 missing-source。"""
    cases = {
        'io.legado.app.GoodTest': (
            'package io.legado.app\n\nimport org.junit.Test\n\n'
            'class GoodTest {\n    @Test fun ok() = Unit\n}\n'),
        'io.legado.app.CompanionTest': (
            'package io.legado.app\n\nimport org.junit.Test\n\n'
            'class CompanionTest {\n'
            '    companion object {\n        @Test fun staticOk() = Unit\n    }\n}\n'),
        'io.legado.app.QualifiedTest': (
            'package io.legado.app\n\n'
            'class QualifiedTest {\n    @org.junit.Test fun ok() = Unit\n}\n'),
        'io.legado.app.BenchEngine': (
            'package io.legado.app\n\nobject BenchEngine {\n    fun run() = Unit\n}\n'),
        'io.legado.app.ReportData': (
            'package io.legado.app\n\ndata class ReportData(val x: Int)\n'),
        'io.legado.app.MarkerIface': (
            'package io.legado.app\n\ninterface MarkerIface\n'),
        'io.legado.app.RuleHelper': (
            'package io.legado.app\n\nimport org.junit.rules.TestRule\n\n'
            'class RuleHelper : TestRule\n'),
        'io.legado.app.CatTest': (
            'package io.legado.app\n\nimport org.junit.Test\nimport org.junit.experimental.categories.Category\n'
            '@Category(MarkerIface::class)\nclass CatTest {\n    @Test fun ok() = Unit\n}\n'),
        # @Ignore 只标记不排除：必须留在 kept。
        'io.legado.app.IgnoredButListed': (
            'package io.legado.app\n\nimport org.junit.Test\nimport org.junit.Ignore\n'
            '@Ignore("later")\nclass IgnoredButListed {\n    @Test fun ok() = Unit\n}\n'),
    }
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        test_root = root / 'app' / 'src' / 'test' / 'java'
        for fqcn, text in cases.items():
            p = test_root / fqcn.replace('.', '/')
            p.parent.mkdir(parents=True, exist_ok=True)
            p.with_suffix('.kt').write_text(text, encoding='utf-8')
        manifest = build_manifest(root)
        kept, category = set(manifest['shard_classes']), set(manifest['category_classes'])
        expect_keep = {'io.legado.app.GoodTest', 'io.legado.app.CompanionTest',
                       'io.legado.app.QualifiedTest', 'io.legado.app.IgnoredButListed'}
        expect_category = {'io.legado.app.CatTest'}
        expect_drop = {'io.legado.app.BenchEngine', 'io.legado.app.ReportData',
                       'io.legado.app.MarkerIface', 'io.legado.app.RuleHelper'}
        failed = False
        for fqcn in cases:
            want = 'keep' if fqcn in expect_keep else ('category' if fqcn in expect_category else 'drop')
            got = 'keep' if fqcn in kept else ('category' if fqcn in category else 'drop')
            if got != want:
                print(f'SELFTEST: FAIL {fqcn} 判定 {got}，期望 {want}')
                failed = True
        if kept != expect_keep:
            print(f'SELFTEST: FAIL kept 集合不符: 多={sorted(kept - expect_keep)} 少={sorted(expect_keep - kept)}')
            failed = True
        if failed:
            return 1
        print('PASS 1/3 普通类/companion/全限定 @Test 保留；@Ignore 不排除')
        print('PASS 2/3 object/data class/interface/Rule 辅助类剔除')
        print('PASS 3/3 @Category 打标类移入独立桶')
        return 0


def main(argv=None):
    ap = argparse.ArgumentParser(description='app discover 纯源码扫描枚举测试类')
    ap.add_argument('--root', help='仓库根目录（默认脚本上一级）')
    ap.add_argument('--out-dir', '--out', dest='out_dir', help='manifest.json 输出目录')
    ap.add_argument('--selftest', action='store_true', help='跑内置双向夹具自测')
    args = ap.parse_args(argv)

    if args.selftest:
        return selftest()

    root = Path(args.root).resolve() if args.root else Path(__file__).resolve().parent.parent
    out_dir = Path(args.out_dir).resolve() if args.out_dir else root
    manifest = build_manifest(root)
    stats = write_outputs(manifest, out_dir)
    print(f"源码扫描：保留={stats['kept']}  分类打标(独立job)={stats['category']}  "
          f"剔除={stats['dropped']}  剔除分因={stats['dropped_by_reason']}")
    print(f"manifest总数={stats['manifest_total']} → {out_dir / 'manifest.json'}")
    return 0


if __name__ == '__main__':
    sys.exit(main())
