#!/usr/bin/env python3
"""门禁 ⑯ 台账新鲜度守卫（2026-11-24 并发机制空转事故复盘产物）。

背景：规则停在"文档 + 脚本"层，没有接进"派单动作"链路——create_agent 之后
没人登记台账，门禁又只读台账，于是 ⑥/⑨ 每次必过，并发约束被架空。
本脚本把"派单即登记"变成机械判据：

  FAIL 条件（退出码 1）：
    ① HEAD 提交时间比台账 mtime 新 > 60 分钟 → 有提交/派单但台账未登记；
    ② 台账 `在飞` 行数 > 5 → 超并发硬上限（硬顶 8 档也只允许 ≤8，这里按
       满编 5 基线判，超限先红，档位放宽由 ⑨ 读 `docs/并发档位.md` 复核）。
  WARN 条件（退出码 0，仅提示）：
    ③ 台账里没有任何今年今日行 → 当日尚未派单/登记，提示核对。

为什么新鲜度用 60 分钟：派单与台账回写必须在同一轮内完成；超过 1 小时
仍未登记，基本可判定登记动作被当成"事后动作"漏掉了（事故当晚台账冻结
8h45m，20+ 单零登记）。
"""
import datetime
import os
import json
import re
import shutil
import subprocess
import sys
import tempfile
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LEDGER = os.path.join(ROOT, "docs", "派单台账.md")
FRESHNESS_MINUTES = 60
HARD_CAP = 5  # 基线满编 5；档位放宽由 ⑨ 读并发档位文件复核，此处只兜底硬上限


def head_commit_ts() -> float | None:
    """HEAD 提交时间戳；git log 不可用/非零退出时返回 None。
    为什么不吞成 0.0：0.0 会让 main 跳过新鲜度比较，git 异常被静默放行（假绿⑤）。"""
    try:
        out = subprocess.run(
            ["git", "log", "-1", "--format=%ct"],
            cwd=ROOT, capture_output=True, text=True, timeout=10,
        )
        if out.returncode != 0:
            return None
        return float(out.stdout.strip())
    except Exception:
        return None


