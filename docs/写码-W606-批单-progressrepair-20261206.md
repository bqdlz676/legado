# 写码 W606 · 进度异常回退检测与修复建议层（core/host/progressrepair 三包）

范围：仅新建 `core/src/main/java/io/legado/app/core/host/progressrepair/{detect,repair,report}/` 12 件主代码 + 3 件 JUnit4 测试；未改既有 progressguard / progressmerge，未 git add/commit/push，未本地编译，未联网。

## §件头结论
- detect：AnomalyKind（章序倒退/下标越界/进度停滞/章数缩水 四类）、AnomalyThreshold（章序容差·下标滞后阈值·停滞窗口，负数钳 0，边界含等号）、AnomalyScan（同书两快照比对出异常清单，各带证据字段，跳过情形逐条入痕）、AnomalyTrace（检查条数·命中条数·跳过原因，不可变）。
- repair：RepairOption（保留旧/采用新/取中间 三档 + 触发条件）、RepairPick（按异常类型与阈值挑档，挑不出保持不动并说明）、RepairApply（不改原记录，产出新记录 + 变更说明；折中未过自检回落保旧）、RepairGuard（修复后自检：负章/越界拦截，上界未知不校验上界）。
- report：RepairReport（一书异常·选择·结果·理由，不可变）、RepairSummary（一批汇总计数，空批兜底不除零）、RepairNote（用户短句解释，禁空串）、RepairStats（修复率与回退次数快照，空批不除零）。
- 纯 JVM：无 android / androidx / IO / 文件 / 协程 / 日志 / 随机 / 系统钟；时刻由 nowMs 入参；测试仅 `org.junit.Test` + `org.junit.Assert.*`。

## §查重记录
DUP: 对照既有 `core/host/progressguard` 三件（ReadingProgress：bookId/chapter/pageInChapter/percent/updatedAtMs；守卫原因 Ok/Stale/Regress/FutureStamped/NoBook）与 `progressmerge/record/ProgressRecord`（bookId/chapter/charOffset/updatedAtMs/deviceId/manualJump）——本包独立声明 ProgressSnapshot 字段与全部枚举，siblingFree 不引用既有件；本层只做异常检测与修复建议，不做跨设备合并裁决；同名校验类分居不同包，无 FQN 碰撞；既有件未重写、未删改。

## §契约（类名 + 关键签名）
- detect/AnomalyKind：`enum AnomalyKind { CHAPTER_BACKWARD, INDEX_OUT_OF_RANGE, STALLED, CHAPTER_SHRINK }`。
- detect/AnomalyThreshold：`data class AnomalyThreshold(regressChapterLag, regressOffsetLag, stallWindowMs)`；`DEFAULT`；负数构造期钳 0。
- detect/ProgressSnapshot：`data class ProgressSnapshot(bookId, chapter, charOffset, updatedAtMs, totalChapters)`；`normalizedBookId`、`samePositionAs(other)`。
- detect/AnomalyHit：`data class AnomalyHit(kind, bookId, oldChapter, newChapter, oldOffset, newOffset, oldTotalChapters, newTotalChapters, elapsedMs, detail)`。
- detect/AnomalyScan：`object AnomalyScan`；`scan(previous, current, threshold, nowMs): ScanResult`；`ScanResult(hits, trace)`。
- detect/AnomalyTrace：`data class AnomalyTrace(checkedCount, hitCount, skippedReasons)`；`EMPTY`、`skipped(reason)`。
- repair/RepairOption：`enum RepairOption { KEEP_OLD, ADOPT_NEW, MIDDLE }`；`triggerCondition`。
- repair/RepairPick：`object RepairPick`；`pick(kind, previous, current, threshold): PickResult`；`PickResult(option, decided, reason)`。
- repair/RepairApply：`object RepairApply`；`apply(previous, current, option, maxChapter): RepairedSnapshot`；`RepairedSnapshot(source, result, option, changed, changeNote)`。
- repair/RepairGuard：`object RepairGuard`；`check(snapshot, maxChapter, maxOffset=-1)`、`isValid(...)`；`GuardVerdict` 五态。
- report/RepairReport：`data class RepairReport(bookId, anomalies, option, result, reason, note)`；`of(...)`、`anomalyCount`、`hasAnomaly`。
- report/RepairSummary：`companion fun from(reports)`；`repairRate`；`EMPTY`。
- report/RepairNote：`object RepairNote`；`explain(kind, option)`、`fallback()`。
- report/RepairStats：`data class RepairStats(totalCount, repairedCount, rollbackCount)`；`repairRate`、`rollbackRate`；`EMPTY`。

## §测试清单与未验证项
- ProgressRepairDetectTest 15 用例：四类异常各一例、下标阈值等号边界与阈值下不命中、停滞窗口等号边界、负章/超总章数边界、章数缩水、健康前进无命中、负数阈值钳 0、缺旧件/空白书号/非同书/时刻超前跳过留痕、同位置比对忽略时刻。
- ProgressRepairRepairTest 13 用例：大幅回退保旧、小幅回退折中、停滞采用新、缩水保旧、越界旧件有效保旧、双侧无效不决策、保旧不改原记录、采用新带新位置、折中取均值、自检拒负章/负下标/超章数、折中未过自检回落、同位仅刷时刻、缺侧回落保旧。
- ProgressRepairReportTest 9 用例：空批汇总零计数零修复率、聚合计数与修复率、空统计零比率、修复/回退比率、四类×三档说明非空、档位尾句匹配、兜底短句非空、异常清单快照防外部回写、报告字段齐全。
- 未验证：编译与单测运行待云端 CI；跨设备传输层与上层回表不属本层；旧进度格式迁移本层不做。

RECEIPT: W606 | 新建 15（main 12 + test 3）| 测试 37 用例 断言 ≥11/件 | 判废 0 | 对照组 2
CI: 待云端（本地禁编译、禁 add/commit/push）
OUT: docs/写码-W606-批单-progressrepair-20261206.md
