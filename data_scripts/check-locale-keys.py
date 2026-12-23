#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""locale 键集合漂移门禁（槽11 升级：覆盖 arrays 与其他 values 文件）。

为什么要有它：
    多语言漏译、孤儿键全靠人工波次清扫，多轮复发后才发现。本闸机械比对
    各 locale 可翻译资源键与默认表的键集合，防止继续漂移。

口径（与槽11补齐脚本一致）：
    - 收集范围：values/<locale>/ 下所有 *.xml，而不只是 strings.xml；
      可翻译类型为 string / string-array / plurals；translatable="false" 不计。
    - 默认表：values/ 下全部可翻译键并集。
    - 中文兜底（values-zh / values-zh-rHK / values-zh-rTW）：缺键必须为 0。
    - 外文（values-en / values-es-rES / values-ja-rJP / values-pt-rBR / values-vi）：
      允许缺译（不把中文塞进外文），缺键只计数告警。
    - 孤儿键（locale 有、默认表无）：先在代码与 XML 查引用；未被引用判 FAIL，
      仍被引用判 WARN（属默认表缺键，应回补默认表而非删外文译文）。

退出码：
    0 PASS   无失败项（允许 WARN）
    1 FAIL   有未引用孤儿键 / 中文 locale 缺键 / 重复键 / XML 非法
    3 ENV    默认表缺失或不可读

用法：
    python3 data_scripts/check-locale-keys.py
"""
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join('app', 'src', 'main', 'res')
DEFAULT_DIR = os.path.join(RES, 'values')

# 中文兜底：缺键必须清零；外文：缺译允许，仅计数
STRICT_ZH = ['values-zh', 'values-zh-rHK', 'values-zh-rTW']
PARTIAL_I18N = ['values-en', 'values-es-rES', 'values-ja-rJP', 'values-pt-rBR', 'values-vi']

TRANSLATABLE = {'string', 'string-array', 'plurals'}
ELEM_RE = re.compile(
    r'<(string-array|plurals|string)\b[^>]*?\bname="([^"]+)"[^>]*?(?:/>|>.*?</\1>)', re.S)

RE_REF_R = re.compile(r'R\.(string|array|plurals)\.([A-Za-z0-9_]+)')
RE_REF_XML = re.compile(r'@(string|array|plurals)/([A-Za-z0-9_]+)')
RE_REF_ID = re.compile(r'getIdentifier\(\s*"([A-Za-z0-9_]+)"')


def parse_dir(loc_dir):
    """返回 (键名集合, 重复键列表, XML 错误)。收集该目录下全部 xml。"""
    names = []
    errors = []
    if not os.path.isdir(loc_dir):
        return set(), [], '目录不存在: %s' % loc_dir
    for fn in sorted(os.listdir(loc_dir)):
        if not fn.endswith('.xml'):
            continue
        path = os.path.join(loc_dir, fn)
        try:
            text = open(path, encoding='utf-8').read()
            ET.fromstring(text)
        except (OSError, ET.ParseError) as e:
            errors.append('%s: %s' % (fn, e))
            continue
        for m in ELEM_RE.finditer(text):
            if 'translatable="false"' in m.group(0):
                continue
            names.append(m.group(2))
    dup = sorted({n for n in names if names.count(n) > 1})
    return set(names), dup, '; '.join(errors)


def collect_references():
    """扫 app/src/main 收集被引用的资源名（R.string.x / @string/x / getIdentifier）。"""
    refs = set()
    src = os.path.join(ROOT, 'app', 'src', 'main')
    if not os.path.isdir(src):
        return refs
    for dp, _, fns in os.walk(src):
        for fn in fns:
            if not fn.endswith(('.kt', '.java', '.xml')):
                continue
            try:
                text = open(os.path.join(dp, fn), encoding='utf-8').read()
            except OSError:
                continue
            for _, n in RE_REF_R.findall(text):
                refs.add(n)
            for _, n in RE_REF_XML.findall(text):
                refs.add(n)
            for n in RE_REF_ID.findall(text):
                refs.add(n)
    return refs


def main():
    default_path = os.path.join(ROOT, DEFAULT_DIR)
    if not os.path.isdir(default_path):
        print('ENV: 默认表目录不存在: %s' % DEFAULT_DIR)
        return 3

    default_keys, dup, err = parse_dir(default_path)
    if err:
        print('FAIL: 默认表 XML 非法: %s' % err)
        return 1
    if dup:
        print('FAIL: 默认表重复键: %s' % ', '.join(dup))
        return 1

    refs = collect_references()
    fails, warns = [], []
    locales = STRICT_ZH + PARTIAL_I18N
    print('默认表可翻译键: %d；代码/XML 引用资源名: %d' % (len(default_keys), len(refs)))

    for loc in locales:
        loc_dir = os.path.join(RES, loc)
        keys, dup, err = parse_dir(loc_dir)
        if err:
            fails.append('%s: XML 非法: %s' % (loc, err))
            continue
        if dup:
            fails.append('%s: 重复键: %s' % (loc, ', '.join(dup)))

        missing = sorted(default_keys - keys)
        orphan = sorted(keys - default_keys)
        strict = loc in STRICT_ZH
        tag = '中文兜底' if strict else '外文'
        print('%s [%s] 键 %d；缺默认 %d；孤儿 %d' % (loc, tag, len(keys), len(missing), len(orphan)))

        if strict and missing:
            fails.append('%s: 中文兜底缺键 %d: %s' % (loc, len(missing), ', '.join(missing[:20])))
        if not strict and missing:
            warns.append('%s: 外文允许缺译 %d 键（未塞入中文）' % (loc, len(missing)))

        for n in orphan:
            if n in refs:
                warns.append('%s: 孤儿键 %s 仍被代码/XML 引用，保留译文，应回补默认表' % (loc, n))
            else:
                fails.append('%s: 未引用孤儿键 %s（可安全删除）' % (loc, n))

    for w in warns:
        print('WARN: ' + w)
    if fails:
        print('FAIL:')
        for f in fails[:200]:
            print('  - ' + f)
        return 1
    print('PASS: locale 键集合无失败项。')
    return 0


if __name__ == '__main__':
    sys.exit(main())
