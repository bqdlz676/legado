#!/usr/bin/env python3
"""门禁 ㊷ 问题清单状态↔修复报告一致性 + 状态词白名单守卫（M-03/M-07 收口，Q-68）。

为什么需要这条：修复/验收报告落盘后没人回写清单状态，9 个 B 缺陷有 `docs/修复-*.md`
仍标 🔴；全表 103 个 🔴 无法机械区分真未派与脱钩僵尸。另一条线是状态词四分：
清单五态 / 矩阵四词 / 队列四态 / 文档自由词互不映射，故状态词必须落在唯一白名单内。

判据（任一 FAIL 退出码 1；本项只许 FAIL 不许 WARN）：
  S1 报告脱钩：清单编号存在 `docs/修复-<ID>-*.md`、`docs/修复-<ID>R*-*.md` 或
     `docs/验收-*<ID>*.md` 任一报告，而该行状态仍是 🔴（未开工族）→ FAIL，列出
     「编号 → 报告文件」。
  S2 状态词白名单：状态单元格的 emoji 必须属于 🔴🟡🟢✅⛔ 之一；剥完证据层（哈希/代理 id/
     括号备注/路径）后，结论词必须落在本族 F-117 别名白名单内；空状态、无五态 emoji、
     ✅ 只挂 commit 哈希无结论词、自由写法/他族词 → FAIL 点名。

边界：报告匹配按编号 token 边界（B2 不误命中 B12）；编号带横线（B-2）归一化后比对。
本门禁只读 `docs/问题清单.md`，不回写清单；脱钩项由对应写码/验收单回状态。
"""
import os
import re
import shutil
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ISSUE = os.path.join(ROOT, "docs", "问题清单.md")
DOCS = os.path.join(ROOT, "docs")

ID_RE = re.compile(r"^[A-Za-z]+-?\d+(?:R\d+)?$")

# 五态唯一词表（口径冻结 F-117 §二十二「状态词表唯一映射」，docs/口径冻结-2026-11-24-15点后.md:272-289）。
# 为什么收这些：F-117 规定同一进度事实跨表只能用映射行内的词，行外自造同义词/近义词即口径违规。
# 适用条件：仅 docs/问题清单.md 状态列；优先级 P0/P1、验收级别 L0~L3、档位不在本表内。
# Q-878 ㊷ 收紧后的归类裁决（行号依据：口径冻结-2026-11-24-15点后.md:278-289）：
#   - 已收口/已完成/已落地：F-117 行3（已修·待验证）报告词，只归 🟢 族；行4 关闭族不得借词，
#     ✅ 格内出现这两词按他族词 FAIL 点名（行 4 明示「写码自报已修落第 3 行，不得越级写 ✅」）。
#   - 已立项：F-117 行1（:279）明示「可在备注注明已立项，不许另造已立项态」，不是状态词，
#     不入任何族别名；状态格出现即 FAIL，备注列出现不受本闸扫描。
#   - 已验：行4「已验·关闭」/「已验关闭」的省写缩写（矩阵关闭词 已验-PASS 同词根），归 ✅ 族；
#     待验/有缺陷类条目必须用行3 词，不许借本缩写越级写关闭态。
#   - 已入队：F-117 词表未列，判非法（队列语境词，队列态 PENDING 归 ㊶ 闸扫）；语义最近行1 未派，
#     回写时状态格写 🔴未派。
#   - 已闭环：F-117 词表未列，判非法；语义最近行3 已修·待验证，回写时写 🟢已修·待验证。
FAMILY = {
    "🔴": "未派",
    "🟡": "在飞",
    "🟢": "已修·待验证",
    "✅": "已验·关闭",
    "⛔": "作废",
}
ALIASES = {
    # 行1 未开工：清单 🔴未派 ↔ 报告 待派/待核查；未启动/排队 为旧表沿用的近义排队写法。
    "未派": {"未派", "待派", "待核查", "未启动", "排队"},
    "在飞": {"在飞", "已交待验"},
    # 行3 已修待验：清单 🟢已修·待验证 ↔ 报告 已收口/已完成/已落地。
    "已修·待验证": {"已修·待验证", "已修待验", "已修·待验", "待验证", "已修", "已收口", "已完成", "已落地"},
    # 行4 已验关闭：清单 ✅已验·关闭 ↔ 报告 已验关闭；已验 为行4 省写缩写（见上注）。
    "已验·关闭": {"已验·关闭", "已验关闭", "已关闭", "已验"},
    "作废": {"作废", "空转作废"},
}
EMOJIS = "🔴🟡🟢✅⛔"


