# 写码 W594 · 进度守卫跨设备合并与冲突裁决层（core/host/progressmerge 三包）

范围：仅新建 `core/src/main/java/io/legado/app/core/host/progressmerge/{record,merge,apply}/` 12 件主代码 + 3 件 JUnit4 测试；未改既有 progressguard 三件，未 git add/commit/push，未本地编译，未联网。

## §件头结论
- record：ProgressRecord（书 id·章序·字符下标·更新时刻 ms·设备标识·是否手动跳转）、RecordClock（逻辑时钟：时刻晚者大，同时刻设备标识字典序兜底，确定性无随机源）、RecordBundle（一台设备一批记录 + 版本号）、RecordFilter（剔非法/未来/过期，逐条留痕）。
- merge：MergeStrategy（LATEST 取最新 / FARTHEST 取最远 / MANUAL_FIRST 手动优先）、MergeResult（采纳记录 + 冲突列表 + 采纳来源设备）、MergeConflict（章序差 ≥1 或下标差 ≥阈值即冲突，阈值含边界）、MergeExplain（逐书采纳理由，空态有兜底文本）。
- apply：ApplyPlan（待写回条目按书聚合 + 幂等标记）、ApplyGuard（写回前再校验：版本未变、书仍在册、未越界；界未知不校验）、ApplyTrace（写回留痕，不可变值语义）、ApplyRetry（次数上限 + 指数退避，nowMs 入参推进）。
- 纯 JVM：无 android / IO / 文件 / 协程 / 日志 / 随机 / 系统钟；时刻由入参传入；测试仅 `org.junit.Test` + `org.junit.Assert.*`。

## §查重记录
DUP: 对照既有 `core/host/progressguard` 三件（ReadingProgress 字段口径：bookId/chapter/时刻入参；守卫原因 Ok/Stale/Regress/FutureStamped/NoBook；5 分钟未来容差）——本包独立声明字段与枚举，siblingFree 不引用既有件；字符下标口径区别于守卫的 pageInChapter；同名校验类分居不同包，无 FQN 碰撞；既有件未重写、未删改。

## §契约（类名 + 关键签名）
- record/ProgressRecord：`data class ProgressRecord(bookId, chapter, charOffset, updatedAtMs, deviceId, manualJump)`；`normalizedBookId`、`samePositionAs(other)`。
- record/RecordClock：`object RecordClock`；`compare(a,b)`、`isAfter`、`isBefore`、`latestOf(a,b)`。
- record/RecordBundle：`data class RecordBundle(deviceId, version, records)`；`recordsFor(bookId)`、`isEmpty()`。
- record/RecordFilter：`filter(records, nowMs, retentionMs=DEFAULT)`；`FilterResult(kept, dropped)`；`FilterReason` 六态；`FUTURE_TOLERANCE_MS`、`DEFAULT_RETENTION_MS`。
- merge/MergeStrategy：`enum MergeStrategy { LATEST, FARTHEST, MANUAL_FIRST }`；`select(candidates): ProgressRecord?`。
- merge/MergeConflict：`companion fun between(a,b,offsetThreshold)`；`chapterDiff`、`offsetDiff`、`isConflict`。
- merge/MergeResult：`companion fun adopt(adopted, conflicts)`；`sourceDevice`、`hasAdoption`。
- merge/MergeExplain：`companion fun explain(bookId, adopted, strategy, conflicts)`。
- apply/ApplyPlan：`data class PlanEntry(record, observedVersion, idempotent)`；`companion fun from(records, observedVersion, current)`；`byBook()`、`forBook(bookId)`。
- apply/ApplyGuard：`check(entry, currentVersion, bookExists, maxChapter, maxOffset)`；`GuardVerdictReason` 四态。
- apply/ApplyTrace：`record(bookId, deviceId, ok, reason, nowMs)`；`successCount`、`failureCount`、`Empty`。
- apply/ApplyRetry：`ApplyRetry(maxAttempts, backoffStepMs)`；`shouldRetry(attempt)`、`delayMs(attempt)`、`retryAtMs(attempt, nowMs)`、`DEFAULT`。

## §测试清单与未验证项
- ProgressMergeRecordTest 18 用例 35 断言：同时刻设备序定序、比较可复现、latestOf 取值与兜底、批次按书过滤与版本、合法保留、空白书/设备、负章负下标、未来件与容差边界、过期剔除与窗口关闭、边界时刻保留、剔除留痕。
- ProgressMergeMergeTest 15 用例 35 断言：三档策略各一例、同时刻兜底、最远章/下标/并列时钟、手动优先与回落、空候选 null、跨章冲突、阈值下不冲突、阈值等号边界、采纳来源、冲突列表保留、手动解释具名设备、空采纳解释。
- ProgressMergeApplyTest 16 用例 41 断言：缺书非幂等、同位置同来源幂等、位置/跳转来源差异非幂等、按书聚合、守卫通过/版本变更/缺书/章越界/下标越界/界未知放行、留痕计数与空表、重试次数边界、退避翻倍序列、重试时刻推进。
- 未验证：编译与单测运行待云端 CI；跨设备传输层与上层回表不属本层；旧批次格式迁移本层不做。

RECEIPT: W594 | 新建 15（main 12 + test 3）| 测试 49 用例 111 断言 | 判废 0 | 对照组 1
CI: 待云端（本地禁编译、禁 add/commit/push）
OUT: docs/写码-W594-批单-progressmerge-20261206.md
