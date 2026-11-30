# 锚点卡 · 实现-SheetHost边界测试补测-2026-11-30（5 条边界用例 / 只增测试）

> 用途：Q-727 审计 §3-10 三处缺口的回源锚点。逐字引文禁转述；行号以 core 源码为准，测试锚点以 `core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt` 实测为准。

## 一、逐字引文（文件:行）

### 源码真身 `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`

- `:201`：`private fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {`
- `:203`：`val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)`
- `:204`：`return clamped < c.DISMISS_THRESHOLD ||`
- `:205`：`(clamped < c.MAX_HEIGHT_FRACTION && velocityPxPerSec > c.DISMISS_VELOCITY_PX_PER_SEC)`
- `:154`：`if (!state.open) {`（Drag 早退，`:154-155`）
- `:169`：`if (!state.open) {`（Release 早退，`:169-170`）
- `:185`：`if (state.open && state.closable) {`（BackPressed 双条件，`:185-193`）
- `:93`：`const val DISMISS_THRESHOLD: Float = 0.15f`
- `:96`：`const val DISMISS_VELOCITY_PX_PER_SEC: Float = 600f`
- `:99`：`const val MAX_HEIGHT_FRACTION: Float = 0.60f`

### 审计出处 `docs/审计-core测试覆盖盘点-2026-11-30.md`

- `:178`：「`:201-205` `shouldDismiss` 边界等值未穷举：fraction 恰等于 `DISMISS_THRESHOLD` 0.15、恰等于 `MAX_HEIGHT_FRACTION` 0.60，velocity 恰等于 `DISMISS_VELOCITY_PX_PER_SEC` 600（判定为严格 `<` / `>`，等值方向易写错）。现有用例取 0.10 / 0.50 / 0.40 + 800，未卡临界值。」
- `:179`：「`:154-155` / `:169-170` 未打开态（`!state.open`）下 Drag / Release 早退原样返回：无在用例。」
- `:180`：「`:185-193` `closable=false` 时 BackPressed 不吞并、状态原样：无在用例（测试只覆盖 open+closable 与 Closed 两向）。」

## 二、用例锚点（`core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt`）

| 缺口 | 用例函数名 | 行号 | 输入 → 期望行为值 |
| --- | --- | --- | --- |
| ① 低段阈值等值 | `占屏比例恰等于低段阈值松手保持展开` | `:85-93` | `Drag(0.15f, 0f)` → `Release(0f)`；`next.open=true`，`next.progress=1f` |
| ① 速度阈值等值 | `下甩速度恰等于关闭阈值中段松手保持展开` | `:96-104` | `Drag(0.40f, 0f)` → `Release(600f)`；`next.open=true`，`next.progress=1f` |
| ① 高度上限等值 | `占屏比例恰等于高度上限快甩仍保持展开` | `:107-115` | `Drag(0.60f, 800f)` → `Release(800f)`；`next.open=true`，`next.progress=1f` |
| ② 收起态早退 | `收起态拖拽松手均原样早退` | `:118-134` | closed 态 → `Drag(0.30f, 500f)` / `Release(900f)`；`open=false`、`progress=0f`、槽位原样、`consumeBack=false` |
| ③ 不可关态返回键 | `不可关闭态返回键不吞并且状态原样` | `:137-149` | open 态 + `closable=false` + progress=0.80f → `BackPressed`；`consumeBack=false`、`open=true`、`progress=0.80f`、`closable=false`、槽位原样 |

## 三、验收判据（回源命令）

- `grep -c "@Test" core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt`：改前 5，改后 10。
- `git status --porcelain -- core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`：本单零写入；工作树既有 ` M` 为 Q-731 注释订正（numstat `8 8`，0 行代码）。
- `python3 data_scripts/kotlin-syntax-lint.py core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt` → PASS（rc=0）。
- `python3 data_scripts/check-core-purity.py` → PASS（rc=0）。
- `python3 data_scripts/check-test-fun-names.py app/src/test core/src/test` → PASS（rc=0）。
- `python3 data_scripts/check-test-source.py app/src core/src` → ERROR=0 WARN=0（rc=0）。

## 四、口径备注（防止下任误读）

- `shouldDismiss` 为 private，五条用例全部经 `SheetHostReducer.reduce` 公开入口驱动，不直调私有函数。
- `closable` 在源码中只闸 `BackPressed`（:185），不闸 Release / 快甩；任务书摘要「禁止关闭时 shouldDismiss 恒 false」与源码不符，以源码为准。
- 审计 §3-10 另列 clamp 落点缺口（:159-161），不在本单范围，挂账另派。
