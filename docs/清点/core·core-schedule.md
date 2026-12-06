# core / core/schedule 类清单（机检）

类 14 个，跨文件 7 个，其中简单类名在他处另有同名 0 个。

- `BeatScheduler` object，`core/schedule/BeatScheduler.kt:15`，文件 74 行 —— 可注入时钟的节拍器（纯函数推进，零线程、零 sleep）。 为什么归 core：「到点没有」是时刻比较的纯规则，可在纯 JVM 下单测；本件
- `ScheduledBeat` data class，`core/schedule/BeatScheduler.kt:57`，文件 74 行 —— 一条节拍事件（不可变）。 @param id 稳定标识；取消  去重按 id 关联，不用 payload 当键。 @param dueAt 
- `BeatOutcome` data class，`core/schedule/BeatScheduler.kt:70`，文件 74 行 —— 一轮节拍结果（不可变）。 @param fired 本轮到点触发的事件（已按到点时刻 + id 排序）。 @param remaining 
- `PriorityTaskQueue` class，`core/schedule/PriorityTaskQueue.kt:15`，文件 94 行 —— 优先级队列式任务编排（纯函数快照迁移，零线程、零全局状态）。 为什么归 core：入队去重、取消、按 deadline  权重排序、并发上限
- `QueueTask` data class，`core/schedule/PriorityTaskQueue.kt:74`，文件 94 行 —— 一条待排任务（不可变）。 @param id 稳定标识；取消按 id 关联。 @param dedupKey 去重键；null = 不参与键
- `DispatchPlan` data class，`core/schedule/PriorityTaskQueue.kt:89`，文件 94 行 —— 一批调度方案（不可变）。 @param ready 本批可放行任务（按优先级排序）。 @param queued 排队等待任务（同序）。 @
- `RetryBackoff` object，`core/schedule/RetryBackoff.kt:16`，文件 86 行 —— 重试与退避策略（纯函数算下一次尝试时刻，零线程、零随机直读）。 为什么归 core：退避延迟 = 基数 × 指数因子^次数 × 抖动区间，是
- `JitterPort` interface，`core/schedule/RetryBackoff.kt:66`，文件 86 行 —— 抖动随机端口（可注入接缝）。 为什么单列端口：退避要可测确定性——直调 `Random` 单测无法断言精确值；注入后测试缝 返回固定单位值，
- `BackoffPolicy` data class，`core/schedule/RetryBackoff.kt:80`，文件 86 行 —— 退避策略参数（不可变）。 @param baseDelayMs 首次退避基数（毫秒）；≤0 时退避延迟恒 0。 @param maxDela
- `ScheduleConflictWindowContract` interface，`core/schedule/ScheduleConflictWindow.kt:27`，文件 372 行 —— 日程冲突检测与提醒时机判定（纯 JVM 内核，功能侧冻结项）。 〔本件定位〕给定一组半开区间日程 [ScheduleItem]、一组提前量档
- `ScheduleConflictWindow` object，`core/schedule/ScheduleConflictWindow.kt:357`，文件 372 行 —— 日程冲突判定门面（归功能侧）：规则收口在 [ScheduleConflictWindowContract.Contract]， 本对象只做门
- `ScheduleContract` interface，`core/schedule/ScheduleContract.kt:29`，文件 231 行 —— D20 阅读排班引擎契约（功能侧冻结项，纯 JVM 内核）。 边界口径同 [io.legado.app.core.host.ReadingH
- `ScheduleEngine` object，`core/schedule/ScheduleEngine.kt:22`，文件 141 行 —— 「今天该读什么」纯函数解析器（归功能侧）。 输入：时间端口 [ClockPort]（不直调系统时钟）、接线层注入的时区 [ZoneId]、排
- `ScheduleReducer` object，`core/schedule/ScheduleReducer.kt:17`，文件 94 行 —— 排班状态纯函数迁移器（归功能侧）：当前快照 + 动作 → 下一个快照。 为什么归 core：单元  记录的增删改与去重规则是零平台依赖的纯 