def main() -> int:
    fails: list[str] = []
    warns: list[str] = []

    if not os.path.isfile(LEDGER):
        print(f"FAIL 缺台账 docs/派单台账.md")
        return 1

    text = open(LEDGER, encoding="utf-8").read()

    # 台账 Q 号派单行（空集判据对象）；表头/正文/分隔行不计入。
    ledger_qrows = [ln for ln in text.splitlines() if re.match(r'^\s*\|\s*Q-\d+', ln)]

    # ① 新鲜度：HEAD 比台账新 >60 分钟 → FAIL
    ledger_mtime = os.path.getmtime(LEDGER)
    head_ts = head_commit_ts()
    if head_ts is None:
        # ENV（rc=3）：git log 失败属环境/输入错误——拿不到 HEAD 时间戳，新鲜度判据
        # 验不了，不能整段跳过；按环境错误记失败，不许按 EMPTY 放行。
        print("FAIL  无法读取 HEAD 提交时间（git log 执行失败），新鲜度判据无法判定")
        return 3
    if head_ts > 0:
        gap_min = (head_ts - ledger_mtime) / 60.0
        if gap_min > FRESHNESS_MINUTES:
            fails.append(
                f"HEAD 比台账新 {gap_min:.0f} 分钟（> {FRESHNESS_MINUTES}），有提交/派单未登记台账"
            )
        else:
            print(f"ok    台账新鲜度：台账 mtime 距 HEAD {gap_min:.0f} 分钟内")

    # ①b 内容对账（M-33/M-44）：mtime 只能证明"文件被动过"，证明不了"这一单登记了"。
    #     台账可被 touch 刷新而内容缺行（拿位置/时间当内容），也可内容齐全而 mtime 陈旧。
    #     判据改为身份对账：派单队列里的每个 Q 号必须在台账文本中出现。
    queue_path = os.path.join(os.path.dirname(LEDGER), '派单队列.md')
    if os.path.isfile(queue_path):
        qids = sorted(set(re.findall(r'Q-\d+', open(queue_path, encoding='utf-8').read())))
        missing = [q for q in qids if q not in text]
        # 历史欠账走棘轮基线（只在变小方向更新）：基线里的号允许暂缺，基线外缺号一律 FAIL。
        # 为什么不用"Q 号 >= 200"这类位置口径：编号是身份，阈值是位置，身份才不可伪造。
        base_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'dispatch-ledger-baseline.json')
        base = set()
        if os.path.isfile(base_path):
            base = set(json.load(open(base_path, encoding='utf-8')).get('missing', []))
            # 基线自查（M-46）：基线文件自己也能被改——若允许扩张，"新欠账"写进基线就能洗白。
            # 判据：HEAD 基线必须 ⊆ origin/main 基线（棘轮只许缩小）；无远端引用时退回上一条提交比较。
            import subprocess
            ref = None
            for cand in ('origin/main', 'HEAD~1'):
                r = subprocess.run(['git', 'show', '%s:data_scripts/dispatch-ledger-baseline.json' % cand],
                                   cwd=os.path.dirname(os.path.abspath(__file__)) + '/..',
                                   capture_output=True, text=True)
                if r.returncode == 0:
                    ref = set(json.loads(r.stdout).get('missing', [])); break
            if ref is not None and base - ref:
                fails.append('台账基线扩张 %d 条（棘轮只许缩小）：%s'
                             % (len(base - ref), '、'.join(sorted(base - ref)[:6])))
        new_missing = [q for q in missing if q not in base]
        if new_missing:
            fails.append('台账缺 %d 个队列已登记的派单号（基线外新增欠账）：%s'
                         % (len(new_missing), '、'.join(new_missing[:8])))
        else:
            print('ok    台账内容对账：队列 %d 个 Q 号均在台账内或已在历史基线（基线 %d 条待销）'
                  % (len(qids), len(base)))

    # 空集出口（rc=2 EMPTY）：台账与队列双侧均无 Q 号派单行＝本轮无可验台账记录；
    # 队列有单而台账缺登已在上方 ①b 记 FAIL，落不到此分支。空集不判 PASS（假绿），也不记失败。
    queue_qids = qids if os.path.isfile(queue_path) else []
    if not ledger_qrows and not queue_qids:
        print("EMPTY  台账/队列均无 Q 号派单行（无可验对象：本轮无派单记录可对账）")
        return 2

    # ①c 幻影路径（M-31 同族）：台账里点名的报告路径必须真实存在，否则等于"记账抵了交付"。
    phantom = []
    for line in text.splitlines():
        if not line.startswith('|') or 'docs/' not in line:
            continue
        # 在飞行点名的"未来报告"尚不存在属正常（DoD 未完），不判幻影。
        cells = [c.strip() for c in line.strip().strip('|').split('|')]
        if any(c.startswith(('🟡 在飞', '在飞')) for c in cells):
            continue
        # 标了"（预定）"的是计划产物、尚未落盘，属占位不是幻影。
        if '（预定）' in line:
            continue
        for rel in re.findall(r'docs/[^\s|），]+?\.md', line):
            base = os.path.join(os.path.dirname(LEDGER), '..')
            # 归档口径：docs/归档-治理/<name> 与 docs/<name> 视为同一份留档（2026-12-01 批量归档后
            # 台账路径仍是历史事实，不篡改；只让判据认归档落点）。
            archived = os.path.join(base, 'docs', '归档-治理', os.path.basename(rel))
            if not (os.path.isfile(os.path.join(base, rel)) or os.path.isfile(archived)):
                phantom.append(rel)
    if phantom:
        fails.append('台账点名 %d 个不存在的报告路径：%s' % (len(phantom), '、'.join(sorted(set(phantom))[:5])))
    else:
        print('ok    台账路径存在性：点名的报告均实存')

    # ② 在草稿数超硬上限 → FAIL
    # 旧判据只数台账里带"在飞"标记的行：台账不写就没有在飞，等于自己给自己开脱（M-45）。
    # 现判据以队列 RUNNING 行数为真值，台账标记数必须与之相等。
    # "在飞"判定：状态格里出现 在飞，且未终结（有"已交付/作废/DONE"的不算）。旧写死"| 在飞"会漏 🟡 前缀。
    # 只认"状态格以 在飞 打头"的行：备注里提到"在飞"的历史行不算（否则 31 条噪声）。
    ledger_marked = 0
    for line in text.splitlines():
        if not line.startswith('|'):
            continue
        cells = [c.strip() for c in line.strip().strip('|').split('|')]
        # 三种在飞前缀都认：台账实际写法混用 🔵 / 🟡 / 无前缀，只认两种会把 🔵 行漏成 0
        # （2026-11-30 实测：本台账 6 行用 🔵 在飞，判据只认 🟡，在飞数被算成 0 而队列有 1 行 RUNNING）。
        if any(c.startswith(('🔵 在飞', '🟡 在飞', '在飞')) for c in cells):
            ledger_marked += 1
    queue_running = 0
    if os.path.isfile(queue_path):
        for line in open(queue_path, encoding='utf-8').read().splitlines():
            if re.match(r'^\s*\|?\s*Q-\d+', line) and re.search(r'\|\s*RUNNING', line):
                queue_running += 1
    # 2026-12-02 口径修正：单号从 Q 体系换成 W 体系后，本门禁只在 `| Q-` 行上数在飞，
    # W 单永远算 0，于是「槽位假满」这类事故它一条都抓不到——写码线曾因此静默停摆 6 小时。
    # 现把在飞真值改为 docs/槽位账本.md：该表就是「此刻五个位子在干什么」的唯一事实源。
    # 为什么不算放宽判据：本门禁只做「两侧台账对齐」，假满（账本运行中、agent 已死）
    # 由槽位账本内的轨迹 mtime 活性判据兜，两者分工不重叠。
    # 为什么保留 Q 分支：Q 时代的历史夹具与自测走 queue 路径，改槽位源后仍能跑。
    slot_path = os.path.join(os.path.dirname(LEDGER), '槽位账本.md')
    slot_running = None
    slot_heads = 0
    if os.path.isfile(slot_path):
        slot_running = 0
        slot_lines = open(slot_path, encoding='utf-8').read().splitlines()
        # 表头张数：双表歧义判据（留痕表与活表并存），自证行据此说明读的是第几张。
        slot_heads = sum(1 for l in slot_lines
                         if l.replace(' ', '').startswith('|槽|单号|'))
        for line in slot_lines:
            if not line.startswith('|'):
                continue
            cells = [c.strip() for c in line.strip().strip('|').split('|')]
            if len(cells) >= 6 and cells[1].startswith('W'):
                if cells[5].startswith(('运行中', '派单中')):
                    slot_running += 1
    if slot_running is not None:
        # 同一本账里出现两张槽位表时，人手读会读串、机器读会双计。这里只告警不判红，
        # 因为历史留痕表允许保留行号（删行会打偏锚点），但必须提醒读表的人以首张为准。
        _heads = slot_heads
        if _heads > 1:
            warns.append('槽位账本含 %d 张槽位表，以「## 槽位表」下第一张为准（其余应为「已并入上表」留痕）' % _heads)
        if ledger_marked != slot_running:
            fails.append('在飞数不一致：台账标记 %d 条 / 槽位账本运行中 %d 格（台账必须如实反映在飞）'
                         % (ledger_marked, slot_running))
        else:
            print('ok    在飞数一致：台账 %d 条 = 槽位账本 %d 格' % (ledger_marked, slot_running))
    elif ledger_marked != queue_running:
        fails.append('在飞数不一致：台账标记 %d 条 / 队列 RUNNING %d 行（台账必须如实反映在飞）'
                     % (ledger_marked, queue_running))
    # G-08 写/查分列（2026-11-28 补齐）：台账「代理」列本身写明单型（写码/测试/截图/证据/
    # 施工图/机制 vs 验收），据此可机械分列统计 F-82 写查配比，不再只看在飞总数。
    write_kinds = ("写码", "测试", "截图", "证据", "施工图", "机制", "回贴")
    write_n = sum(1 for ln in text.splitlines()
                  if ln.startswith('| Q-') and any(k in ln for k in write_kinds))
    read_n = sum(1 for ln in text.splitlines() if ln.startswith('| Q-') and "验收" in ln)
    print(f"ok    写/查分列：写类 {write_n} 条 / 查类 {read_n} 条（比例 {write_n}:{read_n}）")

    # 2026-12-02 修：原 open_count 取 queue_running（Q 体系队列），W 体系下恒 0，
    # 屏幕打出「在飞 0 条」会让调度层误判槽位全空而重复派单——这是「假满」的镜像缺陷，危害相同。
    # 有槽位账本时以账本「运行中」格数为真值，无账本才回退队列。
    open_count = slot_running if slot_running is not None else queue_running
    # 取值自证（W322）：在飞数从哪个文件、第几张表、哪一列取、命中几行，打印到屏幕。
    # 为什么必须自证：本闸曾 open_count 取 Q 体系队列行数，W 体系下恒 0，屏幕打
    # 「在飞 0 条」误导调度层重复派单；不打印取值对象，读错来源也无人看得见。
    if slot_running is not None:
        print('SRC  在飞数取自 docs/槽位账本.md（第 1 张槽位表，共 %d 张，余为留痕）：'
              '单号列第 2 格（W 开头）/ 状态列第 6 格（运行中·派单中），命中 %d 格'
              % (slot_heads, slot_running))
    else:
        print('SRC  在飞数取自 docs/派单队列.md（槽位账本缺失时回退）：'
              '单号列（Q- 开头）/ 状态列（RUNNING），命中 %d 行' % queue_running)
    if open_count > HARD_CAP:
        fails.append(f"在飞 {open_count} 条，超硬上限 {HARD_CAP}")
    else:
        print(f"ok    在飞计数：{open_count} 条（硬上限 {HARD_CAP}）")

    # ③ 当日行缺失 → WARN 不 FAIL
    today = datetime.date.today()
    today_tokens = (today.strftime("%Y-%m-%d"), today.strftime("%m-%d"))
    if not any(tok in text for tok in today_tokens):
        warns.append(f"台账无 {today_tokens[0]} / {today_tokens[1]} 当日行（今日尚未登记派单）")

    for w in warns:
        print(f"WARN  {w}")
    for f in fails:
        print(f"FAIL  {f}")

    if fails:
        return 1
    print("PASS  台账新鲜度与在飞计数合格")
    return 0


