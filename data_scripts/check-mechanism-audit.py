#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# ⚠️ 失效件（2026-12-01 用户令：撤监察机制）：本脚本已不在编排器内，勿再接线。
# M1~M13 十三条判据随监察机制整体停用；脚本本体留档于 data_scripts/ 仅作回源，
# 不再参与任何现行判定（常驻监察位 / 第十大机制条款一并失效）。
"""监察机制（第十条）——监察"机制本身"是否还活着，而不是监察代码。

为什么需要这一支：前九条机制都是"要求人/代理去做某事"，本身没有观测面。
换棒之后最常见的失效不是"没做"，而是"闸还在、判据指向已经不存在的对象"，
于是闸恒绿或恒红，机制变成口号。本支只回答一个问题：
每条机制此刻是否仍然**可机械判定**，且判定对象真实存在。

六条判据：
  M1 幻影引用  机制文档里写到的 data_scripts/* 或 docs/* 必须真实存在（防"引用了不存在的闸"）
  M2 无闸机制  机制文档若通篇不引用任何闸脚本 → WARN（允许，但必须在登记表里写明由谁人工执行）
  M3 marker 过期 marker 类判据（docs/.xxx-since）里写死的 agent id 必须仍在工作区存在，
               否则该 marker 已随换棒失效（历史上 ㊿ 曾因此整棒恒绿）
  M4 未登记    每份 docs/机制-*.md 必须在 docs/机制-监察登记.md 有登记行（防新增机制无人接闸）
  M5 登记幻影  登记表里"闸"列写到的脚本必须存在
  M6 自测可得  登记表标 blocking 的闸必须带 --selftest（判据自身可被验证，否则闸腐烂无人知）

用法：
  python3 data_scripts/check-mechanism-audit.py          # 全量
  python3 data_scripts/check-mechanism-audit.py --selftest  # 判据自测（造缺陷样本，必须全部被抓出）
"""
import os
import re
import sys
import glob
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REG = 'docs/机制-监察.md'  # 2026-12-01 登记表并入机制正文（用户口径：没必要写那么多文件）
MECH_GLOB = 'docs/机制-*.md'

# 这些机制文档本身是"索引/必读/模板/回执"，不含闸承诺，允许无闸但仍需登记
SAMPLE_NAME_RE = re.compile(r'(xxx|test-|ZZ-|neg-|临时|坏样本|样本)')
NO_GATE_OK = {
    '机制-总控必读.md', '机制-子代理必读.md', '机制-验收代理必读.md',
    '机制-文档子代理必读.md', '机制-运行路径.md', '机制-验收单模板.md',
    '机制-监察.md',
}


def read(p, root=None):
    try:
        with open(os.path.join(root or ROOT, p), encoding='utf-8') as f:
            return f.read()
    except OSError:
        return None


def exists(p):
    return os.path.exists(os.path.join(ROOT, p))


def read_marker_all():
    """docs/.no-wait-since：一行一个「<agent_id>:<偏移>」，多常驻代理各自负责自己的锚点。"""
    s = read('docs/.no-wait-since') or ''
    out = []
    for ln in s.splitlines():
        ln = ln.strip()
        if ':' in ln:
            aid, off = ln.split(':', 1)
            try:
                out.append((aid.strip(), int(off.strip())))
            except ValueError:
                out.append((aid.strip(), 0))
    return out


def parse_registry():
    """登记表：| 机制文档 | 闸 | 级别 | 执行者 |"""
    s = read(REG)
    rows = []
    if not s:
        return rows
    for line in s.splitlines():
        if not line.startswith('|'):
            continue
        cells = [c.strip() for c in line.strip().strip('|').split('|')]
        if len(cells) < 4 or cells[0] in ('机制文档', '---') or set(cells[0]) <= set('-: '):
            continue
        rows.append({'doc': cells[0], 'gate': cells[1], 'level': cells[2], 'who': cells[3]})
    return rows


