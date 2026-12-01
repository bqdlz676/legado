#!/usr/bin/env python3
"""门禁 ㊶ 队列↔台账结构与状态一致性守卫（M-01/M-02/M-04 收口，Q-68）。

为什么需要这条：队列曾出现 4/6/7/8 列四种行混排（按列解析必然失真）；RUNNING 行
曾长期无 agent id / 起始时间 / 文件域 / 判据锚，僵尸单靠人工提交擦过一次；队列与台账
同 ID 状态两处手写、无主从校验。本条把这三类腐化全部变成机械判据。

判据（任一 FAIL 退出码 1；本项只许 FAIL 不许 WARN，提示信息也计入失败线索）：
  C1 结构：同构表每个派单行列数与表头一致（6 列）；异构表（列数/表头不同）整表
     SKIP 并打印表位置，不混入同构集合，不许静默丢。
  C2 状态白名单：状态列归一化后只许 PENDING / RUNNING / DONE / BLOCKED / 作废；
     BLOCKED 必须同时写明阻塞原因与解除条件，缺一 FAIL。
  C3 RUNNING 四要素：agent id（`s_xxx` 或「调度层」）、起始时间、文件域、判据锚，
     缺任一 FAIL——防"挂着在飞、实际已死/无人接"的僵尸 RUNNING。
  C4 双事实源一致：队列与台账同 Q-xx 状态不得互相矛盾（RUNNING↔已收口/作废、
     DONE↔作废、作废↔在飞、PENDING↔已收口 均判 FAIL）；含反向扫描——台账记
     RUNNING 而队列侧无对应活行（或队列已作废）→ FAIL 点名，附两侧行号。

边界：解析器认全部同构表（主表 + 后续同列数同表头的续表）；历史留档类 4/5 列
异构表按口径 SKIP 留痕，不进状态机。台账行若未登记该 Q-xx，正向 C4 跳过
（不反向要求台账补登，那是 ⑯ 新鲜度门禁的职责）；反向 C4 专抓「只在台账里」。
"""
# 只读判定不得抢 .git/index.lock：满槽并发下主控提交会被判据的 git status 撞锁。
# 为什么在脚本顶部设：GIT_OPTIONAL_LOCKS=0 让 git 放弃刷新索引（只读足够）。
import os as _os; _os.environ.setdefault('GIT_OPTIONAL_LOCKS', '0')
import os
import re
import shutil
import sys
import tempfile

from queue_tables import scan_tables

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
QUEUE = os.path.join(ROOT, "docs", "派单队列.md")
LEDGER = os.path.join(ROOT, "docs", "派单台账.md")

QUEUE_STATES = ("PENDING", "RUNNING", "DONE", "BLOCKED", "作废")
AGENT_RE = re.compile(r"s_[A-Za-z0-9]{6,}|调度层")
TIME_RE = re.compile(r"\d{4}-\d{2}-\d{2}")
QID_RE = re.compile(r"Q-\d+")


def norm_queue_status(text: str) -> str:
    """把状态单元格归一化到五态之一；识别不出返回 OTHER。"""
    t = text.strip()
    upper = t.upper()
    for w in ("PENDING", "RUNNING", "DONE", "BLOCKED"):
        if upper.startswith(w):
            return w
    if "作废" in t or upper.startswith("VOID"):
        return "作废"
    return "OTHER"


def norm_ledger_status(text: str) -> str:
    """台账状态词归一化到队列五态；识别不出返回 OTHER（不强行猜）。"""
    t = text
    if "在飞" in t or "RUNNING" in t.upper():
        return "RUNNING"
    if "作废" in t:
        return "作废"
    if "已收口" in t or "已完成" in t or "已落地" in t or "DONE" in t.upper() or "已提交" in t:
        return "DONE"
    if "待派" in t or "待核查" in t or "待验" in t or "PENDING" in t.upper():
        return "PENDING"
    return "OTHER"


