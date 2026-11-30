# 锚点卡：N2 · problem-finding 收集函数吞 git 异常成空集

> 配对说明：本卡是门禁 ⑲ M-08 R1「编号 ↔ 锚点卡反查」的前缀编号配对卡。被验报告 `docs/修复-rc2定性第二批-2026-11-30.md` 正文首个在册缺陷号为 N2，`docs/锚点/` 按文件名前缀编号反查，故文件名以 `N2-` 起头；同体完整锚点清单见 `docs/锚点/修复-rc2定性第二批-2026-11-30.md`。

- 被验报告：`docs/修复-rc2定性第二批-2026-11-30.md`
- 任务基线：仓库 `/home/user/Doubao/chats/38454122521460994/legado`，分支 `wip/q549-q553-20261129`，HEAD `a369346345fbc69f0d0cb9b385818d8ca42e1888`（实取，未做 git 写操作）。
- 主对象 N2 口径：报告 §五「新发现问题」N2 条 —— `check-problem-finding.py` 的 `report_paths()` 在 git rev-list / status / log / show 异常时被 `except Exception: pass` 吞成空列表，随后命中 EMPTY 出口 `return 2`；按四态口径属「收集流程中途依赖失败得到 0 个 → 应归 ENV 3」，当前被静默记成空集。本单只登记入队，未改该脚本。
- 关键锚点（当前磁盘真实行号，均已 `sed -n` 回源核验、不越界）：
  - `data_scripts/check-problem-finding.py:195` —— `def report_paths() -> list[pathlib.Path]:` 定义起点。
  - `data_scripts/check-problem-finding.py:206` —— 函数体内第一处 `except Exception:` 吞异常落点。
  - `data_scripts/check-problem-finding.py:228` —— 函数体内第二处 `except Exception:`（`:229` 为 `pass`）。
  - `data_scripts/check-problem-finding.py:421` —— 吞空集后命中的 EMPTY 出口 `return 2`。
- 语义口径（冻结，不许改）：N2 为「已入队」登记项，病型与 N1（`check-test-corpus-honesty.py` `changed_files()` 同类吞异常）相同；建议后续批次让收集函数返回 `None` 表 git 断裂、空列表表真·空集，对齐 `check-onboarding.py` / `check-report-fields.py` 既有口径；本单未擅自扩面实现。
- 回源要求：N2 结论按全路径 `data_scripts/check-problem-finding.py:行号` 回源；未改 `gate-levels.json`、`rule-gate.sh` 及任何判据阈值；未跑本地编译，未做 git add/commit/push。