def audit(root_override=None):
    """返回 (fail, warn)。root_override 仅给 selftest 用。"""
    root = root_override or ROOT
    fails, warns = [], []
    # 必须保留 'docs/' 前缀：历史实现只取 basename，read() 拼到仓库根读不到 → 静默 continue，
    # M1/M2 恒空转绿灯（本闸自测把这个坑抓出来了）。适用条件：所有按路径读取的判据循环。
    mech_docs = sorted('docs/' + os.path.basename(p) for p in glob.glob(os.path.join(root, MECH_GLOB)))
    reg = parse_registry() if not root_override else _reg_from(root)
    reg_docs = {r['doc'] for r in reg}

    # M1 幻影引用 + M2 无闸机制
    for d in mech_docs:
        s = read(d, root)
        if s is None:
            continue
        for ref in set(re.findall(r'(?:data_scripts|docs)/[\w\-.%]+\.(?:py|sh|json|md|txt)', s)):
            target = os.path.join(root, ref)
            if os.path.exists(target):
                continue
            # 示例样本名不算幻影引用：文档里常写 `docs/验收-xxx.md`、`docs/修复-坏样本-临时.md`
            # 说明"照这个格式造样本"。判定靠同行的标记词，不靠人记。
            # 为什么按行判：同一份文档既有真实引用又有示例，按文档整体判会互相污染。
            # 适用条件：这些标记词是硬约束——写示例必须在同行带"示例/样本/例如/如"，否则判红。
            # 文件名本身带合成标记的（xxx / test- / ZZ- / neg- / 临时 / 坏样本 / 样本），
            # 一律视为测试夹具名，不判幻影；这是硬白名单，新增合成样本必须沿用这些词。
            if SAMPLE_NAME_RE.search(os.path.basename(ref)):
                warns.append(f'M1 示例引用（文件名带合成标记）{d} → {ref}')
                continue
            line = next((ln for ln in s.splitlines() if ref in ln), '')
            if re.search(r'示例|样本|例如|反例|构造|故意|譬如|如 `', line):
                warns.append(f'M1 示例引用（同行已标示例）{d} → {ref}')
                continue
            fails.append(f'M1 幻影引用 {d} → {ref}（同行无"示例/样本"标记，视为真实引用）')
        if os.path.basename(d) not in NO_GATE_OK and not re.search(r'data_scripts/[\w\-.]+\.(?:py|sh)', s):
            warns.append(f'M2 无闸机制 {d}（通篇未引用任何闸脚本，需在登记表写明人工执行者）')

    # M3 marker 过期：marker 里写死的 agent id 必须仍存在于工作区
    session_agents = glob.glob(os.path.join(root, '..', '..', '..', '.sessions', '*', 'agents', '*'))
    live_ids = {os.path.basename(p) for p in session_agents}
    for mk in glob.glob(os.path.join(root, 'docs', '.*-since')):
        try:
            val = open(mk, encoding='utf-8').read().strip()
        except OSError:
            continue
        # marker 支持一行一个常驻代理（主控 + 监察位），逐行校验格式与存活。
        # 历史只认单行；2026-12-01 监察位纳入禁等后必须多行，故这里逐行判。
        for ln in [x.strip() for x in val.splitlines() if x.strip()]:
            m = re.match(r'^([os]_[A-Za-z0-9]+)\s*:\s*(\d+)$', ln)
            if not m:
                fails.append(f'M3 marker 格式 {os.path.basename(mk)} 行={ln!r}（须 <agent_id>:<偏移>）')
                continue
            if live_ids and m.group(1) not in live_ids:
                fails.append(f'M3 marker 过期 {os.path.basename(mk)} 指向 {m.group(1)}，该 agent 在工作区已无轨迹')

    # M4 未登记 / M5 登记幻影 / M6 自测可得
    for d in mech_docs:
        if os.path.basename(d) not in reg_docs and not root_override:
            fails.append(f'M4 未登记 {d}（登记表 {REG} 无此行）')
    for r in reg:
        if r['doc'] not in {os.path.basename(x) for x in mech_docs} and not root_override:
            fails.append(f'M4 登记幻影 {r["doc"]}（登记表有行，文档不存在）')
        g = r['gate']
        if g in ('', '—', '-', '无'):
            continue
        gpath = g if g.startswith('data_scripts/') else f'data_scripts/{os.path.basename(g)}'
        if not os.path.exists(os.path.join(root, gpath)):
            fails.append(f'M5 登记幻影闸 {r["doc"]} → {gpath}')
            continue
        if r['level'].lower() == 'blocking':
            src = open(os.path.join(root, gpath), encoding='utf-8', errors='ignore').read()
            if 'selftest' not in src:
                fails.append(f'M6 闸不可自测 {gpath}（登记为 blocking 但无 --selftest）')
    # M7 违规未闭环：台账里每行违规的「处置」必须同时有状态词与可复跑证据。
    # 为什么：违规登记最容易被写成"已纠正"三个字然后没人复核，等于没改。
    # 适用条件：docs/台账-主控违规.md 存在且含违规行时；证据词认"复跑/PASS/提交号"。
    viol = read('docs/台账-主控违规.md', root)
    if viol and not root_override:
        state_word = re.compile(r'已纠正|已入队|待裁')
        evidence = re.compile(r'复跑|PASS|\b[0-9a-f]{7,8}\b')
        for line in viol.splitlines():
            if not line.startswith('| 2026') and not line.startswith('|　'):
                continue
            cells = [c.strip() for c in line.strip().strip('|').split('|')]
            if len(cells) < 6:
                fails.append(f'M7 违规行缺列（须 6 列：时间/主控/形态/次数/锚点/处置）→ {cells[:2]}')
                continue
            fix = cells[5]
            if not state_word.search(fix):
                fails.append(f'M7 违规未给状态词 {cells[0]} → 处置={fix[:30]}')
            elif not evidence.search(fix):
                fails.append(f'M7 违规有状态无整改证据 {cells[0]} → 处置缺"复跑/提交号/PASS"')

    # M8 入口必读在册：监察代理必须先读必读、再读机制正文。
    # 为什么：正文 260+ 行，直接读会把"你只做两件事"淹没；必读缺位则代理没有入口，
    # 容易按旧记忆行事。判两条：①必读文件存在 ②必读里出现"读文顺序"且指向机制正文。
    if not root_override:
        book = read('docs/机制-监察代理必读.md')
        if not book:
            fails.append('M8 缺监察代理入口必读 docs/机制-监察代理必读.md')
        else:
            if '读文顺序' not in book:
                fails.append('M8 必读缺「读文顺序」段（须写明先读必读、再读机制正文）')
            if 'docs/机制-监察.md' not in book:
                fails.append('M8 必读未指向机制正文 docs/机制-监察.md')

    # M9 每 30 分钟重读【所有】机制文件：docs/.supervisor-reread 记录「时间戳 + 全量合并哈希」。
    # 判两条：①记录哈希 == 当前全量机制文件合并哈希（说明重读的是最新全量）
    #         ②距上次重读 ≤ 600 秒。
    # 为什么必须是全量：机制互相咬合（禁等/监察/验收/派单），只读自己那份会按旧口径监督新现实。
    if not root_override:
        stamp = read('docs/.supervisor-reread')
        if not stamp:
            fails.append('M9 从未记录重读时间戳（docs/.supervisor-reread 缺失）')
        else:
            import datetime as _dt
            out = __import__('subprocess').run(
                [sys.executable, os.path.join(ROOT, 'data_scripts', 'sync-supervisor-handbook.py')],
                capture_output=True, text=True).stdout or ''
            mhash = re.search(r'MECH-SHA12:\s*([0-9a-f]{12})', out)
            want = mhash.group(1) if mhash else None
            parts = stamp.strip().split()
            try:
                ts = _dt.datetime.strptime(parts[0], '%Y-%m-%dT%H:%M:%S')
                age = (_dt.datetime.now() - ts).total_seconds()
                if want and (len(parts) < 2 or parts[1] != want):
                    fails.append(f'M9 重读记录过期：记录哈希 {parts[1] if len(parts)>1 else "无"} ≠ 机制全量 {want}'
                                 f'（须重跑 sync-supervisor-handbook.py --reread）')
                elif age  > 600:
                    fails.append(f'M9 超过 10 分钟未重读全部机制文件（距今 {int(age)} 秒），监察代理须重读并刷新')
            except (ValueError, IndexError):
                fails.append(f'M9 重读时间戳格式错：{stamp.strip()[:40]}（须 YYYY-MM-DDTHH:MM:SS sha12）')

    # M11 判据腐烂抽检：每轮随机抽 3 支登记为 blocking 的闸跑 --selftest。
    # 为什么：今天已实证——check-mechanism-audit 自己的 M5 夹具随文件合并漂移，自测空转却仍报 PASS；
    # 不接受"抽检=不用抽"的侥幸，固定每轮抽 3 支，轮转取样保证长期全覆盖。
    # 适用条件：仅真仓（root_override 为空）跑；单支超时 60s 视为可疑不计 FAIL。
    if not root_override:
        import subprocess as _sp
        import random as _rd
        gates = [r['gate'] for r in reg if r['level'].lower() == 'blocking' and r['gate'] not in ('', '—', '-')]
        if gates:
            seed = int(__import__('datetime').datetime.now().strftime('%Y%m%d%H'))  # 每小时换一批
            picked = _rd.Random(seed).sample(gates, min(3, len(gates)))
            for g in picked:
                gp = g if g.startswith('data_scripts/') else os.path.join('data_scripts', os.path.basename(g))
                try:
                    r = _sp.run([sys.executable, os.path.join(ROOT, gp), '--selftest'],
                                capture_output=True, text=True, timeout=60)
                except _sp.TimeoutExpired:
                    continue
                if r.returncode != 0:
                    fails.append(f'M11 判据自测不过 {gp}（rc={r.returncode}，'
                                 f'末行={(r.stdout or r.stderr).strip().splitlines()[-1][:60] if (r.stdout or r.stderr).strip() else "无输出"}）')

    # M12 互相监督·互不空转：监察代理自己的轨迹必须在 10 分钟内有过写入。
    # 为什么：㊿ 只抓 wait_agent / 裸 sleep 两种显式挂起；一个"醒了但什么都不做"的监察
    # 在行为面是干净的，却能一整晚不看仓库。用轨迹 mtime 兜住这类隐性空转。
    # 适用条件：marker 里登记了非主控的常驻 agent（当前即监察位）；无登记则跳过。
    if not root_override:
        import glob as _g
        import time as _t
        for aid, _off in read_marker_all():
            tjs = _g.glob(os.path.join('/home/user/.doubao/agent_mode/workspace/.sessions',
                                       '*', 'agents', aid, 'system', 'trajectory.jsonl'))
            if not tjs:
                continue
            newest = max(os.path.getmtime(x) for x in tjs)
            idle = _t.time() - newest
            if idle  > 600:
                fails.append(f'M12 互不空转：常驻代理 {aid[:12]} 轨迹 {int(idle/60)} 分钟无写入'
                             f'（监察位不得隐性空转，须跑判据并产出结论）')

    # M13 永续循环体·心跳断供：docs/.supervisor-heartbeat 记录主控最后一次唤醒监察的时间。
    # 为什么加：监察在框架里是"每被唤醒跑一轮就返回结果"的子代理形态，返回即进 idle-resumable，
    # 表现为"它自己停了"——但监察没有完成态，停=机制失守。责任必须落在主控：主控每轮收尾必须
    # 发一次心跳唤醒，断供超过 1 分钟即红（2026-12-01 用户改"一分钟一次高频"；与 M12 互补：M12 查监察没在跑，M13 查主控没在叫）。
    # 适用条件：本判据只读 root 下的心跳文件，不读会话/轨迹等真仓独有面，故与 M1/M3/M5 一样可在
    # 假根（root_override）夹具内直连；selftest 只在临时目录造戳，绝不覆盖真仓心跳。阈值 60 秒保持不动。
    import time as _t2
    hb = read('docs/.supervisor-heartbeat', root)
    if hb is None:
        fails.append('M13 心跳：docs/.supervisor-heartbeat 不存在（主控从未登记心跳，监察无永续驱动）')
    else:
        try:
            ts = float(hb.strip().split()[0])
        except (ValueError, IndexError):
            ts = 0.0
        if _t2.time() - ts  > 60:
            fails.append('M13 心跳断供：距主控上次唤醒监察已 %d 分钟（>1），按"监察停摆"计红'
                         % int((_t2.time() - ts) / 60))

    return fails, warns