def parse_queue(path: str):
    """解析全部同构派单行（主表 + 后续同构续表）；异构表/行 SKIP 留痕。

    返回 (rows, header_cols, skipped)：rows 同构数据行；header_cols 参考表头列数；
    skipped 异构跳过记录（消费方打印表位置，不静默丢）。表格块识别口径单源在
    queue_tables.scan_tables，与交接闸 / 名册差集闸同源同口径。
    """
    scanned = scan_tables(path)
    header_cols = len(scanned["header"] or [])
    rows = [r for r in scanned["rows"] if QID_RE.match(r["id"] or "")]
    return rows, header_cols, scanned["skipped"]


def parse_ledger(path: str) -> dict:
    """台账按行抽 Q-xx 与归一化状态；返回 id -> (status, lineno)。

    保留行号是为反向 C4 点名时能附台账侧行号（只在台账里 / 台账在飞队列作废）。
    """
    out = {}
    if not os.path.isfile(path):
        return out
    for lineno, line in enumerate(
            open(path, encoding="utf-8", errors="ignore").read().splitlines(), 1):
        if not line.startswith("|"):
            continue
        m = QID_RE.search(line)
        if not m:
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        # 状态单元格：优先第 4 列；否则全行扫状态词
        status_cell = cells[3] if len(cells) > 3 else " ".join(cells)
        out[m.group(0)] = (norm_ledger_status(status_cell), lineno)
    return out


def check(repo: str):
    fails = []
    qpath = os.path.join(repo, "docs", "派单队列.md")
    lpath = os.path.join(repo, "docs", "派单台账.md")

    if not os.path.isfile(qpath):
        return [f"缺队列 docs/派单队列.md（M-01 无解析对象）"], {"rows": 0}

    rows, header_cols, skipped = parse_queue(qpath)
    ledger = parse_ledger(lpath)

    # 行数对账守卫：结构候选行（列数==参考列数且首列 Q-xx）必须全部被解析到；
    # 解析到的行数 < 文件内结构行数 → FAIL 点名，不许静默丢（防解析器回归漏行）。
    scanned = scan_tables(qpath)
    parsed_ids = {r["id"] for r in rows}
    for cand in scanned["structural"]:
        if cand["id"] not in parsed_ids:
            fails.append(f"{cand['id']} 结构候选行未被解析（队列 L{cand['line']}）："
                         f"解析器漏行，不许静默丢")

    for r in rows:
        # C1 列数一致
        if r["ncols"] != header_cols:
            fails.append(f"{r['id']} 列数 {r['ncols']} ≠ 表头 {header_cols}（M-01 结构漂移）")
            continue  # 列数错时后续按列判据会错位，跳过本行其余检查

        state = norm_queue_status(r["status"])

        # C2 状态白名单
        if state == "OTHER":
            fails.append(f"{r['id']} 状态「{r['status'][:24]}」不在白名单 {QUEUE_STATES}（M-07 口径违规）")
        elif state == "BLOCKED":
            if not re.search(r"原因|阻塞|卡在|依赖", r["status"]):
                fails.append(f"{r['id']} BLOCKED 缺阻塞原因")
            if not re.search(r"解除|条件|解除条件|待.*DONE|依赖", r["status"] + r["dep"]):
                fails.append(f"{r['id']} BLOCKED 缺解除条件")

        # C3 RUNNING 四要素
        if state == "RUNNING":
            if not AGENT_RE.search(r["status"]):
                fails.append(f"{r['id']} RUNNING 缺 agent id（s_xxx 或调度层）")
            if not TIME_RE.search(r["created"]) and not TIME_RE.search(r["status"]):
                fails.append(f"{r['id']} RUNNING 缺起始时间")
            if not r["domain"] or r["domain"] == "无":
                fails.append(f"{r['id']} RUNNING 缺文件域")
            anchor_hint = r["dep"] + " " + r["domain"]
            if not re.search(r"docs/|锚点|矩阵|拍板|\.md|§|M-\d+", anchor_hint):
                fails.append(f"{r['id']} RUNNING 缺判据锚")

        # C4 队列↔台账一致（正向：队列行 → 台账状态）
        if r["id"] in ledger:
            lstate = ledger[r["id"]][0]
            contradictions = {
                ("RUNNING", "DONE"): "台账已收口/已完成，队列仍 RUNNING（僵尸在飞）",
                ("RUNNING", "作废"): "台账已作废，队列仍 RUNNING",
                ("DONE", "作废"): "台账已作废，队列标 DONE",
                ("作废", "RUNNING"): "台账在飞，队列标作废",
                ("PENDING", "DONE"): "台账已收口，队列仍 PENDING",
            }
            if (state, lstate) in contradictions:
                fails.append(f"{r['id']} 双事实源漂移：队列 {state} ↔ 台账 {lstate}（{contradictions[(state, lstate)]}）")

    # C4 反向扫描（N-04 补漏）：台账记 RUNNING 而队列侧无对应活行（或队列已作废）
    # → FAIL 点名，附双侧行号。旧实现只正向遍历队列行，「只在台账里」的在飞单不可见。
    queue_by_id = {r["id"]: r for r in rows}
    for qid, (lstate, lline) in ledger.items():
        if lstate != "RUNNING":
            continue
        qrow = queue_by_id.get(qid)
        if qrow is None:
            fails.append(f"{qid} 只在台账里：台账 L{lline} 记在飞，队列侧无对应活行"
                         f"（反向 C4：正向遍历队列抓不到这条）")
            continue
        if norm_queue_status(qrow["status"]) == "作废":
            fails.append(f"{qid} 双事实源漂移：台账 L{lline} 在飞 ↔ "
                         f"队列 L{qrow['line']} 已作废（反向 C4）")

    stats = {"rows": len(rows), "ledger": len(ledger),
             "skipped": len(skipped), "skipped_records": skipped}
    return fails, stats


