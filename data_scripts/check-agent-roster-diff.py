#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Q-864 调度登记反向差集闸（只读，2026-12-01 立）。

缺口（队列 Q-864 原文）：现有 ㊹/㉗/队列存活闸只做两个正向方向——
  ① 在册 DONE/RUNNING → 轨迹目录存活（死单巡检）；
  ② 零工具调用代理 → 存活台账留档（跑题守卫）。
缺**反向**方向：某代理工具调用活跃，却既没进队列 RUNNING、也没进台账在飞，
并发计数与在册对账都看不见它。本闸补这个方向。

判据（只有一条，故意做窄，避免假红）：
  扫 `<agents_dir>/s_*/system/trajectory.jsonl`，取 mtime 在 `--window-min`
  （默认 30）分钟内的 `s_` 前缀代理，统计工具调用数；与
  `docs/派单队列.md`（RUNNING 行内 id）+ `docs/派单台账.md`（在飞行内 id）
  求在册集合；差集 = 活跃 s_ 代理 − 在册 id − {常驻监察位} − {o_ 前缀主控}。
  差集内 tools>0 者逐个 FAIL 点名；tools=0 的空轨迹代理不计本闸（归 ㉗ 跑题守卫）。

排除口径：
  - 常驻监察位 `s_000vs16A0h6`：跨棒复用、不计在飞槽，任何状态下都不点名；
  - `o_` 前缀主控：扫描 glob 只取 `s_*`，主控目录天然不进候选集；
  - 台账「常驻 / 待回排 / 完成 / DONE / 收口 / 作废」行不算在飞，其 id 不入在册集
    （反例：Q-868 验收代理 s_000vjtmuPKa 已收口，若按全文取 id 会被错误豁免）。

