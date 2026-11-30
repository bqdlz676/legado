# 锚点卡 · 验收 Q-745 InkHalfSheetBare 除零兜底（2026-11-30）

> 用途：独立验收落点与漂移锚点回源。逐字引文禁转述；复核本卡结论前必须回仓库对照行号，不得照抄本卡判断。
> 验收报告：`docs/验收-InkHalfSheetBare除零兜底-2026-11-30.md`
> 被验提交：`31e0cba252e5bd46096de5c0280f9edcf3f44cbc`（分支 `wip/q549-q553-20261129`）

## 一、被验生产件落点（HEAD 现版，2026-11-30 实读）

文件：`app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt`（212 行）

- `:97` `BoxWithConstraints(modifier = modifier.fillMaxSize())`
- `:98` 分母来源：`val maxHeightPx = with(LocalDensity.current) { maxHeight.toPx() }` —— `maxHeight` 为 `BoxWithConstraintsScope.maxHeight`（父级约束上界 Dp，可为 0）。
- `:99` 派生量：`val maxSheetHeightPx = maxHeightPx * SheetHostContract.Contract.MAX_HEIGHT_FRACTION`。
- `:116` 偏移只增：`if (delta > 0f) dragOffsetPx += delta`（`dragOffsetPx >= 0f`，构造上不可为负）。
- `:137` `onDragStopped = { velocity ->`
- `:138` 兜底注释（新增）：分母兜底 1px，避免除零出 ±Inf（core Drag 守卫只挡 NaN，不挡 Inf）。
- `:139` fraction（改后）：`val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx.coerceAtLeast(1f)`。
- `:140-141` `HostAction.Drag(fraction, velocity)` 入库；`:143-145` `HostAction.Release(velocity)` 判定；`:146` `dragOffsetPx = 0f`；`:147` `if (!result.next.open) onDismiss()`。

## 二、core 参照落点（只读，本单未改）

文件：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`

- `:61` `data class Drag(val fraction: Float, val velocityPxPerSec: Float) : HostAction`
- `:154` Drag 早退：`if (!state.open || action.fraction.isNaN())` —— 只挡 NaN，不挡 Inf。
- `:159`-`:162` 夹持：`progress = action.fraction.coerceIn(0f, MAX_HEIGHT_FRACTION)`。
- `:168`-`:182` Release 分支；`:201` `shouldDismiss` 私有函数。
- `:203` NaN 前置短路；`:205` 夹持；`:206`-`:207` 判定式 `clamped < 0.15f || (clamped < 0.60f && velocity > 600f)`。
- 常数：`:93` `DISMISS_THRESHOLD=0.15f`；`:96` `DISMISS_VELOCITY_PX_PER_SEC=600f`；`:99` `MAX_HEIGHT_FRACTION=0.60f`。

## 三、三分支复算锚点（改前裸除，float32）

- A：`h=0, off=0` → `0/0=NaN` → `:154` 丢弃，progress 保留 1f → Release 保持。
- B：`h=0, off>0` → 负 / 0 = `-Inf` → 夹持 0f → Release `0f<0.15f` 误关。
- C：`h=0, off<0` → 正 / 0 = `+Inf` → 夹持 0.6f → Release 保持（当前实现 off 不可为负，不可达）。

## 四、同类遗留落点（范围外，已入队待另单）

- `app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:272`：`(maxSheetHeightPx - dragOffsetPx) / maxHeightPx`，裸除（冻结对照件）。
- `app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:217`：`sheetHeightPx / maxHeightPx`，裸除；分母来源 `InkBottomSheet.kt:137`。
- `app/src/main/java/io/legado/app/ui/main/chrono/PanelLiftStateMachine.kt:75`、`:85`：`dragDownPx / panelHeightPx`，无兜底。

## 五、验收结论指针

- 总判定：**有条件通过**；条件与缺陷编号见验收报告 §七（D-1 文档新发现问题节 / D-2 锚点卡指针与回执块 / D-3 分支 A 翻转披露 / D-4 范围外遗留入队）。
- 机检记录：验收报告 §十 附三个门禁脚本真实退出码。
- 未验证：云端 CI 编译、单测、真机手感真值待回证；本卡不声称「已修复」。