def _norm(text: str) -> str:
    """归一化比对串：去间隔号/空白，供别名子串匹配（与清洗后的 body 同口径）。"""
    return text.replace("·", "").replace(" ", "")


def _clean_body(cell: str, emoji: str) -> str:
    """剥掉证据层（反引号/代理 id/哈希/括号备注/docs 路径/文件:行/Markdown 符号），留下待检结论词。"""
    body = re.sub(r"`[^`]*`", "", cell)
    body = re.sub(r"s_[A-Za-z0-9]{6,}", "", body)
    body = re.sub(r"[0-9a-f]{7,40}", "", body)
    body = re.sub(r"（[^）]*）|\([^)]*\)", "", body)
    body = re.sub(r"docs/[\w\-./]+", "", body)
    body = re.sub(r"[\w\-]+\.[A-Za-z]+:[0-9]+", "", body)
    for e in EMOJIS:
        body = body.replace(e, "")
    body = body.replace("**", "")
    body = re.sub(r"[\[\]·\s，。；：、《》「」/\-]+", "", body)
    return body


def norm_id(iid: str) -> str:
    """编号归一化：去横线（B-2 → B2），便于与报告文件名 token 比对。"""
    return iid.replace("-", "")


def reports_for(iid: str, docs_dir: str) -> list:
    """返回该编号命中的修复/验收报告文件名列表（token 边界匹配，防 B2 命中 B12）。"""
    norm = norm_id(iid)
    pat = re.compile(r"(?:^|[^A-Za-z0-9])" + re.escape(norm) + r"(?:R\d+)?(?:[^0-9A-Za-z]|$)")
    hits = []
    if not os.path.isdir(docs_dir):
        return hits
    for fn in os.listdir(docs_dir):
        if not fn.endswith(".md"):
            continue
        if not (fn.startswith("修复-") or fn.startswith("验收-")):
            continue
        if pat.search(fn):
            hits.append(fn)
    return sorted(set(hits))


def split_status(cells: list) -> str:
    """定位状态单元格：第一个含状态 emoji 的单元格；找不到返回空串。"""
    for c in cells:
        if any(e in c for e in EMOJIS):
            return c
    return ""


def check_status_word(cell: str):
    """返回 (family, ok, reason)。family 为五态之一或 None。

    判据（F-117 §二十二）：状态＝单元格首个 emoji 所在族；剥完证据层后，结论词必须落在
    本族别名白名单内。备注/证据自由，但结论词不许自造同义词；他族词亦点名（交回写单纠正）。
    """
    if not cell.strip():
        return None, False, "空状态（无 emoji 无结论词）"
    emoji = next((e for e in EMOJIS if e in cell), None)
    if emoji is None:
        return None, False, f"状态「{cell[:20]}」无五态 emoji"
    family = FAMILY[emoji]
    body = _clean_body(cell, emoji)

    # 裸 emoji：族已表明态、无结论词可检；除 ✅（关闭）外容忍——✅ 必须有可回源结论词。
    if not body:
        if family == "已验·关闭":
            return family, False, "✅ 无结论词（仅哈希/代理 id，未写已验·关闭）"
        return family, True, ""

    own = {_norm(a) for a in ALIASES[family]}
    if any(a in body for a in own):
        return family, True, ""

    # F-117 特别排除：「已拍板」是决策态（规格/取值已拍定），禁止记入 ✅已验·关闭；
    # 同格若已带关闭结论词（上一条别名命中）则先放行，不在此处短路。
    if family == "已验·关闭" and "已拍板" in body:
        return family, False, "决策态「已拍板」禁止记入 ✅已验·关闭（F-117 特别排除）"

    # 词属他族白名单：词本身合法，但与 emoji 族不一致；仍 FAIL 点名，交清单回写单纠正族/词。
    for other_fam, sets in ALIASES.items():
        if other_fam == family:
            continue
        if any(_norm(a) in body for a in sets):
            return family, False, f"状态词「{body[:20]}」属他族「{other_fam}」，与 emoji 族「{family}」不一致"
    return family, False, f"状态词「{body[:20]}」不在 F-117 五态白名单"