只读边界：本脚本不写 docs/、不碰 git；`--selftest` 只写系统临时目录，跑完即删。
退出码：0 = PASS（或 SKIP 判不了）；1 = 差集内存在未登记且活跃的代理。
"""
import argparse
import glob
import json
import os
import re
import shutil
import sys
import tempfile
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
QUEUE_REL = "docs/派单队列.md"
LEDGER_REL = "docs/派单台账.md"

DEFAULT_AGENTS_DIR = (
    "/home/user/.doubao/agent_mode/workspace/.sessions/"
    "38454122521460994/agents"
)
# 常驻监察位：跨棒复用、不计在飞槽（docs/派单台账.md Q-854 行）
SUPERVISOR_ID = "s_000vs16A0h6"

ID_RE = re.compile(r"s_[0-9A-Za-z]{6,}")
# 「验收在飞 / 独立验收在飞 / Q-xxx 在飞」：在飞方是验收代理，不是本行写码代理。
ACCEPT_INFLIGHT_RE = re.compile(r"验收.{0,24}在飞|Q-\d+.{0,24}在飞")
# 状态归一顺序对齐既有 check-queue-ledger.norm_ledger_status（在飞优先，收口词次之）。
VOID_MARK = ("作废",)
CLOSED_MARK = ("已收口", "已完成", "已落地", "已提交", "已交付", "DONE",
               "收口", "完成", "常驻", "待回排", "待派", "待核查", "待验",
               "有条件通过")


def parse_args(argv):
    ap = argparse.ArgumentParser(description="Q-864 在册↔活跃反向差集闸")
    ap.add_argument("--agents-dir", default=None,
                    help="代理轨迹根目录；默认取环境变量 ROSTER_AGENTS_DIR，再缺省取内置会话路径")
    ap.add_argument("--window-min", type=float, default=30.0,
                    help="活跃窗：轨迹 mtime 在最近 N 分钟内计入候选（默认 30）")
    ap.add_argument("--selftest", action="store_true", help="双向夹具自测，跑完即删临时目录")
    return ap.parse_args(argv)


# ---------- 在册集合：队列 RUNNING + 台账在飞 ----------

def _cells(line):
    return [c.strip() for c in line.strip().strip("|").split("|")]


def _is_inflight(status_cell):
    """台账状态列归一：仅「在飞/RUNNING」判在飞，其余（含 OTHER）一律不注册。

    顺序对齐 check-queue-ledger.norm_ledger_status：作废 → 在飞 → 收口/待派 → OTHER。
    只认状态列开头的在飞标记，或「验收/Q-xxx 在飞」这类限定在飞；正文 prose 里的
    「在飞补登 / 复验单在飞」不算（防已收口行被误注册成在飞）。识别不出状态词的行
    不强行猜成在飞（保守方向：宁可漏注册被本闸点名为 FAIL，也不假绿）。
    """
    if not status_cell:
        return False
    if any(m in status_cell for m in VOID_MARK):
        return False
    t = status_cell.strip()
    head = t.lstrip("🟡✅⭐⭐· \t")
    upper = t.upper()
    if head.startswith("在飞") or upper.startswith("RUNNING"):
        return True
    if ACCEPT_INFLIGHT_RE.search(t):
        return True
    if any(m in t or m in upper for m in CLOSED_MARK):
        return False
    return False


def registered_ids(queue_path, ledger_path):
    """返回在册 id 集合（队列 RUNNING 行 ∪ 台账在飞行）。"""
    ids = set()

    if os.path.isfile(queue_path):
        in_history = False
        with open(queue_path, encoding="utf-8") as fh:
            for line in fh:
                # M-01：「历史追加账」小节为早期 4 列留档，不参与状态机解析。
                if line.startswith("##") and "历史追加账" in line:
                    in_history = True
                    continue
                # 其他小节标题 = 历史段已收尾，latch 复位回主表解析（双保险）。
                if line.startswith("##"):
                    in_history = False
                if not line.lstrip().startswith("|"):
                    continue
                cells = _cells(line)
                # Q-864-L1：历史小节内出现非 4 列表行 = 主表续段回归。真实队列
                # 历史段后无新标题、主表行直接续到 EOF；latch 若不解除，续段
                # RUNNING 行整段漏入不了在册集，只登队列未登台账的活跃代理会被
                # 假红点名为"未登记差集"。历史 4 列留档行仍留在 latch 内不计。
                if in_history and len(cells) != 4:
                    in_history = False
                if in_history:
                    continue
                if len(cells) < 4:
                    continue
                # 队列 6 列：序号｜标题｜创建时间｜状态｜依赖｜文件域/判据锚
                if "RUNNING" in cells[3].upper():
                    ids |= set(ID_RE.findall(line))

    if os.path.isfile(ledger_path):
        with open(ledger_path, encoding="utf-8") as fh:
            for line in fh:
                if not line.lstrip().startswith("|"):
                    continue
                cells = _cells(line)
                if len(cells) < 4:
                    continue
                # 台账 7 列：缺陷｜写码代理｜文件域｜状态｜独立验收代理｜验收产物｜级别
                if not _is_inflight(cells[3]):
                    continue
                # 「验收在飞」行的在飞方是验收代理：只取验收列 id，
                # 不把本行已收口的写码 id 混进在册集；普通在飞行取写码+验收两列。
                if ACCEPT_INFLIGHT_RE.search(cells[3]):
                    source = cells[4] if len(cells) > 4 else ""
                else:
                    source = " ".join(cells[1:5])
                ids |= set(ID_RE.findall(source))

    return ids


# ---------- 活跃候选：近窗 s_ 代理 + 工具调用数 ----------

def read_rows(traj_path):
    rows = []
    try:
        with open(traj_path, encoding="utf-8") as fh:
            for line in fh:
                line = line.strip()
                if not line:
                    continue
                try:
                    rows.append(json.loads(line))
                except json.JSONDecodeError:
                    continue
    except FileNotFoundError:
        pass
    return rows


def tool_count(rows):
    """工具调用数：优先 role=="tool" 回执行数；轨迹未落回执时退回 assistant tool_calls。

    两种标记任一 >0 即视为活跃（口径同任务书：`role: tool` 或 tool_use 计数）。
    """
    tool_rows = sum(1 for r in rows if r.get("role") == "tool")
    call_calls = 0
    for r in rows:
        calls = r.get("tool_calls") or []
        if isinstance(calls, list):
            call_calls += len(calls)
    return tool_rows if tool_rows > 0 else call_calls


def scan_active(agents_dir, window_min):
    """返回 {agent_id: tools}：近窗内有轨迹的 s_ 代理（含 tools=0 的空轨迹，由上层筛）。"""
    active = {}
    cutoff = time.time() - window_min * 60.0
    for traj in sorted(glob.glob(os.path.join(agents_dir, "s_*", "system",
                                              "trajectory.jsonl"))):
        agent_id = os.path.basename(os.path.dirname(os.path.dirname(traj)))
        # 监察位保留在候选集里，交给 evaluate 按排除口径豁免并计数；
        # o_ 主控由 glob `s_*` 天然挡在候选集外。
        if os.path.getmtime(traj) >= cutoff:
            active[agent_id] = tool_count(read_rows(traj))
    return active


# ---------- 主判定 ----------

def evaluate(agents_dir, queue_path, ledger_path, window_min):
    """返回 (fails, active, registered, excluded_supervisor)。"""
    registered = registered_ids(queue_path, ledger_path)
    active = scan_active(agents_dir, window_min)

    fails = []
    excluded = 0
    for agent_id, tools in sorted(active.items()):
        if agent_id in registered:
            continue
        if agent_id == SUPERVISOR_ID:
            excluded += 1
            continue
        if tools > 0:
            fails.append((agent_id, tools))
    return fails, active, registered, excluded


def run(argv):
    args = parse_args(argv)
    if args.selftest:
        return selftest()

    agents_dir = args.agents_dir or os.environ.get("ROSTER_AGENTS_DIR") \
        or DEFAULT_AGENTS_DIR
    queue_path = os.path.join(ROOT, QUEUE_REL)
    ledger_path = os.path.join(ROOT, LEDGER_REL)

    if not os.path.isdir(agents_dir):
        print("ROSTER-DIFF: SKIP（无 agents 目录 %s，本环境无子代理轨迹，不判）"
              % agents_dir)
        return 0
    if not (os.path.isfile(queue_path) and os.path.isfile(ledger_path)):
        print("ROSTER-DIFF: SKIP（队列/台账缺失：%s / %s，在册集无法建立，不判噪声红）"
              % (QUEUE_REL, LEDGER_REL))
        return 0

    fails, active, registered, excluded = evaluate(
        agents_dir, queue_path, ledger_path, args.window_min)

    print("ROSTER-DIFF agents_dir=%s window=%.0fmin active_s=%d registered=%d "
          "excluded_supervisor=%d"
          % (agents_dir, args.window_min, len(active), len(registered), excluded))
    for agent_id, tools in fails:
        print("  FAIL %s tools=%d（队列 RUNNING 与台账在飞均无此 id；"
              "若已收口请回写台账，若在跑请补登队列）" % (agent_id, tools))

    if fails:
        print("ROSTER-DIFF: FAIL（差集内未登记且活跃代理 %d 个：%s）"
              % (len(fails), ", ".join(i for i, _ in fails)))
        return 1
    print("ROSTER-DIFF: PASS（近窗活跃 s_ 代理 %d 个全部在册；监察位/主控已排除）"
          % len(active))
    return 0


# ---------- 双向自测：坏样本必红、好样本必绿、排除位必豁免 ----------

def _write_fixture_agent(base, agent_id, tool_rows, tool_calls=0, age_min=0):
    """造一个夹具代理轨迹；tool_rows 条 role=tool 回执，tool_calls 条 assistant 调用。"""
    adir = os.path.join(base, agent_id, "system")
    os.makedirs(adir, exist_ok=True)
    traj = os.path.join(adir, "trajectory.jsonl")
    lines = []
    if tool_calls:
        calls = [{"id": "c%d" % i, "type": "function",
                  "function": {"name": "Bash", "arguments": {}}}
                 for i in range(tool_calls)]
        lines.append(json.dumps({"role": "assistant", "content": "",
                                "tool_calls": calls}, ensure_ascii=False))
    for _ in range(tool_rows):
        lines.append(json.dumps({"role": "tool", "content": "ok"},
                                ensure_ascii=False))
    with open(traj, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")
    if age_min:
        old = time.time() - age_min * 60.0
        os.utime(traj, (old, old))


def selftest():
    tmp = tempfile.mkdtemp(prefix="roster-diff-")
    ok = True
    try:
        agents = os.path.join(tmp, "agents")
        docs = os.path.join(tmp, "docs")
        os.makedirs(docs)

        # 坏样本：活跃、tools>0，队列/台账均无登记 → 必 FAIL 点名
        _write_fixture_agent(agents, "s_BAD00000001", tool_rows=2)
        # 好样本 1：队列 RUNNING 在册 → 必豁免
        _write_fixture_agent(agents, "s_QUEUED00002", tool_rows=1)
        # 好样本 2：台账在飞在册 → 必豁免
        _write_fixture_agent(agents, "s_LEDGER00003", tool_rows=3)
        # 好样本 3：历史追加账段之后回归的主表续段 RUNNING 在册 → 必豁免（Q-864-L1）
        _write_fixture_agent(agents, "s_RESUME00015", tool_rows=1)
        # 排除位 1：常驻监察位，tools 再多也不点名
        _write_fixture_agent(agents, SUPERVISOR_ID, tool_rows=420)
        # 排除位 2：主控 o_ 前缀，glob 不扫
        _write_fixture_agent(agents, "o_000MASTER001", tool_rows=5)
        # 边界：近窗外的老轨迹 → 不进候选
        _write_fixture_agent(agents, "s_STALE0000004", tool_rows=9, age_min=120)
        # 边界：在册外但 tools=0 的空轨迹 → 归 ㉗ 守卫，本闸不点名
        _write_fixture_agent(agents, "s_IDLE0000005", tool_rows=0)

        queue = os.path.join(docs, "派单队列.md")
        with open(queue, "w", encoding="utf-8") as fh:
            fh.write("| 序号 | 标题 | 创建时间 | 状态 | 依赖 | 域 |\n"
                     "|---|---|---|---|---|---|\n"
                     "| Q-T1 | x | t | RUNNING（s_QUEUED00002） | - | - |\n"
                     "| Q-T2 | y | t | DONE（s_CLOSED000009） | - | - |\n"
                     "## 历史追加账（不参与状态机解析）\n"
                     "| Q-H1 | h | 旧 | RUNNING（s_HISTORY00010） |\n"
                     "\n"
                     "| Q-T3 | z | t | RUNNING（s_RESUME00015） | - | - |\n")
        ledger = os.path.join(docs, "派单台账.md")
        with open(ledger, "w", encoding="utf-8") as fh:
            fh.write("| 缺陷 | 写码代理 | 域 | 状态 | 验收代理 | 产物 | 级别 |\n"
                     "|---|---|---|---|---|---|---|\n"
                     "| L-T1 | s_LEDGER00003 | - | 🟡 在飞 | 待派 | — | P1 |\n"
                     "| L-T2 | s_CLOSED000009 | - | ✅ DONE（收口） | — | — | L1 |\n"
                     "| L-T3 | s_DELIVER00011 | - | ✅ 已交付待验 | 待派 | — | L1 |\n"
                     "| L-T4 | s_DELIV00012 | - | ✅ 已交付（验收 s_ACCEPT00013 在飞） | "
                     "s_ACCEPT00013 | — | L1 |\n"
                     "| L-T5 | s_PROSE00014 | - | ✅ 已交付（在飞补登完成） | 待派 | — | L1 |\n")

        fails, active, registered, excluded = evaluate(
            agents, queue, ledger, window_min=30)
        fail_ids = {i for i, _ in fails}

        cases = [
            ("坏样本-未登记活跃必红", "s_BAD00000001" in fail_ids),
            ("好样本-队列在册必绿", "s_QUEUED00002" not in fail_ids),
            ("好样本-台账在飞必绿", "s_LEDGER00003" not in fail_ids),
            ("排除-监察位必豁免", SUPERVISOR_ID not in fail_ids and excluded == 1),
            ("排除-主控o_前缀不扫描", "o_000MASTER001" not in fail_ids
             and "o_000MASTER001" not in active),
            ("边界-超窗老轨迹不入选", "s_STALE0000004" not in active),
            ("边界-在册外空轨迹不点名", "s_IDLE0000005" not in fail_ids),
            ("在册集-收口行id不混入", "s_CLOSED000009" not in registered),
            ("在册集-已交付待验行不混入", "s_DELIVER00011" not in registered),
            ("在册集-队列历史追加账不解析", "s_HISTORY00010" not in registered),
            ("在册集-历史后主表续段RUNNING计入", "s_RESUME00015" in registered),
            ("续段在册代理不被假红点名", "s_RESUME00015" not in fail_ids),
            ("在册集-验收在飞行写码id不混入", "s_DELIV00012" not in registered),
            ("在册集-验收在飞行验收id在册", "s_ACCEPT00013" in registered),
            ("在册集-正文prose在飞不算在册", "s_PROSE00014" not in registered),
        ]
        for name, passed in cases:
            print("  selftest %-24s %s" % (name, "OK" if passed else "BROKEN"))
            ok = ok and passed
    finally:
        shutil.rmtree(tmp, ignore_errors=True)

    print("ROSTER-DIFF-SELFTEST: %s" % ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(run(sys.argv[1:]))
