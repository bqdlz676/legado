# 写码 W658 · 批单 notifyqueue 三包：queueitem / throttle / deliver

## §1 范围与落地
- 单号 W658；落地 2026-12-07；仓库根 `legado/`；仅新建 `core/.../notifyqueue/{queueitem,throttle,deliver}/` 与 3 件 test，未删改既有件。
- 缺口出处：`docs/清点-功能面总账-20261207复算.md` 阅读目标面（8 / 2227，未覆盖）、推荐面（2 / 12，已覆盖二次补强）；既有 `notify/`、`schedule/`、`goal/progress/`、`recommenddeepen/` 只读复用，未改。
- core 纯 JVM：时间入参 `nowMs:Long`，不读系统时钟；禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/线程；测试只用 `org.junit.Test` + `org.junit.Assert.*`。

## §2 三包契约
- `queueitem/`：`QueueItem(key,priority,dueMs,issuedMs,canceled,body)` 空白 key / 非正时间戳拒绝；`QueueOrder` 复合排序：优先级降序 → 到期时间升序 → key 升序，同刻同分确定性落位；`QueueDedupe.prepare` 同键去重保留最新（issuedMs 大者，平票保后到），取消标记条目剔出活动队列并计数留痕；空白 key / 空表落封闭边界态。
- `throttle/`：`ThrottleEvent(type,key,issuedMs,summary)` 空白类型 / 键 / 非正时间拒绝；`MergeWindow` 同类型在合并窗内归并为一束，取最新时间戳、合并条数留痕；`ThrottleGuard.decide` 静默时段（分钟位、支持跨夜）一律抑制；跨日按 `nowMs / 天毫秒数` 重置待发计数并留痕；超日上限抑制；窗口 ≤0、时段非法落封闭边界态。
- `deliver/`：`DeliverTask(key,dueMs,graceMs,attempts,maxAttempts,payload)` 非法阈值拒绝；`DeliverState.evaluate` 四相：未到期 / 到期 / 宽限内 / 已过期，仅已过期不可投递；`DeliverRetry.onFailure` 失败回队计数 +1，未达上限按倍增退避重排，达上限判废弃；`sweep` 批量分相，过期键单列；空表 / 非法任务落封闭边界态。

## §3 测试清单
- `notifyqueue/QueueItemTest.kt`：≥11 断言；复合排序三键次序、同键去重保最新、平票保后到、取消标记剔出计数、空白 key 拒绝、空表边界、排序确定性、留痕原因、字段回读、非法时间戳拒绝。
- `notifyqueue/ThrottleGateTest.kt`：≥11 断言；同型合并束计数与最新时间戳、静默抑制、跨夜静默、跨日计数重置、超上限抑制、空输入留痕、非法事件拒绝、窗口 ≤0 拒绝、时段非法拒绝、束内键保留、确定性次序。
- `notifyqueue/DeliverDispatchTest.kt`：≥11 断言；四相判定边界、宽限内可投递、过期不可投递、失败回队计数递增、未达上限重排带退避、达上限废弃、批量分相与过期键单列、空输入留痕、非法任务拒绝、退避倍增、字段回读。

## §4 边界与未验证
- 空表、空白键 / 类型、时间戳非正 / 倒流、窗口 ≤0、静默起止越界 / 相等、宽限为 0、attempts 越界、撞上限、跨日、同刻平票均有显式口径；无空白态与崩溃路径。
- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未 JVM 实跑，编译与结果待云端 CI。
- 未接上层通知渠道与存储；合并窗、静默时段、退避基数、日上限由接线层可调，本层不维护队列持久化与发送记录。

DUP: 与既有 `notify/UpdateNotifyThrottle`（UpdateEvent/BookSummary/DeferReason/DeferredBook/ThrottleResult）、`schedule/PriorityTaskQueue`（QueueTask/DispatchPlan）、`schedule/RetryBackoff`（BackoffPolicy）、`schedule/ScheduleConflictWindow`、`schedule/BeatScheduler`（ScheduledBeat/BeatOutcome）、`goal/progress/{judge,streak,target}`、`recommenddeepen/{similar,diversify,coldstart}` 并存对照，不删不改不判废；同名近义符号按 FQN 隔离——`queueitem.QueueItem/QueueOrder/QueueDedupe/QueueResult`、`throttle.ThrottleEvent/MergeWindow/ThrottleGuard/ThrottleDecision`、`deliver.DeliverTask/DeliverState/DeliverRetry/DeliverResult`；测试 import 到子包级，不跨包引用。
RECEIPT: W658 | 新建 15 | 测试 94 断言（28/31/35）| 判废 0 | 对照组 0
CI: 待云端 CI 编译与单测；本单未 commit/push/add。
OUT: 12 main + 3 test 落 `core/src/main|test/java/io/legado/app/core/notifyqueue/`。
