#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""各线成果汇总采集器。

为什么是"采集"而不是"汇报"：让人报进度，报的是他记得的、想让你看见的；从 git 与文件事实里抽，
抽的是他真的写进去的。所以这里只读四类事实，不接受任何人工填的数字：
  1) docs/计划/*.md   —— 节点数与已勾数（`N-xxx` 开头为节点，带 ✔ 为已勾）
  2) docs/wins/*.md   —— 成果行数（`- ` 开头且带 sha 或路径的行算一条有效行）
  3) docs/计划/覆盖对账.md —— 36 行覆盖状态三分（已覆盖/未覆盖/无人）
  4) git 分支          —— 本线分支 HEAD 与提交标题

为什么不做全仓扫描：本仓 5.8 万条目，`find .` 与无路径 grep 会把 2 核顶死（2026-12-07 已出过事故）。
这里只 glob 三四个目录共几十个文件，读完即退，不常驻。

为什么不给百分比：百分比会掩盖"还差哪几件"。这里只报计数（已勾 n / 共 m）与布尔（CI 绿红/未知），
差哪件去看计划文件本身，对账表指到件号。

用法：
  python3 data_scripts/collect-wins.py            # 打印汇总
  python3 data_scripts/collect-wins.py --write    # 同时写 docs/汇总-各线进度.md
"""

import glob
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PLAN_DIR = os.path.join(ROOT, "docs", "计划")
WINS_DIR = os.path.join(ROOT, "docs", "wins")
RECON = os.path.join(PLAN_DIR, "覆盖对账.md")
OUT = os.path.join(ROOT, "docs", "汇总-各线进度.md")

SKIP_PLANS = {"00-长计划模板.md", "覆盖对账.md"}
NODE_RE = re.compile(r"^\s*(?:[-|]\s*)?(N-\d+)")
DONE_MARK = "\u2714"          # ✔
ANCHOR_RE = re.compile(r"\b[0-9a-f]{7,40}\b|/|\.kt|\.md|\.json")


def read(path):
    try:
        with open(path, "r", encoding="utf-8") as f:
            return f.read()
    except OSError:
        return ""


def plan_stats():
    rows = []
    for path in sorted(glob.glob(os.path.join(PLAN_DIR, "*.md"))):
        name = os.path.basename(path)
        if name in SKIP_PLANS:
            continue
        total = done = 0
        for line in read(path).splitlines():
            if NODE_RE.match(line):
                total += 1
                if DONE_MARK in line:
                    done += 1
        rows.append((name, total, done))
    return rows


def wins_stats():
    rows = []
    for path in sorted(glob.glob(os.path.join(WINS_DIR, "*.md"))):
        valid = unanchored = pending = 0
        for line in read(path).splitlines():
            s = line.strip()
            if not s.startswith("- "):
                continue
            if ANCHOR_RE.search(s):
                valid += 1
            else:
                unanchored += 1
            if "未入库" in s:
                pending += 1
        rows.append((os.path.basename(path), valid, pending, unanchored))
    return rows


def recon_stats():
    text = read(RECON)
    rows = [l for l in text.splitlines() if l.strip().startswith("|") and re.search(r"\|\s*(已覆盖|未覆盖|无人)\s*\|", l)]
    covered = sum(1 for l in rows if "| 已覆盖 |" in l)
    uncovered = sum(1 for l in rows if "| 未覆盖 |" in l)
    nobody = sum(1 for l in rows if "| 无人" in l or "无人（主控补派）" in l)
    return len(rows), covered, uncovered, nobody


def branches():
    # for-each-ref 只读 ref 库，几毫秒，不是全仓扫描
    try:
        out = subprocess.run(
            ["git", "-C", ROOT, "for-each-ref",
             "--format=%(refname:short)\t%(objectname:short)\t%(committerdate:short)\t%(contents:subject)",
             "refs/heads", "refs/remotes/origin"],
            capture_output=True, text=True, timeout=20).stdout
    except (OSError, subprocess.SubprocessError):
        return []
    rows = []
    for line in out.splitlines():
        parts = line.split("\t")
        if len(parts) < 4:
            continue
        ref, sha, date, subj = parts[0], parts[1], parts[2], parts[3]
        if "/" not in ref:
            continue
        rows.append((ref, sha, date, subj))
    return rows


def main():
    lines = []
    lines.append("# 各线进度汇总（采集器生成，禁手改）")
    lines.append("")
    lines.append("> 由 `data_scripts/collect-wins.py` 从计划勾选、wins 行、覆盖对账、分支 HEAD 四类事实生成。")
    lines.append("> 手改会被下次采集覆盖，要改就改源头文件。为什么不报百分比：百分比会掩盖还差哪几件，这里只给计数与布尔。")
    lines.append("")

    n, cov, unc, nob = recon_stats()
    lines.append("## 一、覆盖对账")
    lines.append("")
    lines.append("契约索引 36 行中：已覆盖 %d ｜ 未覆盖 %d ｜ 无人 %d ｜ 表内行计 %d" % (cov, unc, nob, n))
    lines.append("")

    lines.append("## 二、计划与成果")
    lines.append("")
    plans = plan_stats()
    wins = {w[0]: w for w in wins_stats()}
    if not plans:
        lines.append("暂无计划文件（`docs/计划/` 下除模板与对账外为空）。")
    for name, total, done in plans:
        key = name.replace(".md", "") + ".md"
        w = wins.get(key)
        wtxt = "wins 未建" if not w else "wins 有效 %d 条（其中未入库 %d、无锚点 %d 条不计）" % (w[1], w[2], w[3])
        lines.append("- %s ｜ 节点 %d ｜ 已勾 %d ｜ %s" % (name, total, done, wtxt))
    orphan = [k for k in wins if k not in {p[0] for p in plans}]
    for k in sorted(orphan):
        w = wins[k]
        lines.append("- %s ｜ 计划缺失 ｜ %s 有效 %d 条（其中未入库 %d）" % (k, "wins", w[1], w[2]))
    lines.append("")

    lines.append("## 三、分支（谁是活的看这个）")
    lines.append("")
    today = __import__("datetime").date.today().isoformat()
    brs = [b for b in branches() if re.search(r"wip/", b[0])]
    # 只看今天动过的分支：历史 wip 分支上百条，全列出来等于噪声，把今天有提交的顶上来
    fresh = [b for b in brs if b[2] == today]
    stale = [b for b in brs if b[2] != today]
    if not fresh:
        lines.append("- 今日无 wip/* 分支提交（二十条线还没开始推计划）。")
    for ref, sha, date, subj in sorted(fresh):
        lines.append("- %s ｜ %s ｜ %s ｜ %s" % (ref, sha, date, subj[:60]))
    lines.append("- 另有 %d 条历史 wip 分支今日无提交，未列（要看全量跑 `--all`）。" % len(stale))
    if "--all" in sys.argv:
        lines.append("")
        lines.append("### 全量分支")
        for ref, sha, date, subj in sorted(brs):
            lines.append("- %s ｜ %s ｜ %s ｜ %s" % (ref, sha, date, subj[:50]))
    lines.append("")
    lines.append("CI 绿红不在本表：本地无 gh 凭证、未认证 API 限流，只能由 18 棒从云端读回后写进 `docs/wins/`。")

    text = "\n".join(lines) + "\n"
    if "--write" in sys.argv:
        os.makedirs(os.path.dirname(OUT), exist_ok=True)
        with open(OUT, "w", encoding="utf-8") as f:
            f.write(text)
        print("写出 %s" % os.path.relpath(OUT, ROOT))
    print(text)


if __name__ == "__main__":
    main()