def check(repo: str):
    fails_hook = []   # S1 报告脱钩
    fails_word = []   # S2 状态词违规
    issue_path = os.path.join(repo, "docs", "问题清单.md")
    docs_dir = os.path.join(repo, "docs")

    if not os.path.isfile(issue_path):
        return [f"缺问题清单 docs/问题清单.md"], [], {"rows": 0}

    rows = 0
    status_col = None  # 表头「状态」列位置；定位不到时回退首含 emoji 格
    for line in open(issue_path, encoding="utf-8", errors="ignore").read().splitlines():
        if not line.startswith("|"):
            continue
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        # 表头行：含「编号」与「状态」，记下状态列下标（问题/证据列正文里夹的 🟢黄 等不参与定位）。
        if any(c == "编号" for c in cells) and any("状态" in c for c in cells):
            cols = [j for j, c in enumerate(cells) if "状态" in c]
            status_col = cols[0] if cols else None
            continue
        if not cells or not ID_RE.match(cells[0]):
            continue
        iid = cells[0]
        rows += 1
        if status_col is not None and status_col < len(cells) \
                and any(e in cells[status_col] for e in EMOJIS):
            cell = cells[status_col]
        else:
            cell = split_status(cells)
        family, ok, reason = check_status_word(cell)

        if not ok:
            fails_word.append(f"{iid}：{reason}")

        reports = reports_for(iid, docs_dir)
        # S1：仍处未开工族（🔴/未派）却已有报告 → 脱钩僵尸
        if family == "未派" and reports:
            fails_hook.append(f"{iid} → {', '.join(reports)}")

    stats = {"rows": rows, "reports": len(os.listdir(docs_dir)) if os.path.isdir(docs_dir) else 0}
    return fails_hook, fails_word, stats


