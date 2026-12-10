#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""36 行计划覆盖对账机检。

为什么要有这个闸：`docs/计划/覆盖对账.md` 把模块契约索引第 190–225 行逐行指定给 20 条线，
但「已覆盖」是主控手工改的状态列，没有任何机器校验。三种虚标不会报错、只会静默漏域：
  V1 记为已覆盖，但计划文件根本没落盘；
  V2 计划文件在，但正文里没指到这一行（等于没覆盖）；
  V3 记为无人，但派单表里其实已经派出去了（重复补派或漏改状态）。
毁了这三种，剩下的「未覆盖」才是真的还没排到，可以放心等。

用法：
  python3 data_scripts/check-plan36-coverage.py            # 人读表 + 结论
  python3 data_scripts/check-plan36-coverage.py --json     # 机器可读
  python3 data_scripts/check-plan36-coverage.py --selftest # 夹具双向自测

退出码：0 全绿（无 V1/V2/V3）；1 有虚标；2 输入缺失。
只读：不改任何被校验文件，不跑全仓扫描。
"""
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RECON = os.path.join(ROOT, 'docs', '计划', '覆盖对账.md')
DISPATCH = os.path.join(ROOT, 'docs', '计划', '派单表.md')
INDEX = os.path.join(ROOT, 'docs', '落文-模块契约索引.md')

# 表格行：| 190 | C2 气泡解析 | 并行线07（复核） | `docs/计划/07-测试覆盖.md` | 未覆盖 |
ROW = re.compile(r'^\|\s*(\d{3})\s*\|([^|]*)\|([^|]*)\|([^|]*)\|([^|]*)\|\s*$')
BACKTICK_PATH = re.compile(r'`([^`]+\.md)`')
ROWREF = re.compile(r'第\s*(\d{3})\s*行')

STATES = {'已覆盖', '未覆盖', '无人'}


def read(path):
    with open(path, encoding='utf-8') as f:
        return f.read()


def parse_recon(text):
    """返回 [{row, module, owner, plan_raw, state}]，只取 190–225 区间。"""
    rows = []
    for ln in text.splitlines():
        m = ROW.match(ln)
        if not m:
            continue
        rowno = int(m.group(1))
        if not (190 <= rowno <= 225):
            continue
        rows.append({
            'row': rowno,
            'module': m.group(2).strip(),
            'owner': m.group(3).strip(),
            'plan_raw': m.group(4).strip(),
            'state': m.group(5).strip(),
        })
    return rows


def plan_path_of(plan_raw, prev_path):
    """从单元格取出计划文件相对路径；「同上」沿用上一条。"""
    m = BACKTICK_PATH.search(plan_raw)
    if m:
        return m.group(1), m.group(1)
    if '同上' in plan_raw:
        return prev_path, prev_path
    return None, prev_path


def dispatch_rows(text):
    """派单表里被点名的行号集合（「第 194 行」「覆盖第 224 行 B2」等）。"""
    return {int(x) for x in ROWREF.findall(text)}


def check(recon_text, dispatch_text, file_exists):
    """核心判据。file_exists(relpath)->bool 便于夹具注入。"""
    rows = parse_recon(recon_text)
    dispatched = dispatch_rows(dispatch_text)
    prev = None
    out = []
    for r in rows:
        plan, prev = plan_path_of(r['plan_raw'], prev)
        v = []
        if r['state'] not in STATES:
            v.append('V0 状态列不在白名单：%s' % r['state'])
        if r['state'] == '已覆盖':
            if not plan:
                v.append('V1 标已覆盖但没给计划路径')
            elif not file_exists(plan):
                v.append('V1 标已覆盖但计划文件不存在：%s' % plan)
            elif plan and file_exists(plan):
                body = file_exists(plan)
                if not ROWREF.search(body):
                    v.append('V2 计划文件在但正文没指到任何行号：%s' % plan)
                elif ('第 %d 行' % r['row']) not in body and ('第%d行' % r['row']) not in body:
                    v.append('V2 计划文件在但正文没指到第 %d 行：%s' % (r['row'], plan))
        if r['state'] == '无人' and r['row'] in dispatched:
            v.append('V3 标无人但派单表已出现第 %d 行（状态该改）' % r['row'])
        out.append({'row': r['row'], 'module': r['module'], 'owner': r['owner'],
                    'plan': plan, 'state': r['state'], 'violations': v})
    return out


def real_file_exists(rel):
    p = os.path.join(ROOT, rel)
    if not os.path.isfile(p):
        return False
    return read(p)


NODE = re.compile(r'^N-(\d{3})\s*｜', re.M)
BANNED = ('完善一下', '若干', '相关模块')


def plan_quality(text, name):
    """N-005～N-010：单份计划的质量判据。返回问题列表（空=合格）。"""
    probs = []
    lines = text.splitlines()
    nodes = {}
    for ln in lines:
        m = NODE.match(ln)
        if not m:
            continue
        no = int(m.group(1))
        parts = [p.strip() for p in ln.split('｜')]
        # 四字段：动作 / 文件： / 判据： / 依赖：
        if len(parts) < 5:
            probs.append('N-006 %s 第 %d 件字段不足（%d 段，应 5 段含件号）' % (name, no, len(parts)))
            continue
        action, ffield, crit, dep = parts[1], parts[2], parts[3], parts[4]
        miss = []
        if not action:
            miss.append('动作')
        if not ffield.startswith('文件：'):
            miss.append('文件')
        if not crit.startswith('判据：'):
            miss.append('判据')
        if not dep.startswith('依赖：'):
            miss.append('依赖')
        if miss:
            probs.append('N-006 %s N-%03d 缺字段：%s' % (name, no, '/'.join(miss)))
        nodes[no] = dep.replace('依赖：', '').strip()

    # N-005 节点数下限
    if len(nodes) < 20:
        probs.append('N-005 %s 节点仅 %d 件（下限 20）' % (name, len(nodes)))
    # 件号连续
    if nodes:
        nums = sorted(nodes)
        expect = list(range(min(nums), max(nums) + 1))
        if nums != expect:
            probs.append('N-005 %s 件号不连续：%d..%d 缺 %s' % (
                name, min(nums), max(nums),
                ','.join(str(x) for x in set(expect) - set(nums))[:60]))

    # N-007 依赖拓扑 + N-008 同批计数
    batch = {}
    for no, dep in sorted(nodes.items()):
        if dep in ('无', ''):
            batch.setdefault('根', []).append(no)
            continue
        for d in re.findall(r'N-(\d{3})', dep):
            di = int(d)
            if di not in nodes:
                probs.append('N-007 %s N-%03d 依赖不存在的 N-%03d' % (name, no, di))
            elif di >= no:
                probs.append('N-007 %s N-%03d 依赖序号不更小的 N-%03d' % (name, no, di))
        batch.setdefault(dep, []).append(no)
    for key, members in batch.items():
        if len(members) > 5:
            probs.append('N-008 %s 同批（依赖 %s）共 %d 件，超上限 5：%s' % (
                name, key, len(members), ','.join('N-%03d' % m for m in members)))

    # N-009 禁词（豁免：行内含「禁词」二字的是在引用规则本身，不算违规，否则规则自指必红）
    for i, ln in enumerate(lines, 1):
        if '禁词' in ln:
            continue
        for w in BANNED:
            if w in ln:
                probs.append('N-009 %s 第 %d 行含禁词「%s」' % (name, i, w))

    # N-010 末节覆盖对账
    if '## 覆盖对账' not in text:
        probs.append('N-010 %s 缺「## 覆盖对账」节' % name)
    else:
        tail = text.split('## 覆盖对账', 1)[1]
        if not re.search(r'N-\d{3}', tail):
            probs.append('N-010 %s 覆盖对账节没指到任何件号' % name)
    return probs


def check_all_plans():
    """扫 docs/计划/*.md（限定目录），逐份出质量问题。"""
    d = os.path.join(ROOT, 'docs', '计划')
    total = []
    if not os.path.isdir(d):
        return total
    for fn in sorted(os.listdir(d)):
        if not fn.endswith('.md'):
            continue
        if fn in ('00-长计划模板.md', '派单表.md', '覆盖对账.md') or fn.startswith('广播'):
            continue
        p = os.path.join(d, fn)
        if not os.path.isfile(p):
            continue
        text = read(p)
        if not NODE.search(text):
            continue  # 不是长计划（无 N-xxx 节点）
        probs = plan_quality(text, fn)
        total.append({'plan': fn, 'nodes': len(NODE.findall(text)), 'problems': probs})
    return total


def main(argv):
    if '--plans' in argv:
        res = check_all_plans()
        bad = [x for x in res if x['problems']]
        for x in res:
            mark = 'PASS' if not x['problems'] else 'FAIL(%d)' % len(x['problems'])
            print('%-34s 件 %2d  %s' % (x['plan'][:34], x['nodes'], mark))
            for p in x['problems']:
                print('        → ' + p)
        print('PLANS: %s（%d 份，%d 份有问题）' % (
            'PASS' if not bad else 'FAIL', len(res), len(bad)))
        return 0 if not bad else 1

    if '--selftest' in argv:
        return selftest()
    if not os.path.isfile(RECON):
        print('PLAN36: MISSING %s' % RECON)
        return 2
    recon_text = read(RECON)
    dispatch_text = read(DISPATCH) if os.path.isfile(DISPATCH) else ''
    result = check(recon_text, dispatch_text, real_file_exists)

    bad = [x for x in result if x['violations']]
    if '--json' in argv:
        print(json.dumps({'total': len(result), 'violations': bad}, ensure_ascii=False, indent=2))
    else:
        for x in result:
            mark = 'FAIL' if x['violations'] else 'ok'
            print('%3d  %-24s %-10s %s' % (x['row'], x['module'][:24], x['state'], mark))
            for v in x['violations']:
                print('        → ' + v)
        covered = sum(1 for x in result if x['state'] == '已覆盖')
        nobody = sum(1 for x in result if x['state'] == '无人')
        print('PLAN36: %s（%d 行，已覆盖 %d / 无人 %d / 虚标 %d）' % (
            'PASS' if not bad else 'FAIL', len(result), covered, nobody, len(bad)))
    return 0 if not bad else 1


def selftest():
    """三夹具：合格 / V1 文件缺失 / V3 无人实有归属，必须各自命中。"""
    good_recon = (
        '| 190 | C2 气泡解析 | 线07 | `docs/计划/07.md` | 已覆盖 |\n'
        '| 194 | U2 启动 | 机动 | `docs/计划/机动-U2.md` | 无人 |\n'
    )
    good_plan = '# 07\n覆盖对账\n- 第 190 行：N-001\n'
    files = {'docs/计划/07.md': good_plan}

    def fe(rel):
        return files.get(rel, False)

    r1 = check(good_recon, '无行号引用', fe)
    ok1 = all(not x['violations'] for x in r1)

    r2 = check(good_recon, '无行号引用', lambda rel: False)
    ok2 = any('V1' in v for x in r2 for v in x['violations'])

    r3 = check(good_recon, '覆盖第 194 行', fe)
    ok3 = any('V3' in v for x in r3 for v in x['violations'])

    # V2：文件在但没指到行
    r4 = check(good_recon, '无行号引用', lambda rel: '# 07\n没有任何行号\n')
    ok4 = any('V2' in v for x in r4 for v in x['violations'])

    alld = ok1 and ok2 and ok3 and ok4
    print('夹具1 合格样本无虚标：%s' % ('OK' if ok1 else 'FAIL'))
    print('夹具2 V1 文件缺失判红：%s' % ('OK' if ok2 else 'FAIL'))
    print('夹具3 V3 无人实有归属判红：%s' % ('OK' if ok3 else 'FAIL'))
    print('夹具4 V2 未指到行判红：%s' % ('OK' if ok4 else 'FAIL'))
    print('SELFTEST: %s' % ('PASS' if alld else 'FAIL'))
    return 0 if alld else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
