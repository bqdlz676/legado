#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""门禁分级表校验：渠道注册 + 补偿规则（通用版）。

校验什么：
  - 顶层 ``compensation_channels`` 必须是非空字典；每个渠道登记
    ``description`` / ``evidence`` / ``command``；证据若是仓内路径必须真实存在。
  - ``gates`` 每条定级 ``blocking`` 或 ``audit``：
    * ``blocking``：补偿必须为 ``null``（阻断项不允许降级补偿）；
    * ``audit``：补偿必须是对象 ``{channels, note}``，channels 非空且键全部在册，
      note 非空；
    * 未知 level 判红。

退出码（四态口径）：
  0 PASS   分级表合规；
  1 FAIL   存在上述任一违规；
  2 EMPTY  分级表 gates 为空（合法空集，不算通过）；
  3 ENV    分级表文件缺失 / JSON 非法 / 顶层结构错误等环境问题。

用法：
  python3 scripts/check-levels.py [--config gates.json]
  python3 scripts/check-levels.py --selftest
"""
import argparse
import json
import sys
import tempfile
from pathlib import Path

DEFAULT_PREFIXES = ['scripts/', 'docs/', 'app/', 'src/', '.github/', 'demo/']


def kit_root() -> Path:
    return Path(__file__).resolve().parent.parent


def looks_like_path(ev: str, prefixes: list[str]) -> bool:
    return '/' in ev or any(ev.startswith(p) for p in prefixes)


def validate(doc: dict, root: Path) -> list[str]:
    """返回错误串列表；空列表即通过。"""
    errors: list[str] = []
    prefixes = doc.get('evidence_path_prefixes') or DEFAULT_PREFIXES

    channels = doc.get('compensation_channels')
    if not isinstance(channels, dict) or not channels:
        errors.append('顶层缺 compensation_channels 字典（仓内真实渠道清单）')
        return errors

    for cid, ch in channels.items():
        if not isinstance(ch, dict):
            errors.append('渠道 %s 不是对象' % cid)
            continue
        for field in ('description', 'evidence', 'command'):
            if not ch.get(field):
                errors.append('渠道 %s 缺 %s' % (cid, field))
        for ev in ch.get('evidence') or []:
            # 证据若是仓内路径，必须真实存在；命令串不做路径解析。
            if isinstance(ev, str) and looks_like_path(ev, prefixes):
                if not (root / ev).exists():
                    errors.append('渠道 %s 证据文件不存在：%s' % (cid, ev))
        # 渠道命令里写到的仓内脚本也必须存在：登记一条跑不起来的补偿渠道，
        # 等于这条补偿不存在（与"门禁脚本不存在"同一种失败）。
        for tok in (ch.get('command') or '').split():
            tok = tok.strip('`"\'')
            if looks_like_path(tok, prefixes) and not (root / tok).exists():
                errors.append('渠道 %s 命令引用的文件不存在：%s' % (cid, tok))

    gates = doc.get('gates')
    if not isinstance(gates, list):
        errors.append('顶层缺 gates 列表')
        return errors

    for g in gates:
        if not isinstance(g, dict):
            errors.append('门禁条目不是对象：%r' % g)
            continue
        gid, lvl, comp = g.get('id'), g.get('level'), g.get('compensation')
        # 门禁脚本必须真实存在：登记一条指向空文件的门禁，等于这条防线为零，
        # 而分级表照样全绿——这正是本机制要治的"只有文字没有机器"。
        script = (g.get('script') or '').strip()
        if not script:
            errors.append('%s 缺 script 字段（门禁必须能落到一个可执行入口）' % gid)
        else:
            rel = script.split()[0]
            if looks_like_path(rel, prefixes) and not (root / rel).exists():
                errors.append('%s 门禁脚本不存在：%s' % (gid, rel))
        if lvl == 'blocking':
            if comp is not None:
                errors.append('%s blocking 补偿必须为 null（阻断项不允许降级补偿）' % gid)
        elif lvl == 'audit':
            if not isinstance(comp, dict):
                errors.append('%s audit 补偿必须为对象 {channels,note}' % gid)
                continue
            chans = comp.get('channels') or []
            if not chans:
                errors.append('%s audit 补偿 channels 为空' % gid)
            for k in chans:
                if k not in channels:
                    errors.append('%s 引用未注册渠道：%s' % (gid, k))
            if not (comp.get('note') or '').strip():
                errors.append('%s 补偿 note 为空' % gid)
        else:
            errors.append('%s level 未知：%s' % (gid, lvl))
    return errors


def load_doc(path: Path) -> dict:
    if not path.is_file():
        raise EnvironmentError('分级表文件不存在：%s' % path)
    try:
        doc = json.loads(path.read_text(encoding='utf-8'))
    except json.JSONDecodeError as exc:
        raise EnvironmentError('分级表 JSON 非法：%s（%s）' % (path, exc))
    if not isinstance(doc, dict):
        raise EnvironmentError('分级表顶层必须是对象：%s' % path)
    return doc


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description='门禁分级表校验（渠道注册 / 补偿规则）')
    ap.add_argument('--config', help='分级表 JSON 路径（默认 kit 根下 gates.json）')
    ap.add_argument('--selftest', action='store_true', help='跑内置正/负样本自测')
    a = ap.parse_args(argv)

    if a.selftest:
        return selftest()

    path = Path(a.config) if a.config else kit_root() / 'gates.json'
    if not path.is_absolute():
        path = (kit_root() / path).resolve()
    try:
        doc = load_doc(path)
    except EnvironmentError as exc:
        print('LEVELS: ENV —— %s' % exc)
        return 3

    root = path.parent.resolve()
    gates = doc.get('gates')
    if not isinstance(gates, list) or not gates:
        print('EMPTY: 分级表无门禁条目（合法空集，不判 PASS）')
        return 2

    errs = validate(doc, root)
    if errs:
        print('LEVELS: FAIL —— %d 项：' % len(errs))
        for e in errs:
            print('  ✗', e)
        return 1

    n_audit = sum(1 for g in gates if g.get('level') == 'audit')
    n_block = sum(1 for g in gates if g.get('level') == 'blocking')
    print('LEVELS: PASS（audit %d 条渠道全部在册，blocking %d 条补偿为 null，'
          '渠道字典 %d 个）' % (n_audit, n_block, len(doc['compensation_channels'])))
    return 0


# ---------- 自测 ----------

def _minimal_doc() -> dict:
    return {
        'compensation_channels': {
            'full_gate_round': {
                'description': '收口全量门禁轮跑',
                'evidence': ['manual: 收口单复核留痕'],
                'command': 'manual:收口时人工复核全量轮',
            }
        },
        'gates': [
            {'id': 'gX', 'level': 'audit', 'script': 'manual:收口复核',
             'compensation': {'channels': ['full_gate_round'], 'note': '收口轮复跑'}},
            {'id': 'gY', 'level': 'blocking', 'script': 'manual:合并前人工复核',
             'compensation': None},
        ],
    }


def selftest() -> int:
    root = Path(tempfile.mkdtemp(prefix='levels-selftest-'))
    failures: list[str] = []

    good = _minimal_doc()
    if validate(good, root):
        failures.append('合法最小文档被误判：%s' % validate(good, root))
    else:
        print('[selftest] 正样本（audit 渠道在册 + blocking 补偿为 null）PASS 通路 OK')

    # 负样本一：audit 引用未注册渠道，必须被抓出。
    bad1 = _minimal_doc()
    bad1['gates'][0]['compensation']['channels'] = ['nightly-job-ghost']
    if not any('引用未注册渠道：nightly-job-ghost' in e for e in validate(bad1, root)):
        failures.append('未注册渠道未被抓出')
    else:
        print('[selftest] 负样本一（audit 引用未注册渠道）FAIL 通路 OK')

    # 负样本二：blocking 带补偿，必须被抓出。
    bad2 = _minimal_doc()
    bad2['gates'][1]['compensation'] = {'channels': ['full_gate_round'], 'note': 'x'}
    if not any('blocking 补偿必须为 null' in e for e in validate(bad2, root)):
        failures.append('blocking 非 null 补偿未被抓出')
    else:
        print('[selftest] 负样本二（blocking 带补偿）FAIL 通路 OK')

    # 负样本三：audit channels 为空，必须被抓出。
    bad3 = _minimal_doc()
    bad3['gates'][0]['compensation']['channels'] = []
    if not any('channels 为空' in e for e in validate(bad3, root)):
        failures.append('空 channels 未被抓出')
    else:
        print('[selftest] 负样本三（audit channels 为空）FAIL 通路 OK')

    # 负样本四：audit note 为空，必须被抓出。
    bad4 = _minimal_doc()
    bad4['gates'][0]['compensation']['note'] = '   '
    if not any('note 为空' in e for e in validate(bad4, root)):
        failures.append('空 note 未被抓出')
    else:
        print('[selftest] 负样本四（audit note 为空）FAIL 通路 OK')

    # 负样本五：渠道证据指向不存在的仓内路径，必须被抓出。
    bad5 = _minimal_doc()
    bad5['compensation_channels']['full_gate_round']['evidence'] = ['scripts/no-such.py']
    if not any('证据文件不存在' in e for e in validate(bad5, root)):
        failures.append('缺失证据文件未被抓出')
    else:
        print('[selftest] 负样本五（渠道证据路径不存在）FAIL 通路 OK')

    # 负样本八：渠道命令指向不存在的脚本（补偿渠道跑不起来＝没有补偿）
    bad8 = _minimal_doc()
    bad8['compensation_channels']['full_gate_round']['command'] = 'bash scripts/no-such-runner.sh'
    if not any('命令引用的文件不存在' in e for e in validate(bad8, root)):
        failures.append('渠道命令指向不存在文件未被抓出')
    else:
        print('[selftest] 负样本八（渠道命令引用不存在文件）FAIL 通路 OK')

    # 负样本六：门禁登记了不存在的脚本，必须被抓出（否则分级表全绿而防线为零）。
    bad6 = _minimal_doc()
    bad6['gates'][1]['script'] = 'scripts/no-such-gate.py'
    if not any('门禁脚本不存在' in e for e in validate(bad6, root)):
        failures.append('门禁脚本不存在未被抓出')
    else:
        print('[selftest] 负样本六（门禁脚本路径不存在）FAIL 通路 OK')

    # 负样本七：门禁缺 script 字段，必须被抓出（只写名字不落地，等于没有机器）。
    bad7 = _minimal_doc()
    bad7['gates'][0].pop('script', None)
    if not any('缺 script 字段' in e for e in validate(bad7, root)):
        failures.append('缺 script 字段未被抓出')
    else:
        print('[selftest] 负样本七（门禁缺 script 字段）FAIL 通路 OK')

    if failures:
        print('LEVELS SELFTEST FAIL:')
        for f in failures:
            print('  -', f)
        return 1
    print('LEVELS SELFTEST: PASS（八负样本均判红：未注册渠道/blocking 带补偿/空 channels/空 note/缺失证据/门禁脚本不存在/缺 script 字段/渠道命令引用不存在文件）')
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