def _write(root: str, rel: str, content: str) -> None:
    p = os.path.join(root, rel)
    if os.path.dirname(rel):
        os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, 'w', encoding='utf-8').write(content)


def selftest() -> int:
    """双向自测：台账/队列/路径齐全且新鲜 → PASS；缺台账 / 台账落后 HEAD / 幻影路径 /
    在飞数不一致 / 超硬上限 → FAIL rc=1；当日无登记行 → WARN rc=0。
    ENV 负样本：真 head_commit_ts() 在断裂环境跑 git log（非 git 目录 / git 二进制缺失）
    → 返回 None → main 判 ENV rc=3；既有夹具用 lambda 注入时间戳，从未触发该分支，本批补测。
    夹具 tempfile.mkdtemp + rmtree 自删；LEDGER 路径 / ROOT / head_commit_ts 临时接管并在 finally 还原，
    判定回调生产 main()；基线 json 走真实棘轮比对（夹具 Q 号均同时登记在台账，不触发新增欠账）。"""
    saved_ledger, saved_head, saved_root = LEDGER, head_commit_ts, ROOT
    today = datetime.date.today().isoformat()

    def _make_docs(ledger_rows: list[str], queue_rows: list[str] | None,
                   anchor_files: tuple = ()) -> str:
        tmp = tempfile.mkdtemp(prefix='dispatch-ledger-selftest-')
        docs = os.path.join(tmp, 'docs')
        os.makedirs(docs, exist_ok=True)
        _write(docs, '派单台账.md', '# 派单台账（夹具）\n' + '\n'.join(ledger_rows) + '\n')
        if queue_rows is not None:
            _write(docs, '派单队列.md', '# 派单队列（夹具）\n' + '\n'.join(queue_rows) + '\n')
        for rel in anchor_files:
            _write(docs, rel.replace('docs/', '', 1), '# 夹具锚点\n')
        return tmp

    def _run(ledger_root: str, head_ts: float) -> int:
        globals()['LEDGER'] = os.path.join(ledger_root, 'docs', '派单台账.md')
        globals()['head_commit_ts'] = lambda: head_ts
        return main()

    def _active_row(qid: str, doc: str) -> str:
        return f'| {qid} | 第三批自测 | {today} | 无 | 🟡 在飞 | 无 | {doc} |'

    def _queue_row(qid: str, doc: str) -> str:
        return (f'| {qid} | 第三批自测 | {today} 10:00 | '
                f'RUNNING（s_selftest，起始 {today} 10:00，预算 40 工具 / 15min 熔断） | 无 | {doc} |')

    anchor = 'docs/锚点/Q328-门禁自测第三批.md'

    try:
        # 好样本：台账 1 条在飞、队列 1 行 RUNNING、点名锚点实存、HEAD 旧于台账 → PASS
        good = _make_docs([_active_row('Q-328', anchor)], [_queue_row('Q-328', anchor)],
                          (anchor,))
        try:
            rc_good = _run(good, time.time() - 300)
            assert rc_good == 0, f"齐全且新鲜应 PASS，rc={rc_good}"
            print('[selftest] 好样本（台账/队列/路径一致且新鲜）PASS 通路 OK')
        finally:
            shutil.rmtree(good, ignore_errors=True)

        # 坏样本一：台账文件不存在 → 缺台账 FAIL（空集不许静默放行）
        bad1 = tempfile.mkdtemp(prefix='dispatch-ledger-selftest-noledger-')
        try:
            rc_b1 = _run(bad1, time.time() - 300)
            assert rc_b1 == 1, f"缺台账应 FAIL，rc={rc_b1}"
            print('[selftest] 坏样本一（台账文件缺失）FAIL 通路 OK')
        finally:
            shutil.rmtree(bad1, ignore_errors=True)

        # 坏样本二：HEAD 时间比台账新 >60 分钟 → 新鲜度 FAIL
        bad2 = _make_docs([_active_row('Q-328', anchor)], [_queue_row('Q-328', anchor)],
                          (anchor,))
        try:
            rc_b2 = _run(bad2, time.time() + 120 * 60)
            assert rc_b2 == 1, f"台账落后 HEAD 应 FAIL，rc={rc_b2}"
            print('[selftest] 坏样本二（HEAD 比台账新 >60 分钟）新鲜度 FAIL 通路 OK')
        finally:
            shutil.rmtree(bad2, ignore_errors=True)

        # 坏样本三：非在飞行点名不存在的 docs 报告 → 幻影路径 FAIL
        bad3 = _make_docs([f'| Q-329 | 幻影单 | {today} | 无 | 🔵 待派 | 无 | docs/no-such.md |'], None)
        try:
            rc_b3 = _run(bad3, time.time() - 300)
            assert rc_b3 == 1, f"幻影路径应 FAIL，rc={rc_b3}"
            print('[selftest] 坏样本三（台账点名不存在的报告路径）幻影 FAIL 通路 OK')
        finally:
            shutil.rmtree(bad3, ignore_errors=True)

        # 坏样本四：台账标记 1 条在飞、队列无 RUNNING → 在飞数不一致 FAIL
        bad4 = _make_docs([_active_row('Q-328', anchor)], None, (anchor,))
        try:
            rc_b4 = _run(bad4, time.time() - 300)
            assert rc_b4 == 1, f"在飞数不一致应 FAIL，rc={rc_b4}"
            print('[selftest] 坏样本四（台账在飞与队列 RUNNING 数不符）计数 FAIL 通路 OK')
        finally:
            shutil.rmtree(bad4, ignore_errors=True)

        # 坏样本五：队列 6 行 RUNNING、台账 6 条在飞，超硬上限 5 → FAIL
        qids = [f'Q-{n}' for n in range(328, 334)]
        rows_l = [_active_row(q, anchor) for q in qids]
        rows_q = [_queue_row(q, anchor) for q in qids]
        bad5 = _make_docs(rows_l, rows_q, (anchor,))
        try:
            rc_b5 = _run(bad5, time.time() - 300)
            assert rc_b5 == 1, f"超硬上限应 FAIL，rc={rc_b5}"
            print('[selftest] 坏样本五（在飞 6 条超硬上限 5）超限 FAIL 通路 OK')
        finally:
            shutil.rmtree(bad5, ignore_errors=True)

        # WARN 通路：台账无今日行 → 当日未登记提示，rc=0
        warn = _make_docs([f'| Q-328 | 历史单 | 2000-01-01 | 无 | ✅ 已收口 | 无 | {anchor} |'],
                          None, (anchor,))
        try:
            rc_warn = _run(warn, time.time() - 300)
            assert rc_warn == 0, f"当日无登记仅 WARN 应 rc=0，rc={rc_warn}"
            print('[selftest] WARN 通路（台账无今日行）提示通路 OK')
        finally:
            shutil.rmtree(warn, ignore_errors=True)

        # EMPTY 通路：台账无 Q 号派单行、队列文件也缺失 → 双侧空集，本轮无可验记录，rc=2。
        # 反向边界：队列有单而台账缺登属 ①b FAIL（坏样本三/四已覆盖 rc=1），不落此空集出口。
        empty = _make_docs([], None)
        try:
            rc_empty = _run(empty, time.time() - 300)
            assert rc_empty == 2, f"台账/队列双侧空集应 EMPTY rc=2，rc={rc_empty}"
            print('[selftest] EMPTY 通路（台账/队列均无 Q 号行）空集 rc=2 出口 OK')
        finally:
            shutil.rmtree(empty, ignore_errors=True)

        # ENV 负样本一：保留生产 head_commit_ts() 不做 lambda 注入，把 ROOT 指向非 git 临时目录，
        # git log 非零退出 → 函数返回 None → main 的 head_ts is None 分支判 ENV rc=3。
        # 既有夹具全部注入了 lambda 时间戳，这条 git 断裂通路此前从未被机器跑到。
        env1 = tempfile.mkdtemp(prefix='dispatch-ledger-env1-')
        try:
            edocs = os.path.join(env1, 'docs')
            os.makedirs(edocs, exist_ok=True)
            _write(edocs, '派单台账.md', '# 派单台账（ENV 夹具一）\n')
            # 前置 _run 夹具已把全局 head_commit_ts 换成 lambda；这里先还原生产函数，
            # 才能让真 git log 断裂通路被跑到（否则 lambda 直接返回时间戳，ENV 分支永远不触发）。
            globals()['head_commit_ts'] = saved_head
            globals()['LEDGER'] = os.path.join(edocs, '派单台账.md')
            globals()['ROOT'] = env1
            rc_env1 = main()
            assert rc_env1 == 3, f"git log 非零退出应走 ENV rc=3，rc={rc_env1}"
            print('[selftest] ENV 负样本一（非 git 目录 git log 失败）环境错误通路 OK')
        finally:
            shutil.rmtree(env1, ignore_errors=True)

        # ENV 负样本二：PATH 只含空目录、找不到 git 二进制 → head_commit_ts() 内 subprocess.run
        # 抛 FileNotFoundError，被 except Exception 兜成 None → 同样判 ENV rc=3（异常兜底分支）。
        env2 = tempfile.mkdtemp(prefix='dispatch-ledger-env2-')
        try:
            edocs = os.path.join(env2, 'docs')
            os.makedirs(edocs, exist_ok=True)
            _write(edocs, '派单台账.md', '# 派单台账（ENV 夹具二）\n')
            no_git_bin = os.path.join(env2, 'empty-bin')
            os.makedirs(no_git_bin, exist_ok=True)
            saved_path = os.environ.get('PATH', '')
            os.environ['PATH'] = no_git_bin
            try:
                globals()['head_commit_ts'] = saved_head
                globals()['LEDGER'] = os.path.join(edocs, '派单台账.md')
                globals()['ROOT'] = env2
                rc_env2 = main()
                assert rc_env2 == 3, f"git 不可执行应走 ENV rc=3，rc={rc_env2}"
                print('[selftest] ENV 负样本二（git 二进制缺失/不可执行）异常兜底通路 OK')
            finally:
                os.environ['PATH'] = saved_path
        finally:
            shutil.rmtree(env2, ignore_errors=True)
    finally:
        globals()['LEDGER'] = saved_ledger
        globals()['head_commit_ts'] = saved_head
        globals()['ROOT'] = saved_root

    print('[selftest] 夹具已自删，双向自测通过。')
    return 0


if __name__ == "__main__":
    if '--selftest' in sys.argv:
        sys.exit(selftest())
    sys.exit(main())
