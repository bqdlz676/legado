# 锚点卡 · 修复 InkHalfSheetBare 拖拽 fraction 除零兜底（2026-11-30）

> 用途：Q-745 修复落点与漂移锚点回源。逐字引文禁转述；下任代理复核本卡结论前必须回仓库对照行号，不得照抄本卡判断。
> 基线：工作树未提交态（开工 `git status --porcelain -- app/.../InkHalfSheetBare.kt` 为空；core/ 既有并行代理改动见主报告 §一）；报告：`docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`。

## 一、生产件落点（改后现版，2026-11-30 实读）

文件：`app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt`（212 行）

- `:98` 分母来源：`val maxHeightPx = with(LocalDensity.current) { maxHeight.toPx() }` —— `maxHeight` 为 `BoxWithConstraintsScope.maxHeight`（父级约束上界 Dp，可为 0）。
- `:99` 派生量：`val maxSheetHeightPx = maxHeightPx * SheetHostContract.Contract.MAX_HEIGHT_FRACTION`。
- `:116` 偏移只增：`if (delta > 0f) dragOffsetPx += delta`（`dragOffsetPx >= 0f`）。
- `:137` `onDragStopped = { velocity ->`
- `:138` 兜底注释（新增）：分母兜底 1px，避免除零出 ±Inf（core Drag 守卫只挡 NaN，不挡 Inf）。
- `:139` fraction（改后）：`val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx.coerceAtLeast(1f)`。
- `:140-141` `Drag` 入库；`:142-145` `Release` 判定；`:146` `dragOffsetPx = 0f`；`:147` `if (!result.next.open) onDismiss()`。

## 二、core 参照落点（只读，本单未改）

文件：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`

- `:61` `data class Drag(val fraction: Float, val velocityPxPerSec: Float) : HostAction`
- `:154` Drag 早退条件：`if (!state.open || action.fraction.isNaN())` —— 只挡 NaN，不挡 Inf。
- `:159-162` 夹持：`progress = action.fraction.coerceIn(0f, MAX_HEIGHT_FRACTION)`。
- `:203` `shouldDismiss` NaN 前置短路；`:205` 夹持；`:206-207` 判定式。
- 常数：`:93` `DISMISS_THRESHOLD=0.15f`；`:96` `DISMISS_VELOCITY_PX_PER_SEC=600f`；`:99` `MAX_HEIGHT_FRACTION=0.60f`。

## 三、判定锚点（回源用）

- 风险成立依据：全文无 `coerceAtLeast` 分母防护（`:98/:99/:101/:139` 四点）；Compose `Constraints.maxHeight` 可为 0，无生命周期非 0 保证。
- 浮点方向：`maxHeightPx=0` 且 `dragOffsetPx>0` → 负分子 / 0 = **-Inf**（非 +Inf），`coerceIn` 夹 0f → Release `0f<0.15f` 误判关闭；`dragOffsetPx=0` → 0/0=NaN，已由 Q-742 守卫丢弃。
- 选型：方案 B 分母 `coerceAtLeast(1f)`（一行、无控制流 / 无标签）；方案 A 早退丢弃坏帧留作后续升级项。

## 四、验收判据（本单已满足项）

- 本单源码改动 1 文件：`InkHalfSheetBare.kt`；numstat `2 增 1 删`；无视觉参数、无 core 改动。
- `kotlin-syntax-lint.py` → PASS（1 文件，exit 0）；`check-symbol-existence.py` → PASS（NODEF 0 / ARITY 0 / PACKAGE 0，exit 0）。
- 未验证：云端 CI 编译、单测、真机手感真值待后续；本单不声称「已修复」。

## 五、交接锚点

- 旧冻结件同类裸除（未改，待另派单）：`InkHalfSheet.kt:272`、`InkBottomSheet.kt:217`。
- 方案 B 残留：异常帧 progress 夹 0f 后 Release 仍可能误关；升级到方案 A 早退需待真实宿主接线后评估。
