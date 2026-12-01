# 锚点卡 · N05-g51 两脚本 selftest 双向夹具

> 配套报告：`docs/修复-N05-g51-两脚本selftest.md`；归属门禁 g51 自测覆盖闸 `data_scripts/check-selftest-coverage.py`。
> 依据：g51 判据「每个 `check-*.py` 须出现 `--selftest`（或 `def selftest`）；缺项登记基线且基线只许缩小」；范式参照 `data_scripts/check-ledger-status.py` 的 `selftest()` 结构。

## 一、事实锚点（文件:行，改后实录）

- `data_scripts/check-current-truth.py`
  - 核心判定：`check(root)` 第 73–130 行（C1~C6，root 入参；生产传 ROOT）。
  - 双向夹具：`selftest()` 第 134–205 行；合规夹具临时目录第 168–176 行；六条反向夹具第 179–188 行；`rmtree` 自删第 176、188 行。
  - 开关入口：`main()` 第 208–226 行；argparse `--selftest` 第 210 行。
  - 纯解析函数未动：`read()` 第 31–33 行、`module_rows()` 第 36–50 行、`table_ids()` 第 52–71 行；六词枚举 `STATES` 第 27 行。
- `data_scripts/check-feature-inventory.py`
  - 核心判定：`check(table_lines, inv_lines)` 第 56–81 行（missing / extra / ids / parse_fail 四元返回）。
  - 双向夹具：`selftest()` 第 85–133 行；临时目录第 89 行；`rmtree` 自删第 131 行。
  - 开关入口：`main()` 第 137–158 行；argparse `--selftest` 第 139 行。
  - 纯解析函数未动：`load()` 第 26–28 行、`module_ids()` 第 31–53 行；真身路径常量 `MODULE_TABLE` / `INVENTORY` 第 21–22 行。
- g51 侧锚点：`data_scripts/check-selftest-coverage.py:29-31` `has_selftest()`；基线 debt 登记 `data_scripts/selftest-baseline.json:3-7`。

## 二、可测判据

1. `python3 data_scripts/check-current-truth.py --selftest` 末行 `[selftest] 夹具已自删，双向自测通过。`，rc=0；C1~C6 六条反向各红一条，合规夹具 PASS。
2. `python3 data_scripts/check-feature-inventory.py --selftest` 末行 `[selftest] 夹具已自删，双向自测通过。`，rc=0；缺 C2 → FAIL；模块表解析 0 行 → FAIL；表外 B99 仅进 extra 警告不升级 FAIL。
3. 无开关生产通路：两脚本末行与改前基线逐行一致，rc=0（current-truth PASS 行；inventory 末行 `INVENTORY: PASS（36 个模块全部进清单）`，其上保留存量 D14 警告行）。
4. `python3 data_scripts/check-selftest-coverage.py` 末行 `SELFTEST-COVERAGE: PASS（90 个门禁中 88 已自带 selftest，2 条历史欠账待销）`，rc=0；两目标不再被点名。
5. `python3 -m py_compile` 两脚本通过；`__pycache__` 两枚 pyc 已清；临时目录无残留；未跑 gradle/javac/kotlinc；未做 git 写。

## 三、边界

- 只动上述两个脚本；未改任何判据、阈值、状态枚举与警告/FAIL 分级；未改 g51 基线 debt；未碰 `app/src`、台账与队列。
- 存量欠账 `check-drift.py` / `check-push-window.py` 另单处理；inventory 存量 D14 表外编号警告归清单维护单复核。
- 夹具编号 A1..A37 / B99 仅存在于临时目录，不回写仓内文档；本卡不构成独立验收结论，待验收代理复核。
