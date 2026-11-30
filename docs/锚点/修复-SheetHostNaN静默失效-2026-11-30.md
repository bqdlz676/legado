# 锚点卡 · 修复 SheetHost NaN 静默失效（2026-11-30）

> 用途：Q-738 修复落点与漂移锚点回源。逐字引文禁转述；下任代理复核本卡结论前必须回仓库对照行号，不得照抄本卡判断。
> 基线：工作树未提交态（开工 `git status --porcelain -- core/` 见主报告 §一）；报告：`docs/修复-SheetHostNaN静默失效-2026-11-30.md`。

## 一、生产件落点（改后现版，2026-11-30 实读）

文件：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`

- `:154` Drag 分支早退条件：`if (!state.open || action.fraction.isNaN()) { …原样返回… }` —— NaN fraction 坏帧丢弃，进度保留上一合法值。
- `:159-162` Drag 夹持落点：`progress = action.fraction.coerceIn(0f, SheetHostContract.Contract.MAX_HEIGHT_FRACTION)`（区间未改）。
- `:171` Release 判定调用：`shouldDismiss(state.progress, action.velocityPxPerSec)`。
- `:201` `private fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean`
- `:203` NaN 守卫：`if (fraction.isNaN() || velocityPxPerSec.isNaN()) return false`
- `:205` 夹持：`val clamped = fraction.coerceIn(0f, c.MAX_HEIGHT_FRACTION)`
- `:206-207` 判定式（符号 / 阈值未改）：`clamped < c.DISMISS_THRESHOLD || (clamped < c.MAX_HEIGHT_FRACTION && velocityPxPerSec > c.DISMISS_VELOCITY_PX_PER_SEC)`
- 常数：`:93` `DISMISS_THRESHOLD=0.15f`；`:96` `DISMISS_VELOCITY_PX_PER_SEC=600f`；`:99` `MAX_HEIGHT_FRACTION=0.60f`。

## 二、测试件落点

文件：`core/src/test/java/io/legado/app/core/host/SheetHostContractTest.kt`（19 条 @Test）

- `非数字占屏比例坏帧被丢弃进度保留上一合法值`：锁 Drag NaN 坏帧不入库，进度保留 `1f`、保持展开、槽位原样。
- `非数字进度松手即使快甩也不关闭`：锁 NaN 进度经守卫短路 false，回弹 `1f`。
- `非数字速度中段松手不关闭`：锁 NaN 速度经守卫短路 false，回弹 `1f`。
- 既有 Inf 用例未动：`正无穷速度中段快甩必须关闭`（:234 附近）、`负无穷速度中段松手保持展开`（:244 附近）。

## 三、锚点漂移回填表（生产件 +2 行，插在原 :201 之后）

原 :201 点引用不变；原 :202 及以后行号 +2。共 18 处 / 10 份文档（完整命令与清单见主报告 §七-2）：

- `docs/修复-Sheet关闭判定式收口-2026-11-30.md:56` `:204`→`:206`；`:57` `:205`→`:207`；`:63` `:201-206`→`:201-208`
- `docs/反思-SheetHostNaN与Clamp边界测试-2026-11-30.md:28` `:201-206`→`:201-208`
- `docs/反思-SheetHost边界测试补测-2026-11-30.md:28` `:201-206`→`:201-208`
- `docs/实现-SheetHostNaN与Clamp边界测试-2026-11-30.md:29` `:201-206`→`:201-208`
- `docs/实现-SheetHost边界测试补测-2026-11-30.md:27` `:201-206`→`:201-208`
- `docs/实现-U6半屏常数单一源收口-2026-11-30.md:41` `:203-205`→`:203-207`
- `docs/审计-core契约横向重叠-2026-11-30.md:126` `:203`→`:205`；`:127` `:204`→`:206`；`:128` `:205`→`:207`；`:177` `:201-205`→`:201-207`；`:221` `:201-205`→`:201-207`；`:301` `:201-205`→`:201-207`
- `docs/审计-core测试覆盖盘点-2026-11-30.md:298` `:201-205`→`:201-207`
- `docs/锚点/修复-Sheet关闭判定式收口-2026-11-30.md:9` `:201-205`→`:201-207`；`:18` `:201-206`→`:201-208`
- `docs/锚点/审计-core契约横向重叠-2026-11-30.md:52` `:201-205`→`:201-207`

## 四、验收判据（本单已满足项）

- 本单源码改动 2 文件：`SheetHostContract.kt`（守卫）+ `SheetHostContractTest.kt`（3 条断言改写）。
- `kotlin-syntax-lint.py` → PASS（2 个文件）；`check-core-purity.py` → PASS（39 个 .kt）；`check-test-fun-names.py` → PASS；`check-test-source.py` → ERROR=0 WARN=0。
- `@Test` 计数改前改后均 19；判定式符号、阈值、`coerceIn` 区间未改。
