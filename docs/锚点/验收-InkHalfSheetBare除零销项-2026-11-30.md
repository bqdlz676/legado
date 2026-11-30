# 锚点卡 · 验收 Q-745 InkHalfSheetBare 除零兜底销项复核（2026-11-30）

> 用途：本次销项验收落点与漂移锚点回源。逐字引文禁转述；复核本卡结论前必须回仓库对照行号，不得照抄本卡判断。
> 验收报告：`docs/验收-InkHalfSheetBare除零销项-2026-11-30.md`
> 被验提交：`80a490ac070bedfdd7ca0702707efa60c9d43545`（分支 `wip/q549-q553-20261129`，父提交 `4e862c85f7d17f97c6492186348361ac676d9092`）
> 上一轮验收：`docs/验收-InkHalfSheetBare除零兜底-2026-11-30.md`（被验原提交 `31e0cba252e5bd46096de5c0280f9edcf3f44cbc`，判「有条件通过」，给 D-1/D-2/D-3/D-4）

## 一、被验报告落点（80a490ac blob 回读）

文件：`docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`（磁盘版与提交版 diff 为空）

- `L3` 锚点卡指针：`docs/锚点/修复-InkHalfSheetBare除零兜底-2026-11-30.md`（blob 在 80a490ac 与 HEAD 均存在）。
- `L269-276` §八反例三：0/0 分支行为翻转披露——改前 `0f/0f=NaN` 被 core `:154` 守卫丢弃、progress 保留、Release 保持打开；改后 `0f/1f=0f` 入库、Release `0f<0.15f` 判关。
- `L278-288` §九 守则回执：回执锚点 `InkHalfSheetBare.kt:139`、`SheetHostContract.kt:154`、提交 `31e0cba2`、命令 `python3 data_scripts/check-report-fields.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`。
- `L290-300` §十 新发现问题：5 条逐条挂状态词——已修 / 已入队 / 待裁 / 已处置 / 待裁。
- 提交范围：`git show 80a490ac --stat` = 1 file changed, 49 insertions(+)，唯一文件即本报告 md；无 `.kt` / `.py` 源码改动。

## 二、core 参照落点（HEAD 只读，本验收单未改 core）

文件：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt`

- `:93` `DISMISS_THRESHOLD = 0.15f`；`:96` `DISMISS_VELOCITY_PX_PER_SEC = 600f`；`:99` `MAX_HEIGHT_FRACTION = 0.60f`。
- `:154` Drag 早退守卫：`if (!state.open || action.fraction.isNaN())` —— 只挡 NaN，不挡 ±Inf。
- `:155` 丢弃帧：`ReduceResult(state, consumeBack = false)`，progress 不覆写、保留上一合法值。
- `:159-162` 入库：`progress = action.fraction.coerceIn(0f, MAX_HEIGHT_FRACTION)`。
- `:171` Release：`shouldDismiss(state.progress, action.velocityPxPerSec)`。
- `:203` NaN 前置短路；`:205` `clamped = fraction.coerceIn(0f, 0.60f)`；`:206-207` 判定式 `clamped < 0.15f || (clamped < 0.60f && velocity > 600f)`。

## 三、app 件落点（HEAD 现版）

文件：`app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt`

- `:139` 改后式：`val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx.coerceAtLeast(1f)`（原兜底提交 `31e0cba2` 落地，2 增 1 删）。

## 四、范围外同类裸除落点（HEAD 原式，仍无兜底，已入队）

- `app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt:272`：`val fraction = (maxSheetHeightPx - dragOffsetPx) / maxHeightPx`（冻结对照件）。
- `app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:217`：`val fraction = sheetHeightPx / maxHeightPx`。
- `app/src/main/java/io/legado/app/ui/main/chrono/PanelLiftStateMachine.kt:75`：`progress = 1f - dragDownPx / panelHeightPx`；`:85`：`val draggedFraction = dragDownPx / panelHeightPx`。

## 五、三闸实跑记录（对被验报告，真实退出码）

- `python3 data_scripts/check-report-fields.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`：退出码 `0`。
- `python3 data_scripts/check-report-receipt.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`：退出码 `0`。
- `python3 data_scripts/check-problem-finding.py docs/修复-InkHalfSheetBare除零兜底-2026-11-30.md`：退出码 `0`。

## 六、验收结论指针

- 总判定：**PASS**；D-1 / D-2 / D-3 / D-4 四项销项，其中 D-4 为入队跟踪项、不阻塞。
- 不阻塞观察三条（状态词措辞偏强、改前侧比较式简写、回执四行块格式残留）见验收报告 §八；均不翻转判定结论。回执细判残留归 `check-onboarding.py` 域，随文档归档单批量补。
- 未验证：云端 CI 编译、单测、真机手感真值待回证；本卡不声称「已修复」。