def selftest() -> int:
    """双向自测：合规夹具 PASS；四类违规夹具各 FAIL；夹具用完自删。"""
    tmp = tempfile.mkdtemp(prefix="queue-ledger-selftest-")
    os.makedirs(os.path.join(tmp, "docs"), exist_ok=True)

    good_queue = """# 派单队列（自测夹具）

> 本文件只有一张派单表参与门禁解析。

| 序号 | 派单标题 | 创建时间 | 状态 | 依赖 | 文件域/判据锚 |
|---|---|---|---|---|---|
| Q-01 | 合规在飞单 | 2026-11-25 23:5x | RUNNING（s_000abc123，起始 2026-11-25 23:5x） | docs/锚点/X.md | ui/book/read/** |
| Q-02 | 合规完成单 | 2026-11-25 22:00 | DONE（commit `abc1234`） | 无 | docs/验收-X.md |
| Q-03 | 合规阻塞单 | 2026-11-25 22:10 | BLOCKED（原因：依赖 Q-02 验收；解除条件：Q-02 DONE 后重派） | Q-02 | ui/main/** |

## 历史追加账（不参与状态机解析）

| 序号 | 条目 | 标题/范围 | 状态（留档原文） |
|---|---|---|---|
| Q-99 | 旧单 | 留档 | DONE x |
"""
    good_ledger = """# 派单台账（自测夹具）

| 缺陷/条目 | 写码代理 | 文件域 | 状态 | 独立验收代理 | 验收产物 | 最高级别 |
|---|---|---|---|---|---|---|
| Q-01 合规在飞单 | s_000abc123 | ui/book/read/** | 🟡 在飞 | 待派 | docs/锚点/X.md | L2 |
| Q-02 合规完成单 | s_000def456 | docs/验收-X.md | ✅ 已收口 | — | docs/验收-X.md | L1 |
| Q-03 合规阻塞单 | 调度层 | ui/main/** | 待派 | 待派 | 无 | L0 |
"""
    with open(os.path.join(tmp, "docs", "派单队列.md"), "w", encoding="utf-8") as f:
        f.write(good_queue)
    with open(os.path.join(tmp, "docs", "派单台账.md"), "w", encoding="utf-8") as f:
        f.write(good_ledger)

    fails, stats = check(tmp)
    assert not fails, f"合规夹具应 PASS，实际 FAIL：{fails}"
    print(f"[selftest] 合规夹具 PASS 通路 OK：{stats}")

    # 违规 1：列数漂移（4 列迷你行）
    bad1 = good_queue.replace(
        "| Q-03 | 合规阻塞单 | 2026-11-25 22:10 | BLOCKED（原因：依赖 Q-02 验收；解除条件：Q-02 DONE 后重派） | Q-02 | ui/main/** |",
        "| Q-03 | 旧单 | 迷你行 | DONE x |",
    )
    with open(os.path.join(tmp, "docs", "派单队列.md"), "w", encoding="utf-8") as f:
        f.write(bad1)
    fails1, _ = check(tmp)
    assert any("列数" in x for x in fails1), f"列数漂移应 FAIL，实际：{fails1}"
    print("[selftest] 列数漂移 FAIL 通路 OK，命中：", fails1)

    # 违规 2：非法状态词 + BLOCKED 缺原因/解除条件
    bad2 = good_queue.replace(
        "| Q-03 | 合规阻塞单 | 2026-11-25 22:10 | BLOCKED（原因：依赖 Q-02 验收；解除条件：Q-02 DONE 后重派） | Q-02 | ui/main/** |",
        "| Q-03 | 坏状态单 | 2026-11-25 22:10 | BLOCKED（等别人） | Q-02 | ui/main/** |",
    ).replace("DONE（commit `abc1234`）", "差不多好了")
    with open(os.path.join(tmp, "docs", "派单队列.md"), "w", encoding="utf-8") as f:
        f.write(bad2)
    fails2, _ = check(tmp)
    assert any("白名单" in x for x in fails2) and any("解除条件" in x or "原因" in x for x in fails2), \
        f"非法状态/BLOCKED 缺要素应 FAIL，实际：{fails2}"
    print("[selftest] 非法状态+BLOCKED 缺要素 FAIL 通路 OK，命中：", fails2)

    # 违规 3：RUNNING 缺 agent id / 起始时间 / 文件域 / 判据锚
    bad3 = good_queue.replace(
        "| Q-01 | 合规在飞单 | 2026-11-25 23:5x | RUNNING（s_000abc123，起始 2026-11-25 23:5x） | docs/锚点/X.md | ui/book/read/** |",
        "| Q-01 | 僵尸在飞单 |  | RUNNING | 无 | 无 |",
    )
    with open(os.path.join(tmp, "docs", "派单队列.md"), "w", encoding="utf-8") as f:
        f.write(bad3)
    fails3, _ = check(tmp)
    assert sum("RUNNING 缺" in x for x in fails3) >= 3, f"RUNNING 四要素缺失应 FAIL，实际：{fails3}"
    print("[selftest] RUNNING 四要素缺失 FAIL 通路 OK，命中：", fails3)

    # 违规 4：队列↔台账状态矛盾（队列 RUNNING，台账已收口）
    with open(os.path.join(tmp, "docs", "派单队列.md"), "w", encoding="utf-8") as f:
        f.write(good_queue)
    bad4 = good_ledger.replace("🟡 在飞", "✅ 已收口")
    with open(os.path.join(tmp, "docs", "派单台账.md"), "w", encoding="utf-8") as f:
        f.write(bad4)
    fails4, _ = check(tmp)
    assert any("双事实源漂移" in x for x in fails4), f"状态矛盾应 FAIL，实际：{fails4}"
    print("[selftest] 队列↔台账矛盾 FAIL 通路 OK，命中：", fails4)

    # 夹具 ②（Q-876 回归）：主表 + 第三张同构表，第三表含真单 → 该单必须被解析到。
    # 旧解析器遇二级标题即 break，第三表整段脱出；本用例锁死这条不许回退。
    third_queue = good_queue + """
## 第二批续表（同构追加表）

| 序号 | 派单标题 | 创建时间 | 状态 | 依赖 | 文件域/判据锚 |
|---|---|---|---|---|---|
| Q-04 | 第三表续单 | 2026-11-25 22:30 | DONE（commit `def5678`） | 无 | docs/验收-Y.md |
"""
    with open(os.path.join(tmp, "docs", "派单队列.md"), "w", encoding="utf-8") as f:
        f.write(third_queue)
    rows_q, _, skipped_q = parse_queue(os.path.join(tmp, "docs", "派单队列.md"))
    assert any(r["id"] == "Q-04" for r in rows_q), \
        f"第三张同构表的真单 Q-04 必须被解析到，实际行：{[r['id'] for r in rows_q]}"
    print("[selftest] 第三张同构表真单入解析通路 OK：Q-04 已解析，SKIP 记录", len(skipped_q))

    # 夹具 ③a（反向 C4）：台账记在飞，队列侧无对应活行 → FAIL 点名（只在台账里）。
    with open(os.path.join(tmp, "docs", "派单队列.md"), "w", encoding="utf-8") as f:
        f.write(good_queue)
    miss_ledger = good_ledger + "| Q-05 只在台账单 | s_000xyz999 | docs/X.md | 🟡 在飞 | 待派 | 无 | L1 |\n"
    with open(os.path.join(tmp, "docs", "派单台账.md"), "w", encoding="utf-8") as f:
        f.write(miss_ledger)
    fails5, _ = check(tmp)
    assert any("只在台账里" in x and "Q-05" in x for x in fails5), \
        f"台账在飞而队列无行应 FAIL，实际：{fails5}"
    print("[selftest] 反向 C4（只在台账里）FAIL 通路 OK，命中：", fails5)

    # 夹具 ③b（反向 C4）：台账在飞，队列已作废 → FAIL 点名，附双侧行号。
    void_queue = good_queue + "| Q-06 | 队列作废单 | 2026-11-25 22:40 | 作废（级联取消） | 无 | 无 |\n"
    with open(os.path.join(tmp, "docs", "派单队列.md"), "w", encoding="utf-8") as f:
        f.write(void_queue)
    void_ledger = good_ledger + "| Q-06 队列作废单 | s_000zzz888 | docs/X.md | 🟡 在飞 | 待派 | 无 | L1 |\n"
    with open(os.path.join(tmp, "docs", "派单台账.md"), "w", encoding="utf-8") as f:
        f.write(void_ledger)
    fails6, _ = check(tmp)
    assert any("反向 C4" in x and "Q-06" in x and "已作废" in x for x in fails6), \
        f"台账在飞↔队列作废应 FAIL，实际：{fails6}"
    print("[selftest] 反向 C4（台账在飞↔队列作废）FAIL 通路 OK，命中：", fails6)

    # 夹具 ④（异构表 SKIP 留痕）：4 列异构表不得混入同构集合，且跳过记录可回源。
    hetero_queue = good_queue + """
## 早期留档（异构 4 列表）

| 序号 | 条目 | 标题/范围 | 状态（留档原文） |
|---|---|---|---|
| Q-98 | 旧留档 | 异构行 | DONE old |
"""
    with open(os.path.join(tmp, "docs", "派单队列.md"), "w", encoding="utf-8") as f:
        f.write(hetero_queue)
    rows_h, _, skipped_h = parse_queue(os.path.join(tmp, "docs", "派单队列.md"))
    assert not any(r["id"] == "Q-98" for r in rows_h), "异构表行不得混入同构集合"
    assert skipped_h and any(s["line"] for s in skipped_h), "异构表 SKIP 必须留痕表位置"
    print("[selftest] 异构表 SKIP 留痕通路 OK：Q-98 未混入，跳过记录", len(skipped_h))

    shutil.rmtree(tmp, ignore_errors=True)
    print("[selftest] 夹具已自删，双向自测通过。")
    return 0


def main() -> int:
    if "--selftest" in sys.argv:
        return selftest()
    fails, stats = check(ROOT)
    for f in fails:
        print(f"FAIL  {f}")
    # 异构表/行 SKIP 留痕：打印表位置与列数，不许静默丢（Q-876 口径）。
    for rec in stats.get("skipped_records", []):
        if "header" in rec:
            print(f"SKIP  异构表 L{rec['line']} {rec['ncols']} 列："
                  f"{' | '.join(rec['header'])}（{rec['reason']}）")
        else:
            print(f"SKIP  异构行 L{rec['line']} {rec.get('id', '?')} "
                  f"{rec['ncols']} 列（{rec['reason']}）")
    if fails:
        print(f"QUEUE-LEDGER: FAIL（{len(fails)} 条；同构表 {stats['rows']} 行 / 台账登记 {stats['ledger']} 条 / SKIP {stats['skipped']}）")
        return 1
    print(f"QUEUE-LEDGER: PASS（同构表 {stats['rows']} 行结构/状态/四要素/双源一致；SKIP 异构 {stats['skipped']}）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
