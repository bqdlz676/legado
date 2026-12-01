#!/usr/bin/env python3
"""门禁 ㊿：规则文本里不许再出现"用 wait_agent 挂起"的有效条款（F-124）。

为什么（2026-11-26 用户口令「把wait agent删了」）：规则自己写着"用 wait_agent 阻塞等"，
主控照着做就是空等，用户已将整档"等"删掉。文本不一致＝读哪条都能开脱，必须机检。
判据一（文本面）：扫 docs/机制-总控必读.md 与 docs/落文-规矩总纲.md，凡是出现 wait_agent 的行，
必须带"作废/不许/删除/禁止"之一，否则 FAIL 并点名 文件:行。
判据二（行为面，2026-11-27 用户口令「主控禁等门禁没有作用」后补）：文本面只能证明规则写得对，
证明不了调度层真没这么干——实测主控仍在 wait_agent 里空等 35 次而本门禁照样 PASS。
所以补行为面：读主控自己的 trajectory.jsonl，只认 assistant.tool_calls 里 function.name == wait_agent
的真实调用；以 docs/.no-wait-since 的「<agent_id>:<行偏移>」为锚，偏移之后出现即 FAIL。
为什么用行偏移而不是时间戳：本仓轨迹多数无 ts 字段，按时间过滤会全漏或全误，行偏移是唯一可复算的锚。
用法：python3 data_scripts/check-no-wait-rule.py [--selftest]
"""
import json
import re
import pathlib
import sys
import tempfile
import shutil

ROOT = pathlib.Path(__file__).resolve().parent.parent
TARGETS = ['docs/机制-总控必读.md', 'docs/落文-规矩总纲.md',
           'docs/机制-防限流彻底方案.md', 'docs/派单队列.md',
           'docs/规则总账.md', 'docs/规则全集.md', 'docs/规则逻辑链.md', 'docs/接手/00-入口.md']
OKWORDS = ('作废', '不许', '删除', '禁止', '禁用', '不使用')


def scan(root=ROOT):
    bad = []
    for rel in TARGETS:
        p = root / rel
        if not p.is_file():
            continue
        for i, line in enumerate(p.read_text(encoding='utf-8', errors='replace').splitlines(), 1):
            if 'wait_agent' in line and not any(w in line for w in OKWORDS):
                bad.append('%s:%d %s' % (rel, i, line.strip()[:90]))
    return bad


TRAJ_ROOT = pathlib.Path('/home/user/.doubao/agent_mode/workspace/.sessions')
MARKER = ROOT / 'docs' / '.no-wait-since'


def read_marker():
    """返回 (首个 agent_id, 其偏移)；兼容旧的单行写法。"""
    pairs = read_marker_all()
    return pairs[0] if pairs else (None, 0)


def read_marker_all():
    """解析 marker，支持一行一个「<agent_id>:<起始行偏移>」。

    为什么要多行：2026-12-01 用户口令「监察代理与主控代理一样，不允许挂起与休眠」——
    禁等不再只约束主控一个 agent，常驻监察位必须同样被判。一行一 agent，各自独立偏移，
    这样每个 agent 只对自己锚点之后的行为负责。
    """
    if not MARKER.is_file():
        return []
    out = []
    for raw in MARKER.read_text(encoding='utf-8').splitlines():
        raw = raw.strip()
        if not raw:
            continue
        if ':' in raw:
            aid, off = raw.split(':', 1)
            try:
                out.append((aid.strip(), int(off.strip())))
            except ValueError:
                out.append((aid.strip(), 0))
        else:
            out.append((raw, 0))
    return out


