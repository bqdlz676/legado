#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""队列存活机检（F-118，2026-11-30 立）。

为什么：2026-11-30 00:4x 沙箱重建，上一棒派出的 5 个子代理全部死亡，但
`docs/派单队列.md` 里 5 行仍是 RUNNING。后果是机械门禁 ⑨（并发上限）与
⑯（台账新鲜度）把「死单」当「在飞」计数，报「在飞 9 超限」，调度层看到的是
假饱和——既不敢派新单，又查不出谁在跑。人工对账（Q-627）只能治这一次，
本脚本治复发。

判据（只有一条，故意做窄，避免假红）：
  队列里每一条 RUNNING 行，必须能解析出至少一个子代理 id（形如 s_XXXXXXXXXXX），
  且该 id 的轨迹目录 `<agents_root>/<id>/system` 必须存在。

适用条件：
  - 仅当能定位到 agents_root（默认取 `~/.doubao/agent_mode/workspace/.sessions/*/agents`
    中最近修改的一个）时才判；定位不到或队列文件缺失一律输出 UNKNOWN 并以 rc=2
    退出（CI 容器里没有 .sessions，判不了既不报红也不冒充 PASS）。
  - RUNNING 行若压根没写 agent id（占位符如 s_待回填 / TBD / 无），判 FAIL：这种行
    无法证明有人在跑，与死单等价。

退出码：0 = 无死单（或 SKIP）；1 = 有死单/无 id 的 RUNNING 行。
"""
import os
import re
import sys
import glob

QUEUE = "docs/派单队列.md"
AGENTS_GLOB = os.path.expanduser(
    "~/.doubao/agent_mode/workspace/.sessions/*/agents"
)
ID_RE = re.compile(r"s_[A-Za-z0-9]{6,}")
ROW_RE = re.compile(r"^\|\s*(Q-\d+)\s*\|")
STATUS_RE = re.compile(r"\|\s*(PENDING|RUNNING|DONE|BLOCKED)[^|]*\|")


def find_agents_root():
    cands = [d for d in glob.glob(AGENTS_GLOB) if os.path.isdir(d)]
    if not cands:
        return None
    return max(cands, key=lambda d: os.path.getmtime(d))


def scan(queue_path, agents_root):
    """返回 (running_rows, dead, noid)。每项为 dict。"""
    running, dead, noid = [], [], []
    with open(queue_path, encoding="utf-8") as fh:
        for lineno, line in enumerate(fh, 1):
            m = ROW_RE.match(line)
            if not m:
                continue
            # 状态列：取该行第 4 个竖线字段（序号|标题|创建时间|状态|依赖|域）
            cells = [c.strip() for c in line.strip().strip("|").split("|")]
            if len(cells) < 4:
                continue
            status_cell = cells[3]
            if not status_cell.startswith("RUNNING"):
                continue
            qid = m.group(1)
            ids = ID_RE.findall(status_cell)
            rec = {"qid": qid, "line": lineno, "ids": ids, "cell": status_cell}
            running.append(rec)
            if not ids:
                noid.append(rec)
                continue
            missing = [
                i
                for i in ids
                if not os.path.isdir(os.path.join(agents_root, i, "system"))
            ]
            # 一行写多个 id 时，只要有一个活着就算这行有人跑（同域串行多件的写法）
            if len(missing) == len(ids):
                dead.append(dict(rec, missing=missing))
    return running, dead, noid


def main(argv):
    if "--selftest" in argv:
        return selftest()
    queue_path = QUEUE
    if not os.path.isfile(queue_path):
        print("QUEUE-LIVENESS: UNKNOWN（无队列文件 %s，在册 RUNNING 行无法核对，不判也不冒充 PASS）" % queue_path)
        return 2
    agents_root = find_agents_root()
    if agents_root is None:
        print("QUEUE-LIVENESS: UNKNOWN（定位不到 .sessions/*/agents，本环境无子代理轨迹，无法判定）")
        return 2

    running, dead, noid = scan(queue_path, agents_root)
    print("QUEUE-LIVENESS agents_root=%s" % agents_root)
    print("RUNNING 行 %d 条（其中无 agent id %d 条 / 全组 id 已死 %d 条）"
          % (len(running), len(noid), len(dead)))
    for r in noid:
        print("  FAIL %s (%s:%d) 状态列无 agent id：%s"
              % (r["qid"], queue_path, r["line"], r["cell"][:60]))
    for r in dead:
        print("  FAIL %s (%s:%d) 子代理已不存在：%s"
              % (r["qid"], queue_path, r["line"], ",".join(r["missing"])))
    if dead or noid:
        print("QUEUE-LIVENESS: FAIL（死单 %d + 无id %d；须逐条判重派或作废，禁挂死状态）"
              % (len(dead), len(noid)))
        return 1
    print("QUEUE-LIVENESS: PASS（%d 条 RUNNING 全部有活体子代理）" % len(running))
    return 0


def selftest():
    """双向自测：坏样本必红、好样本必绿，各用独立夹具、跑完即删。"""
    import tempfile
    import shutil

    ok = True
    tmp = tempfile.mkdtemp(prefix="qlv-")
    try:
        agents = os.path.join(tmp, "agents")
        os.makedirs(os.path.join(agents, "s_ALIVE000000", "system"))
        hdr = "| 序号 | 标题 | 创建时间 | 状态 | 依赖 | 域 |\n|---|---|---|---|---|---|\n"

        # 坏样本 1：RUNNING 但 agent id 不存在
        bad1 = os.path.join(tmp, "bad1.md")
        with open(bad1, "w", encoding="utf-8") as fh:
            fh.write(hdr + "| Q-1 | x | t | RUNNING（s_DEAD000000） | - | - |\n")
        # 坏样本 2：RUNNING 但状态列无 id
        bad2 = os.path.join(tmp, "bad2.md")
        with open(bad2, "w", encoding="utf-8") as fh:
            fh.write(hdr + "| Q-2 | x | t | RUNNING（s_待回填） | - | - |\n")
        # 好样本：RUNNING 且 id 存在；另含一条 DONE 不得被判
        good = os.path.join(tmp, "good.md")
        with open(good, "w", encoding="utf-8") as fh:
            fh.write(hdr
                     + "| Q-3 | x | t | RUNNING（s_ALIVE000000） | - | - |\n"
                     + "| Q-4 | y | t | DONE（s_GONE000000） | - | - |\n")

        r1 = scan(bad1, agents)
        r2 = scan(bad2, agents)
        r3 = scan(good, agents)
        cases = [
            ("坏样本-死id必红", len(r1[1]) == 1 and len(r1[2]) == 0),
            ("坏样本-无id必红", len(r2[2]) == 1),
            ("好样本-活id必绿", len(r3[1]) == 0 and len(r3[2]) == 0 and len(r3[0]) == 1),
        ]
        for name, passed in cases:
            print("  selftest %-16s %s" % (name, "OK" if passed else "BROKEN"))
            ok = ok and passed
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    print("QUEUE-LIVENESS-SELFTEST: %s" % ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
