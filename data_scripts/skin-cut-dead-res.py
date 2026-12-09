#!/usr/bin/env python3
"""死资源清理：找出 app/src/main/res 下无人引用的皮肤类资源并删除。

判据（fail-closed，宁留不误删）：
- 只处理 drawable*/anim*/color/mipmap*/layout*/xml/ 这些“文件即资源”的目录；
  values*/ 里的 <color>/<style> 条目涉及同文件多处引用，不在此脚本范围（另行人工）。
- 引用面 = app/src/main 下 *.xml / *.kt / *.java / AndroidManifest.xml 的全文；
  @drawable/x、@anim/x、@color/x、@layout/x、R.drawable.x、R.anim.x、R.color.x、
  R.layout.x 任一出现即算被引用。
- 同类型不同限定目录（drawable-hdpi 之类）同名视为同一资源：任一同名被引用则整组保留。
- 定义文件自身不计引用。
- 白名单：启动图标、adaptive-icon 引用的前景/背景、以及 android: 系统镜像名（不在 res 内，天然不匹配）。

用法：
  python3 data_scripts/skin-cut-dead-res.py           # 只报表
  python3 data_scripts/skin-cut-dead-res.py --apply   # 报表并删除
末行输出 DEAD-RES: <n> 个死资源（<size> 字节）；--apply 时再输出 DEAD-RES-DELETED: <n>
"""
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, 'app/src/main/res')
SRC = os.path.join(ROOT, 'app/src/main')

FILE_RES_DIRS = ('drawable', 'anim', 'color', 'mipmap', 'layout', 'xml', 'menu', 'navigation',
                 'font', 'raw', 'interpolator', 'transition')
TYPE_OF_DIR = {'anim': 'anim', 'color': 'color', 'layout': 'layout', 'menu': 'menu',
               'navigation': 'navigation', 'font': 'font', 'raw': 'raw',
               'interpolator': 'anim', 'transition': 'anim', 'xml': 'xml', 'mipmap': 'mipmap'}
KEEP_PREFIXES = ('ic_launcher', 'ic_launcher_round', 'ic_launcher_foreground', 'ic_launcher_background')


def res_type_of_dir(dirname):
    base = dirname.split('-')[0]
    if base.startswith('drawable'):
        return 'drawable'
    if base.startswith('mipmap'):
        return 'mipmap'
    return TYPE_OF_DIR.get(base)


def collect():
    groups = {}
    for dirname in sorted(os.listdir(RES)):
        d = os.path.join(RES, dirname)
        if not os.path.isdir(d) or not dirname.startswith(FILE_RES_DIRS):
            continue
        rtype = res_type_of_dir(dirname)
        if not rtype:
            continue
        for fn in sorted(os.listdir(d)):
            p = os.path.join(d, fn)
            if not os.path.isfile(p):
                continue
            name = fn.split('.')[0]
            groups.setdefault((rtype, name), []).append(p)
    return groups


def source_texts():
    texts = []
    for base, _, files in os.walk(SRC):
        for fn in files:
            if fn.endswith(('.xml', '.kt', '.java')):
                p = os.path.join(base, fn)
                try:
                    texts.append((p, open(p, encoding='utf-8', errors='ignore').read()))
                except OSError:
                    pass
    return texts


def binding_names(name):
    """ViewBinding 会把 layout 名转成 PascalCase + Binding（dialog_edit_text → DialogEditTextBinding）。
    这类引用不出现 R.layout.*，只出现在代码里的 *Binding 类名上；
    2026-12-09 首轮清理正是漏了它，删掉 dialog_edit_text.xml 后 app 六个分片全红
    （Unresolved reference 'DialogEditTextBinding'）。故对 layout 额外比对绑定类名。"""
    parts = [p for p in re.split(r'[^0-9A-Za-z]+', name) if p]
    pascal = ''.join(p[:1].upper() + p[1:] for p in parts)
    return (pascal + 'Binding',)


def referenced(rtype, name, texts, define_paths):
    pats = [
        re.compile(r'@%s/%s\b' % (rtype, re.escape(name))),
        re.compile(r'R\.%s\.%s\b' % (rtype, re.escape(name))),
        re.compile(r'@\+%s/%s\b' % (rtype, re.escape(name))),
    ]
    if rtype == 'layout':
        pats += [re.compile(r'\b%s\b' % re.escape(b)) for b in binding_names(name)]
    for p, txt in texts:
        if p in define_paths:
            continue
        if any(pt.search(txt) for pt in pats):
            return True
    return False


def main():
    apply = '--apply' in sys.argv
    groups = collect()
    texts = source_texts()
    dead = []
    for (rtype, name), paths in sorted(groups.items()):
        if name in KEEP_PREFIXES or name.startswith('ic_launcher'):
            continue
        if not referenced(rtype, name, texts, set(paths)):
            dead.append((rtype, name, paths))
    total = 0
    rows = []
    for rtype, name, paths in dead:
        for p in paths:
            try:
                total += os.path.getsize(p)
            except OSError:
                pass
            rows.append((rtype, name, os.path.relpath(p, ROOT)))
    out = os.path.join(ROOT, 'docs/skin-cut-dead-res.tsv')
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, 'w', encoding='utf-8') as fh:
        fh.write('type\tname\tpath\n')
        for r in rows:
            fh.write('\t'.join(r) + '\n')
    if apply:
        for _, _, rel in rows:
            p = os.path.join(ROOT, rel)
            try:
                os.remove(p)
            except OSError as e:
                print('删除失败 %s: %s' % (rel, e))
    print('清单：%s（%d 个文件，%d 组资源）' % (os.path.relpath(out, ROOT), len(rows), len(dead)))
    print('DEAD-RES: %d 个死资源（%d 字节）' % (len(rows), total))
    if apply:
        print('DEAD-RES-DELETED: %d' % len(rows))


if __name__ == '__main__':
    main()
