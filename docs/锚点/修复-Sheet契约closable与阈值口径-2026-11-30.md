# 锚点卡 · Sheet 契约 closable 与阈值口径（2026-11-30）

> 用途：Q-755 X-1 / M-2 两条处置的回源。逐字引文禁转述；复核前必须回仓库对照行号。
> 报告：`docs/修复-Sheet契约closable与阈值口径-2026-11-30.md`；提交：`f46c32b1`（X-1）、`b4fd3496`（M-2）。

## 一、X-1 落点

文件：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`

- `:33` `@param closable 当前是否可关（加载 / 禁用等降级态不可由拖拽/返回键关掉）` —— 契约原文，X-1 的定性依据。
- `:174` 改后 `} else if (state.closable && shouldDismiss(state.progress, action.velocityPxPerSec)) {` —— 本单新增的 closable 前置。
- `:188` `if (state.open && state.closable)` —— BackPressed 分支，原本就有校验，作对照。
- `:48` `closable = true` —— HostState 默认值。
- `:146` `next = state.copy(open = true, progress = 1f, closable = true)` —— Open 动作把 closable 置 true。

## 二、X-1 测试落点

文件：`core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt`

- `:137` `fun \`展开但降级不可关时拖到底松手仍不关闭\`()` —— 本单新增。
- 断言四件：`open` 仍 true、`progress = 1f`、`closable` 原样 false、`contentSlots` 不变。

## 三、M-2 落点（只加注释）

同文件三处 KDoc：

- `:93` 严格 `fraction < DISMISS_THRESHOLD`，恰等于 0.15f 不算达标。
- `:97` 严格 `velocity > DISMISS_VELOCITY_PX_PER_SEC`，恰等于 600f 不算达标。
- `:101` 严格 `fraction < MAX_HEIGHT_FRACTION`，恰等于 0.60f 且速度未达标则不关闭。

三处常量赋值行原样：`DISMISS_THRESHOLD: Float = 0.15f`、`DISMISS_VELOCITY_PX_PER_SEC: Float = 600f`、`MAX_HEIGHT_FRACTION: Float = 0.60f`。

## 四、可测判据

- P1：`grep -c "state.closable && shouldDismiss" SheetHostContract.kt` = 1。
- P2：`grep -c "@Test" SheetHostContractTest.kt` = 20（原 19）。
- P3：core 总 @Test = 200（含 D20 返工 3 条）。
- P4：`kotlin-syntax-lint.py` PASS（43 文件）。
- P5：`InkBottomSheet` / `InkHalfSheetBare` 的 shouldDismiss 不含 closable —— 接线前本修复在 app 侧不生效，属已知边界。

## 五、与其他卡片的关系

- 上游：`docs/审计-core测试期望与契约一致性-2026-11-30.md`（X-1 与 M-2 的来源）。
- 下游：接线单需把 closable 传入 core reducer，否则两条 shouldDismiss 并存。