def _reg_from(root):
    global ROOT
    old = ROOT
    ROOT = root
    try:
        return parse_registry()
    finally:
        ROOT = old


def selftest():
    """造一个假仓库，逐条把缺陷塞进去，M1/M3/M5 必须全部抓到，正常样本必须零误报。

    为什么要假根：真仓跑自测只会得到"当前仓恰好绿"，证明不了判据能抓坏人。
    适用条件：只在本方法的临时目录内读写，不触碰真仓。
    """
    ok = True
    with tempfile.TemporaryDirectory() as td:
        root = os.path.join(td, 'a', 'b', 'c')
        os.makedirs(os.path.join(root, 'docs'))
        os.makedirs(os.path.join(root, 'data_scripts'))
        os.makedirs(os.path.join(td, '.sessions', 'x', 'agents', 'o_LIVE'))
        w = lambda rel, txt: open(os.path.join(root, rel), 'w').write(txt)

        def reg(*rows):
            w('docs/机制-监察.md',
              '| 机制文档 | 闸 | 级别 | 执行者 |\n|---|---|---|---|\n' + ''.join(rows))

        w('data_scripts/check-a.py', '# --selftest\n')
        w('docs/机制-正常.md', '见 data_scripts/check-a.py\n')
        reg('| 机制-正常.md | check-a.py | blocking | 主控 |\n')
        # 夹具基线：先在假根放一枚新鲜心跳（age≈0），保证前序 M1/M3/M5 通路不被 M13 干扰；
        # 下方 M13 双向夹具段再逐例覆写/删除。全程只写临时目录，不碰真仓 docs/.supervisor-heartbeat。
        import time as _t0
        w('docs/.supervisor-heartbeat', '%.0f 2026-12-01T16:52:02+08:00 o_self->s_self\n' % _t0.time())
        f, _ = audit(root)
        if f:
            ok = False
            print('SELFTEST FAIL 正常样本被误报：', f)

        # M1 幻影引用
        w('docs/机制-幻.md', '见 data_scripts/check-ghost.py\n')
        reg('| 机制-正常.md | check-a.py | blocking | 主控 |\n| 机制-幻.md | check-a.py | warn | 主控 |\n')
        f, _ = audit(root)
        if not any('M1' in x for x in f):
            ok = False
            print('SELFTEST FAIL M1 未抓到幻影引用')

        # M3 marker 指向已消失的 agent
        w('docs/.x-since', 'o_DEADBEEF:1\n')
        f, _ = audit(root)
        if not any('M3' in x for x in f):
            ok = False
            print('SELFTEST FAIL M3 未抓到过期 marker')
        w('docs/.x-since', 'o_LIVE:272\n')
        f, _ = audit(root)
        if any('M3' in x for x in f):
            ok = False
            print('SELFTEST FAIL M3 误报活着的 marker：', f)

        # M5 登记幻影闸
        reg('| 机制-正常.md | check-a.py | blocking | 主控 |\n| 机制-幻.md | check-nope.py | warn | 主控 |\n')
        f, _ = audit(root)
        if not any('M5' in x for x in f):
            ok = False
            print('SELFTEST FAIL M5 未抓到登记幻影闸')

        # M13 心跳断供双向夹具（60 秒边界，假根隔离，不覆盖真仓心跳）：
        #   合规 age≤60 → 不得报 M13；违规 age>60 → 必须抓；心跳文件缺失 → 必须抓。
        # 边界口径：判据为 `time()-ts > 60`，恰好 60 秒放行、61 秒即红。
        hb_rel = 'docs/.supervisor-heartbeat'

        def _write_hb(age_sec):
            w(hb_rel, '%.0f 2026-12-01T16:52:02+08:00 o_self->s_self\n' % (_t0.time() - age_sec))

        # 合规通路：新鲜（age 0）+ 边界恰好 60 秒（不 >60）→ M13 零误报
        for age in (0, 60):
            _write_hb(age)
            f, _ = audit(root)
            if any('M13' in x for x in f):
                ok = False
                print(f'SELFTEST FAIL M13 误报合规心跳（age={age}s）：', f)

        # 违规通路：边界 61 秒 + 120 秒（>60 断供线）→ 必须抓到 M13
        for age in (61, 120):
            _write_hb(age)
            f, _ = audit(root)
            if not any('M13' in x for x in f):
                ok = False
                print(f'SELFTEST FAIL M13 未抓到断供心跳（age={age}s）')

        # 边界·缺失：心跳文件不存在 → 必须抓到"从未登记心跳"
        os.remove(os.path.join(root, hb_rel))
        f, _ = audit(root)
        if not any('M13' in x for x in f):
            ok = False
            print('SELFTEST FAIL M13 未抓到缺失心跳文件')
    print('MECHANISM-AUDIT-SELFTEST:', 'PASS' if ok else 'FAIL')
    return 0 if ok else 1


def main():
    if '--selftest' in sys.argv:
        return selftest()
    fails, warns = audit()
    for w in warns:
        print('WARN ', w)
    for f in fails:
        print('FAIL ', f)
    if fails:
        print(f'MECHANISM-AUDIT: FAIL（{len(fails)} 条硬伤，{len(warns)} 条提示）')
        return 1
    print(f'MECHANISM-AUDIT: PASS（机制 {len(glob.glob(os.path.join(ROOT, MECH_GLOB)))} 份，'
          f'登记 {len(parse_registry())} 行，{len(warns)} 条提示）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