def selftest() -> int:
    """双向自测：白名单常见状态必 PASS；脱钩 / 自由词 / 他族词 / 空状态 / ✅无结论词 必 FAIL；夹具自删。"""
    # 单元级双向断言：白名单常见状态 PASS，非白名单自由词 FAIL，他族词 FAIL。
    pass_cases = ["🔴未派", "🟡在飞", "🟢已修·待验证", "✅已验·关闭", "⛔作废",
                  "🟢 已修待验 `5dbab58`（说明）", "🟢 已收口（docs/验收-x.md）", "🔴 排队（C1 落地后开）",
                  "✅已验（有条件通过，锚点 docs/验收-x.md）"]
    fail_cases = ["🟢 差不多好了", "🟡 部分修", "🟡 已处置", "🟢 已裁定", "✅已拍板（见 docs/x.md）",
                  # Q-878 反例 1：已收口/已落地 是行3 报告词，越级挂 ✅ 关闭族 → 他族词 FAIL。
                  "✅ 已收口（docs/验收-x.md）", "✅ 已落地（14 文件 ui/card/）",
                  # Q-878 反例 2：已立项 只能写备注，状态格出现 → 不在白名单 FAIL。
                  "🔴 已立项（补齐前不派单）",
                  # Q-878 反例 3：已入队/已闭环 未列 F-117 词表 → 判非法 FAIL。
                  "🔴 已入队 Q-584", "🟢 已闭环（脚本入库；真机项归接线单）"]
    for c in pass_cases:
        _, ok, reason = check_status_word(c)
        assert ok, f"白名单状态应 PASS，实际 FAIL：{c}（{reason}）"
    for c in fail_cases:
        _, ok, reason = check_status_word(c)
        assert not ok, f"非白名单自由词应 FAIL，实际 PASS：{c}（{reason}）"
    # 他族词：🔴 族挂「作废」（作废属 ⛔ 族）→ FAIL 点名族/词不一致。
    _, ok, reason = check_status_word("🔴 作废")
    assert not ok and "他族" in reason, f"他族词应 FAIL，实际：{ok}（{reason}）"
    print("[selftest] 单元级双向断言 OK：白名单 PASS / 自由词·他族词 FAIL")

    tmp = tempfile.mkdtemp(prefix="ledger-status-selftest-")
    os.makedirs(os.path.join(tmp, "docs"), exist_ok=True)

    good = """# 问题清单（自测夹具）

| 编号 | 问题 | 证据 | 状态 | 归属 |
|---|---|---|---|---|
| B1 | 未开工无报告 | x | 🔴未派 | 待派 |
| B2 | 已修待验有报告 | x | 🟢已修·待验证 | 验收在飞 |
| B3 | 已关闭有报告 | x | ✅已验·关闭 | 已验 |
| B4 | 作废 | x | ⛔作废 | — |
| B5 | 在飞 | x | 🟡在飞 | — |
| B6 | 外部单阻塞、自身代码已收口 | x | 🟢已修·待验证（判据9 阻塞于 D27，解除后回验） | 待复验 |
"""
    open(os.path.join(tmp, "docs", "修复-B2-夹具.md"), "w", encoding="utf-8").write("# x\n")
    open(os.path.join(tmp, "docs", "验收-B3-夹具.md"), "w", encoding="utf-8").write("# x\n")
    with open(os.path.join(tmp, "docs", "问题清单.md"), "w", encoding="utf-8") as f:
        f.write(good)

    hook, word, stats = check(tmp)
    assert not hook and not word, f"合规夹具应 PASS，实际：脱钩 {hook}；词违规 {word}"
    print(f"[selftest] 合规夹具 PASS 通路 OK：{stats}")

    # 违规 1：🔴未派 但已有修复报告（脱钩僵尸）
    open(os.path.join(tmp, "docs", "修复-B1-夹具.md"), "w", encoding="utf-8").write("# x\n")
    bad1 = good.replace("| B1 | 未开工无报告 | x | 🔴未派 | 待派 |",
                        "| B1 | 未开工无报告 | x | 🔴未派 | 待派 |")
    with open(os.path.join(tmp, "docs", "问题清单.md"), "w", encoding="utf-8") as f:
        f.write(bad1)
    h1, w1, _ = check(tmp)
    assert any(h.startswith("B1 →") for h in h1), f"脱钩应 FAIL，实际：{h1}"
    print("[selftest] 报告脱钩 FAIL 通路 OK，命中：", h1)

    # 违规 2：自由写法状态词不在白名单
    bad2 = good.replace("| B2 | 已修待验有报告 | x | 🟢已修·待验证 | 验收在飞 |",
                        "| B2 | 自由写法 | x | 🟢 差不多好了 | 验收在飞 |")
    with open(os.path.join(tmp, "docs", "问题清单.md"), "w", encoding="utf-8") as f:
        f.write(bad2)
    h2, w2, _ = check(tmp)
    assert any("白名单" in x or "他族" in x for x in w2), f"自由词应 FAIL，实际：{w2}"
    print("[selftest] 状态词自由写法 FAIL 通路 OK，命中：", w2)

    # 违规 3：空状态（无 emoji 无词）
    bad3 = good.replace("| B3 | 已关闭有报告 | x | ✅已验·关闭 | 已验 |",
                        "| B3 | 空状态 | x |  | 已验 |")
    with open(os.path.join(tmp, "docs", "问题清单.md"), "w", encoding="utf-8") as f:
        f.write(bad3)
    h3, w3, _ = check(tmp)
    assert any("空状态" in x for x in w3), f"空状态应 FAIL，实际：{w3}"
    print("[selftest] 空状态 FAIL 通路 OK，命中：", w3)

    # 违规 4：✅ 只挂 commit 哈希、无结论词
    bad4 = good.replace("| B4 | 作废 | x | ⛔作废 | — |",
                        "| B4 | 只有哈希 | x | ✅ `a978f15` | 已验 |")
    with open(os.path.join(tmp, "docs", "问题清单.md"), "w", encoding="utf-8") as f:
        f.write(bad4)
    h4, w4, _ = check(tmp)
    assert any("无结论词" in x or "白名单" in x for x in w4), f"✅无结论词应 FAIL，实际：{w4}"
    print("[selftest] ✅无结论词 FAIL 通路 OK，命中：", w4)

    # 违规 5（Q-878 反例 2）：已立项 写进状态格 → 不在白名单 FAIL（备注列出现不受本闸扫描）。
    bad5 = good.replace("| B6 | 外部单阻塞、自身代码已收口 | x | 🟢已修·待验证（判据9 阻塞于 D27，解除后回验） | 待复验 |",
                        "| B6 | 立项未派 | x | 🔴 已立项（补齐前不派单） | 已立项仅可入备注 |")
    with open(os.path.join(tmp, "docs", "问题清单.md"), "w", encoding="utf-8") as f:
        f.write(bad5)
    h5, w5, _ = check(tmp)
    assert any(x.startswith("B6：") and "白名单" in x for x in w5), f"已立项状态格应 FAIL，实际：{w5}"
    print("[selftest] 已立项入状态格 FAIL 通路 OK，命中：", w5)

    # 违规 6（Q-878 反例 3）：已入队 / 已闭环 未列 F-117 词表 → 判非法 FAIL。
    bad6 = good.replace("| B6 | 外部单阻塞、自身代码已收口 | x | 🟢已修·待验证（判据9 阻塞于 D27，解除后回验） | 待复验 |",
                        "| B6 | 已入队待派 | x | 🔴 已入队 Q-584 | — |").replace(
        "| B5 | 在飞 | x | 🟡在飞 | — |",
        "| B5 | 已闭环待验 | x | 🟢 已闭环（脚本入库；真机项归接线单） | — |")
    with open(os.path.join(tmp, "docs", "问题清单.md"), "w", encoding="utf-8") as f:
        f.write(bad6)
    h6, w6, _ = check(tmp)
    assert any(x.startswith("B6：") and "白名单" in x for x in w6), f"已入队应 FAIL，实际：{w6}"
    assert any(x.startswith("B5：") and "白名单" in x for x in w6), f"已闭环应 FAIL，实际：{w6}"
    print("[selftest] 已入队/已闭环 非法词 FAIL 通路 OK，命中：", w6)

    # 违规 7（Q-878 反例 1/4）：已收口/已落地 是行3 报告词，越级挂 ✅ → 他族词 FAIL 点名。
    bad7 = good.replace("| B6 | 外部单阻塞、自身代码已收口 | x | 🟢已修·待验证（判据9 阻塞于 D27，解除后回验） | 待复验 |",
                        "| B6 | 旧 D29 样式 | x | ✅ 已落地（判据9 仍 FAIL-阻塞，阻塞源 D27） | — |")
    with open(os.path.join(tmp, "docs", "问题清单.md"), "w", encoding="utf-8") as f:
        f.write(bad7)
    h7, w7, _ = check(tmp)
    assert any(x.startswith("B6：") and "他族" in x and "已修·待验证" in x for x in w7), \
        f"✅ 越级挂行3 词应他族 FAIL，实际：{w7}"
    print("[selftest] ✅越级挂已落地/已收口 他族 FAIL 通路 OK，命中：", w7)

    shutil.rmtree(tmp, ignore_errors=True)
    print("[selftest] 夹具已自删，双向自测通过。")
    return 0


def main() -> int:
    if "--selftest" in sys.argv:
        return selftest()
    hook, word, stats = check(ROOT)
    for h in hook:
        print(f"FAIL  [报告脱钩] {h}")
    for w in word:
        print(f"FAIL  [状态词] {w}")
    if hook or word:
        print(f"LEDGER-STATUS: FAIL（报告脱钩 {len(hook)} 条 / 状态词违规 {len(word)} 条；清单 {stats['rows']} 行）")
        return 1
    print(f"LEDGER-STATUS: PASS（清单 {stats['rows']} 行状态与报告一致，状态词均在白名单）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
