#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""locale 键集合漂移门禁（槽6 新增）。

为什么要有它：
    此前多语言漏译、en 孤儿键全靠人工波次清扫，多轮复发后才发现（差距清单四、六节）。
    本闸机械比对各 locale strings.xml 与默认表 values/strings.xml 的键集合，防止继续漂移。

口径：
    - 默认表：app/src/main/res/values/strings.xml。
    - 中文兜底 locale（values-zh / values-zh-rHK / values-zh-rTW）：缺键必须为 0，
      缺键按默认表简体兜底补登，不机翻。
    - 外文 locale（values-en / values-es-rES / values-ja-rJP / values-pt-rBR / values-vi）：
      允许缺译（不把中文塞进外文），缺键只计数告警。
    - 孤儿键（locale 有、默认表无）：先在代码与 XML 里查引用；
      未被任何引用的孤儿键判 FAIL（可安全删除）；仍被引用的孤儿键判 WARN 并列出，
      说明是默认表缺键，应回补默认表而不是删外文译文。

退出码：
    0 PASS   无失败项（允许 WARN）
    1 FAIL   有未引用孤儿键 / 中文 locale 缺键 / 重复键 / XML 非法
    3 ENV    默认表缺失或不可读

用法：
    python3 data_scripts/check-locale-keys.py
"""
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join('app', 'src', 'main', 'res')
DEFAULT = os.path.join(RES, 'values', 'strings.xml')

# 中文兜底：缺键必须清零；外文：缺译允许，仅计数
STRICT_ZH = ['values-zh', 'values-zh-rHK', 'values-zh-rTW']
PARTIAL_I18N = ['values-en', 'values-es-rES', 'values-ja-rJP', 'values-pt-rBR', 'values-vi']

RE_REF_R = re.compile(r'R\.(string|array|plurals)\.([A-Za-z0-9_]+)')
RE_REF_XML = re.compile(r'@(string|array|plurals)/([A-Za-z0-9_]+)')
RE_REF_ID = re.compile(r'getIdentifier\(\s*"([A-Za-z0-9_]+)"')


def parse_keys(xml_text):
    """返回 (键名集合, 重复键列表, XML 解析错误)。键不区分资源类型，按名比对。"""
    try:
        root = ET.fromstring(xml_text)
    except ET.ParseError as e:
        return set(), [], str(e)
    names = [el.attrib['name'] for el in root if 'name' in el.attrib]
    dup = sorted({n for n in names if names.count(n) > 1})
    return set(names), dup, None


def collect_references():
    """扫 app/src/main 收集被引用的资源名（R.string.x / @string/x / getIdentifier("x")）。"""
    refs = set()
    src = os.path.join(ROOT, 'app', 'src', 'main')
    if not os.path.isdir(src):
        return refs
    for dp, _, fns in os.walk(src):
        for fn in fns:
            if not fn.endswith(('.kt', '.java', '.xml')):
                continue
            p = os.path.join(dp, fn)
            try:
                text = open(p, encoding='utf-8').read()
            except OSError:
                continue
            for _, n in RE_REF_R.findall(text):
                refs.add(n)
            for _, n in RE_REF_XML.findall(text):
                refs.add(n)
            for n in RE_REF_ID.findall(text):
                refs.add(n)
    return refs


def read_rel(rel):
    return open(os.path.join(ROOT, rel), encoding='utf-8').read()


def main():
    default_path = os.path.join(ROOT, DEFAULT)
    if not os.path.isfile(default_path):
        print('ENV: 默认表不存在: %s' % DEFAULT)
        return 3
    try:
        default_text = read_rel(DEFAULT)
    except OSError as e:
        print('ENV: 默认表不可读: %s' % e)
        return 3

    default_keys, dup, err = parse_keys(default_text)
    if err:
        print('FAIL: 默认表 XML 非法: %s' % err)
        return 1
    if dup:
        print('FAIL: 默认表重复键: %s' % ', '.join(dup))
        return 1

    refs = collect_references()
    fails, warns = [], []
    locales = STRICT_ZH + PARTIAL_I18N
    print('默认表键数: %d；代码/XML 引用资源名: %d' % (len(default_keys), len(refs)))

    for loc in locales:
        rel = os.path.join(RES, loc, 'strings.xml')
        if not os.path.isfile(os.path.join(ROOT, rel)):
            fails.append('%s: 缺 strings.xml' % loc)
            continue
        try:
            text = read_rel(rel)
        except OSError as e:
            fails.append('%s: 不可读: %s' % (loc, e))
            continue
        keys, dup, err = parse_keys(text)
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