def behavior_hits(session=None, agent=None, root=None):
    """返回 marker 之后各常驻 agent 的真实挂起调用 [(aid, ts, snippet)]。

    挂起判定两类：① tool_calls 里 function.name == wait_agent；② bash 命令本身是裸 `sleep N`
    （直接休眠）。为什么加 sleep：用户明确「不允许挂起与休眠」，只判 wait_agent 会留一个
    用 sleep 空等的后门。适用条件：命令首 token 为 sleep 才算，脚本内部的退避 sleep 不判。
    """
    marks = dict(read_marker_all())
    aid_marker, skip = read_marker()
    out = []
    troot = pathlib.Path(root) if root else TRAJ_ROOT
    for tj in troot.glob('*/agents/*/system/trajectory.jsonl'):
        aid = tj.parts[-3]
        sid = tj.parts[-5]
        if session and sid != session:
            continue
        if agent and aid != agent:
            continue
        if agent:
            start = 0
        elif aid in marks:
            start = marks[aid]
        elif aid_marker and aid != aid_marker:
            continue
        else:
            start = skip
        with open(tj, encoding='utf-8', errors='replace') as f:
            for idx, line in enumerate(f, 1):
                if idx <= start:
                    continue
                if 'wait_agent' not in line and 'sleep' not in line:
                    continue
                try:
                    rec = json.loads(line)
                except Exception:
                    continue
                if rec.get('role') != 'assistant':
                    continue
                for call in rec.get('tool_calls') or []:
                    fn = (call.get('function') or {}).get('name') or ''
                    args = json.dumps(call.get('function') or {}, ensure_ascii=False)
                    if fn == 'wait_agent':
                        out.append((aid, rec.get('ts') or '(no-ts)', args[:100]))
                    elif fn and 'bash' in fn.lower() and re.search(r'"command":\s*"\s*sleep\s+\d+', args):
                        out.append((aid, rec.get('ts') or '(no-ts)', 'BARE-SLEEP ' + args[:90]))
    return out


def main():
    if '--selftest' in sys.argv:
        tmp = pathlib.Path(tempfile.mkdtemp(prefix='nowait-'))
        try:
            (tmp / 'docs').mkdir()
            (tmp / 'docs' / '机制-总控必读.md').write_text('用 wait_agent 阻塞等结果\n', encoding='utf-8')
            (tmp / 'docs' / '落文-规矩总纲.md').write_text('wait_agent 已删除（2026-11-26）\n', encoding='utf-8')
            hit = scan(tmp)
            miss = scan(ROOT)
            # 行为面必失败样本：造一条含真实 wait_agent 调用的轨迹，门禁必须抓到
            trj = tmp / 's1' / 'agents' / 'o_test' / 'system'
            trj.mkdir(parents=True)
            (trj / 'trajectory.jsonl').write_text(
                '{"role": "assistant", "tool_calls": [{"type": "function", "function": {"name": "wait_agent", "arguments": "{}"}}]}\n',
                encoding='utf-8')
            bh = behavior_hits(agent='o_test', root=str(tmp))
            ok = bool(hit) and not miss and bool(bh)
            print('SELFTEST: %s（文本坏样本 %d 命中 / 真仓 %d 命中 / 行为坏样本 %d 命中）'
                  % ('PASS' if ok else 'FAIL', len(hit), len(miss), len(bh)))
            return 0 if ok else 1
        finally:
            shutil.rmtree(tmp, ignore_errors=True)
    bad = scan()
    # 锚点过期判据（2026-12-01 补）：marker 写死历史主控 id 时，换棒后行为面永远扫不到本棒，
    # 门禁变成摆设。判据：marker 指向的 agent 在工作区没有轨迹 → FAIL，逼换棒第一件事改锚点。
    aids = {tj.parts[-3] for tj in TRAJ_ROOT.glob('*/agents/*/system/trajectory.jsonl')}
    missing = [a for a, _ in read_marker_all() if a not in aids]
    aid_marker = read_marker()[0]
    if missing:
        print('NO-WAIT-RULE: FAIL（锚点过期：marker 指向 %s，工作区内无该 agent 轨迹；'
              '换棒必须把 marker 改写为「<agent id>:<起始行偏移>」）' % ','.join(missing))
        return 1
    if False:
        pass
    hits = behavior_hits()
    if hits:
        print('NO-WAIT-RULE: FAIL（marker 之后常驻代理真实挂起/休眠调用 %d 次，调度层仍在空等）' % len(hits))
        for aid, ts, snip in hits[:5]:
            print('  - %s %s %s' % (aid[:12], ts, snip))
        return 1
    if bad:
        print('NO-WAIT-RULE: FAIL（%d 行仍在教人挂起）' % len(bad))
        for b in bad[:6]:
            print('  - ' + b)
        return 1
    print('NO-WAIT-RULE: PASS（文本面无挂起条款；行为面 %d 个常驻代理锚点之后 wait_agent / 裸 sleep 均 0 次）' % len(read_marker_all()))
    return 0


if __name__ == '__main__':
    sys.exit(main())
