# 锚点卡 · ㊷ 白名单机检与 selftest 双向夹具

> 配套报告：`docs/修复-㊷白名单与selftest.md`；归属门禁 g42 ㊷ `data_scripts/check-ledger-status.py`。
> 依据：台账 `docs/复核-机制缺陷台账现状-20261201.md` §M-03 / §M-07 / §N-03；口径 F-117 §二十二（`docs/口径冻结-2026-11-24-15点后.md`）。

## 一、事实锚点（文件:行，改后实录）

- 别名表：`data_scripts/check-ledger-status.py:41-47`（五族 ALIASES，对齐 F-117 清单五态 + 报告/台账同义词）。
- 证据层清洗：`data_scripts/check-ledger-status.py:56-68` `_clean_body()`（剥反引号/代理 id/哈希/括号备注/docs 路径/文件:行/emoji/Markdown 符号）。
- 白名单机检：`data_scripts/check-ledger-status.py:101-136` `check_status_word()`（本族别名命中 PASS；他族词 FAIL；自由词 FAIL；✅ 仅哈希 FAIL；已拍板决策态排除）。
- 状态格定位：`data_scripts/check-ledger-status.py:149-167`（按表头「状态」列下标取格，回退首含 emoji 格）。
- 双向自测：`data_scripts/check-ledger-status.py:182-260` `selftest()`（正向白名单 PASS / 反向自由词·他族词·空状态·✅无结论词 FAIL；夹具自删）。

## 二、可测判据

1. `python3 data_scripts/check-ledger-status.py --selftest` 末行 `[selftest] 夹具已自删，双向自测通过。`，rc=0。
2. 自由词 `🟢 差不多好了` → FAIL，理由「不在 F-117 五态白名单」；白名单 `🟡在飞` → PASS。
3. 实跑末行 `LEDGER-STATUS: FAIL（报告脱钩 2 条 / 状态词违规 44 条；清单 169 行）`；脱钩 2 条 D26/L1 属 N-02 另一单，不计本单。
4. `python3 -m py_compile data_scripts/check-ledger-status.py` 通过；未跑 gradle/javac/kotlinc；未做 git 写。

## 三、边界

- 只动 `data_scripts/check-ledger-status.py`；未改 S1 编号匹配口径（N-02 另单）；未动 `rule-gate.sh` / `gate-levels.json` 接线与级别。
- 扫描域仅 `docs/问题清单.md` 状态列；队列第三表、组合矩阵、报告正文用词不在本闸域。
- 44 条存量词违规归各业务单回写清单状态，本单不回写业务清单。
