#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""单一正文源 → 多处副本：同步照录段并逐条机械校验同源（通用版）。

机制（从既有项目抽取，与业务无关）：
  - 正文件是唯一事实源；各副本文件中的照录段由本脚本生成，手改无效。
  - ``--check``：逐条比对「条号集合 + 归一化哈希」，任一副本缺条 / 多条 / 不同序 /
    正文不同源即 FAIL。
  - ``--write``：按正文件重新生成所有副本照录段（幂等）。
  - ``--selftest``：临时目录跑正样本，并含「篡改副本必红」「删条必红」两条负样本。

归一化只去 Markdown 标记与全部空白，不动任何字句——保证照录是逐字的。

退出码（四态口径）：
  0 PASS  正文件与所有副本逐条同源；
  1 FAIL  条号集合不一致、某条正文不同源，或副本段标记缺失；
  2 EMPTY 正文件解析不到任何条目（合法空集，不算通过）；
  3 ENV   配置缺失 / 不可读、正文件不存在等环境错误。

用法：
  python3 scripts/sync-rules.py --check [--config config.json]
  python3 scripts/sync-rules.py --write [--config config.json]
  python3 scripts/sync-rules.py --selftest
"""
import argparse
import hashlib
import json
import re
import shutil
import sys
import tempfile
import pathlib

DEFAULT_ENTRY_RE = (
    r'^(?:[-*]\s+)?(?:\*\*|###\s+|####\s+)?'
    r'([A-Za-z][A-Za-z0-9-]*\d[A-Za-z0-9-]*)(?:\*\*)?\s'
)
DEFAULT_MARKERS = {
    'begin': '<!-- RULES-BEGIN 本段由 scripts/sync-rules.py 生成，手改无效 -->',
    'end': '<!-- RULES-END -->',
}
COPY_HEADING_RE = re.compile(r'^####\s+([^\s（(]+)(?:[（(][^)）]*[)）])?\s*$')


# ---------- 配置与路径 ----------

def kit_root() -> pathlib.Path:
    return pathlib.Path(__file__).resolve().parent.parent


def load_config(config_path: str | None):
    """读配置；返回 (cfg_dict, root_path)。配置缺失 / JSON 非法时抛 EnvironmentError。"""
    root = kit_root()
    path = pathlib.Path(config_path) if config_path else root / 'config.json'
    if not path.is_file():
        raise EnvironmentError('配置文件不存在：%s' % path)
    try:
        cfg = json.loads(path.read_text(encoding='utf-8'))
    except json.JSONDecodeError as exc:
        raise EnvironmentError('配置 JSON 非法：%s（%s）' % (path, exc))
    if not isinstance(cfg, dict):
        raise EnvironmentError('配置顶层必须是对象：%s' % path)
    return cfg, path.parent.resolve()


def resolve(root: pathlib.Path, rel: str) -> pathlib.Path:
    p = pathlib.Path(rel)
    return p if p.is_absolute() else root / p


def markers_of(cfg: dict) -> dict:
    m = cfg.get('markers') or {}
    return {
        'begin': m.get('begin') or DEFAULT_MARKERS['begin'],
        'end': m.get('end') or DEFAULT_MARKERS['end'],
    }


# ---------- 归一化与哈希 ----------

def normalize(text: str) -> str:
    """归一化：只去 Markdown 标记与全部空白，字句不动。"""
    t = re.sub(r'[#*>`|]', '', text)
    return re.sub(r'\s+', '', t)


def digest(block: str) -> str:
    return hashlib.sha256(normalize(block).encode('utf-8')).hexdigest()[:12]


# ---------- 正文件解析 ----------

def parse_source(cfg: dict, root: pathlib.Path) -> list[dict]:
    """解析正文件条目。返回 [{code, line_no, title, body}]。

    条目识别：行首匹配条号正则（默认形态如 R1、Q-01、A12）；条目正文延伸到下一条目
    或下一个二级标题 ``## `` 为止；子标题行（以 # 开头）不计入正文。
    """
    src = resolve(root, cfg['source'])
    if not src.is_file():
        raise EnvironmentError('正文件不存在：%s' % src)
    lines = src.read_text(encoding='utf-8').splitlines()
    pat = re.compile(cfg.get('entry_code_regex') or DEFAULT_ENTRY_RE)

    starts: list[tuple[str, int]] = []
    for i, line in enumerate(lines):
        m = pat.match(line)
        if m:
            starts.append((m.group(1), i))

    items: list[dict] = []
    for idx, (code, i) in enumerate(starts):
        end = starts[idx + 1][1] if idx + 1 < len(starts) else len(lines)
        for j in range(i + 1, end):
            if lines[j].startswith('## '):
                end = j
                break
        body = '\n'.join(l for l in lines[i:end] if not l.startswith('#'))
        items.append({'code': code, 'line_no': i + 1,
                      'title': lines[i].strip(), 'body': body.rstrip()})
    return items


# ---------- 副本段生成与解析 ----------

def render(items: list[dict], copy_cfg: dict, source_rel: str) -> str:
    markers = markers_of(copy_cfg) if 'markers' in copy_cfg else DEFAULT_MARKERS
    label = copy_cfg.get('label') or copy_cfg.get('path', '副本')
    out = [
        markers['begin'],
        '## %s · 规则照录段（共 %d 条）' % (label, len(items)),
        '',
        '> 唯一权威仍是 `%s`；本段是**逐条照录**，由 `scripts/sync-rules.py` 生成，手改无效。' % source_rel,
        '> 机检：条号集合与归一化哈希逐条比对，本段与正文件 / 另一份副本任一处不同即 FAIL。',
        '',
    ]
    for it in items:
        out += ['#### %s（%s:%d）' % (it['code'], source_rel, it['line_no']),
                '', it['body'], '']
    out.append(markers['end'])
    return '\n'.join(out)


def replace_block(path: pathlib.Path, new_block: str, markers: dict) -> str:
    if path.is_file():
        text = path.read_text(encoding='utf-8')
    else:
        text = ''
    if markers['begin'] in text and markers['end'] in text:
        head = text[:text.index(markers['begin'])]
        tail = text[text.index(markers['end']) + len(markers['end']):]
        path.write_text(head.rstrip('\n') + '\n\n' + new_block + '\n' + tail,
                        encoding='utf-8')
        return 'replaced'
    path.write_text(text.rstrip('\n') + '\n\n' + new_block + '\n', encoding='utf-8')
    return 'appended'


def extract_block(path: pathlib.Path, markers: dict) -> str | None:
    if not path.is_file():
        return None
    text = path.read_text(encoding='utf-8')
    if markers['begin'] not in text or markers['end'] not in text:
        return None
    return text[text.index(markers['begin']) + len(markers['begin']):
                text.index(markers['end'])].strip('\n')


def parse_copy(path: pathlib.Path, markers: dict) -> list[tuple[str, str]] | None:
    block = extract_block(path, markers)
    if block is None:
        return None
    items: list[tuple[str, str]] = []
    cur: str | None = None
    buf: list[str] = []
    for line in block.splitlines():
        m = COPY_HEADING_RE.match(line.strip())
        if m:
            if cur is not None:
                items.append((cur, '\n'.join(buf).strip()))
            cur, buf = m.group(1), []
            continue
        if cur is not None:
            if line.startswith('#'):
                continue
            buf.append(line)
    if cur is not None:
        items.append((cur, '\n'.join(buf).strip()))
    return items


# ---------- 校验 / 写入 ----------

def check(cfg: dict, root: pathlib.Path, verbose: bool = True) -> list[str]:
    items = parse_source(cfg, root)
    markers = markers_of(cfg)
    problems: list[str] = []
    if not items:
        return ['正文件解析不到任何条目']

    want = [it['code'] for it in items]
    src = {it['code']: it['body'] for it in items}
    source_rel = str(resolve(root, cfg['source']).relative_to(root)) \
        if resolve(root, cfg['source']).is_relative_to(root) else cfg['source']

    for copy_cfg in cfg.get('copies', []):
        path = resolve(root, copy_cfg['path'])
        label = copy_cfg.get('label') or copy_cfg['path']
        copy = parse_copy(path, markers)
        if copy is None:
            problems.append('%s 缺照录段标记（未同步）：%s' % (label, path))
            continue
        got = [c for c, _ in copy]
        if want != got:
            miss = [c for c in want if c not in got]
            extra = [c for c in got if c not in want]
            order = '同序' if got == want else '不同序'
            problems.append('%s 条号集合不一致：缺 %s／多 %s／%s'
                            % (label, miss or '无', extra or '无', order))
        for code, body in copy:
            if code in src and digest(src[code]) != digest(body):
                problems.append('%s 条 %s 正文与正文件不同源' % (label, code))

    if verbose:
        if problems:
            print('SYNC-RULES: FAIL（%d 项）' % len(problems))
            for p in problems[:20]:
                print('  - ' + p)
        else:
            print('SYNC-RULES: PASS（%d 条：%d 处副本均逐条同源于 %s）'
                  % (len(items), len(cfg.get('copies', [])), source_rel))
    return problems


def write(cfg: dict, root: pathlib.Path) -> None:
    items = parse_source(cfg, root)
    source_rel = str(resolve(root, cfg['source']).relative_to(root)) \
        if resolve(root, cfg['source']).is_relative_to(root) else cfg['source']
    for copy_cfg in cfg.get('copies', []):
        status = replace_block(resolve(root, copy_cfg['path']),
                               render(items, copy_cfg, source_rel),
                               markers_of(cfg))
        print('写入 %d 条 → %s（%s）' % (len(items), copy_cfg['path'], status))


# ---------- 自测 ----------

def _selftest_cfg(tmp: pathlib.Path) -> dict:
    (tmp / 'source.md').write_text(
        '# 示例正文\n\n## 边界\n\n'
        '- **R1** 正文只写在唯一事实源文件里。\n'
        '  为什么：第二处会漂移。\n'
        '  适用条件：新增规则先写本文件。\n\n'
        '- **R2** 副本段由脚本生成，手改无效。\n'
        '  为什么：手改副本不会回写正文。\n\n'
        '- **Q-01** 条号允许连字符与数字组合。\n'
        '  为什么：编号习惯不能写死。\n',
        encoding='utf-8')
    (tmp / 'copy-a.md').write_text('# 副本 A\n', encoding='utf-8')
    (tmp / 'copy-b.md').write_text('# 副本 B\n', encoding='utf-8')
    return {
        'source': 'source.md',
        'copies': [
            {'path': 'copy-a.md', 'label': '规则侧副本'},
            {'path': 'copy-b.md', 'label': '执行侧副本'},
        ],
        'markers': DEFAULT_MARKERS,
    }


def selftest() -> int:
    tmp = pathlib.Path(tempfile.mkdtemp(prefix='sync-rules-selftest-'))
    ok_all = True
    try:
        cfg = _selftest_cfg(tmp)
        write(cfg, tmp)
        if check(cfg, tmp, verbose=False):
            ok_all = False
            print('  SELFTEST FAIL 起点三处应一致')
        else:
            print('[selftest] 正样本：正文件与两处副本一致，PASS 通路 OK')

        # 负样本一：篡改副本 A 正文 → 必须判红。
        a = tmp / 'copy-a.md'
        t = a.read_text(encoding='utf-8')
        a.write_text(t.replace('第二处会漂移', '第二处已改乱', 1), encoding='utf-8')
        if check(cfg, tmp, verbose=False):
            print('[selftest] 负样本一（篡改副本正文）被判 FAIL 通路 OK')
        else:
            ok_all = False
            print('  SELFTEST FAIL 篡改副本后仍 PASS，机检无效')

        # 复原后再打负样本二：副本 B 删一条标题 → 必须判红。
        write(cfg, tmp)
        b = tmp / 'copy-b.md'
        t2 = b.read_text(encoding='utf-8')
        b.write_text(re.sub(r'^#### R2（[^\n]*\n', '', t2, count=1, flags=re.M),
                     encoding='utf-8')
        if check(cfg, tmp, verbose=False):
            print('[selftest] 负样本二（副本删条）被判 FAIL 通路 OK')
        else:
            ok_all = False
            print('  SELFTEST FAIL 副本删条后仍 PASS')

        write(cfg, tmp)
        if check(cfg, tmp, verbose=False):
            ok_all = False
            print('  SELFTEST FAIL 复原后应再次一致')
        else:
            print('[selftest] 复原后三处再次一致，PASS 通路 OK')
    finally:
        shutil.rmtree(tmp, ignore_errors=True)

    print('[selftest] 临时夹具已自删，双向自测' + ('通过。' if ok_all else '存在失败项。'))
    return 0 if ok_all else 1


# ---------- 入口 ----------

def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description='单一正文源同步与逐条同源校验（通用版）')
    ap.add_argument('--write', action='store_true', help='按正文件重写所有副本照录段（幂等）')
    ap.add_argument('--check', action='store_true', help='逐条比对条号集合与归一化哈希')
    ap.add_argument('--selftest', action='store_true', help='跑内置正/负样本自测')
    ap.add_argument('--config', help='配置文件路径（默认 kit 根下 config.json）')
    a = ap.parse_args(argv)

    if a.selftest:
        return selftest()

    try:
        cfg, root = load_config(a.config)
    except EnvironmentError as exc:
        print('SYNC-RULES: ENV —— %s' % exc)
        return 3

    if a.write:
        try:
            write(cfg, root)
            problems = check(cfg, root)
        except EnvironmentError as exc:
            print('SYNC-RULES: ENV —— %s' % exc)
            return 3
        return 2 if any('解析不到任何条目' in p for p in problems) else (1 if problems else 0)

    try:
        problems = check(cfg, root)
    except EnvironmentError as exc:
        print('SYNC-RULES: ENV —— %s' % exc)
        return 3

    if problems:
        if any('解析不到任何条目' in p for p in problems):
            return 2
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
