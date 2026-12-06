# core / core/habit 类清单（机检）

类 10 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `GoalUnit` enum class，`core/habit/DailyGoalRebalancePlanner.kt:13`，文件 297 行 —— 阅读目标单位：分钟  页。同一裁决内目标值与各日实绩必须同单位；内核不做单位换算。 为什么独立枚举：目标口径可能是「每日阅读分钟数」也可能是
- `DayActual` data class，`core/habit/DailyGoalRebalancePlanner.kt:27`，文件 297 行 —— 近 N 日单日实绩条目（不可变纯数据；裁决函数只读它，不就地改字段）。 @param dateKey 日期字符串（由调用方给定，内核只作留痕
- `GoalPlan` data class，`core/habit/DailyGoalRebalancePlanner.kt:57`，文件 297 行 —— 目标达成与缺口摊还裁决结果（不可变）：今日达成率、剩余配额、缺口拆分、补读触发态、 未来 D 天每日追加量、超额结转裁剪与封顶标记全部落在这
- `GoalRebalanceOutcome` sealed interface，`core/habit/DailyGoalRebalancePlanner.kt:85`，文件 297 行 —— 裁决封闭三态：正常出计划  数据不足  不可受理，互斥禁 `null`。 - [Planned]：入参与历史序列可裁决，口径出齐。 - [I
- `DailyGoalRebalancePlanner` object，`core/habit/DailyGoalRebalancePlanner.kt:115`，文件 297 行 —— 阅读「每日目标达成率与缺口补读摊还」纯 JVM 内核裁决器。 为什么归 core：给定目标值、当日实绩与近 N 日历史后的达成率、缺口拆分、
- `ReadingStreak` object，`core/habit/ReadingStreak.kt:22`，文件 155 行 —— FU-262 阅读计时（自然周）纯计算内核（纯 JVM，零平台依赖；不读系统时钟，`nowMs` 一律入参）。 〔口径冻结〕 - 周起点固定
- `Interval` data class，`core/habit/ReadingStreak.kt:133`，文件 155 行 —— 一段阅读时长（不可变纯数据；非法判定见 [ReadingStreak] 口径）。 @param startMs 开始时刻（epoch 毫秒）
- `WeekStat` data class，`core/habit/ReadingStreak.kt:140`，文件 155 行 —— 单周阅读统计（不可变纯数据）。 @param weekStartMs 本周一 00:00（epoch 毫秒，本地时区）。 @param mi
- `StreakResult` data class，`core/habit/ReadingStreak.kt:149`，文件 155 行 —— 阅读计时汇总结果（不可变纯数据）。 @param weeks 按周起点升序的周统计。 @param currentStreak 当前连续有数
- `ReadingStreakTracker` object，`core/habit/ReadingStreakTracker.kt:27`，文件 298 行 —— 阅读打卡「连续天数  补签  断签」裁决器（纯 JVM 内核，零平台依赖，时刻与偏移全部由入参注入）。 为什么归 core：达标判定、连续串
