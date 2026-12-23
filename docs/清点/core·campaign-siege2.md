# core / campaign/siege2 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `LadderOutcome` data class，`core/campaign/siege2/Ladder.kt:11`，文件 41 行 —— 云梯梯长结果快照。 @param length 梯长；invalid 兜底为墙高 @param invalid 仰角非法标记：仰角 ≤0° 
- `SiegeLadder` object，`core/campaign/siege2/Ladder.kt:26`，文件 41 行 —— 云梯高度推算器：由墙高与仰角求梯长（直角三角形，梯为斜边）。 口径与兜底： - 梯长 = 墙高  sin(仰角)；仰角 ≤0° 或 ≥90°
- `SiegeStats` data class，`core/campaign/siege2/SiegeStats.kt:11`，文件 57 行 —— 攻城画像只读快照。 @param segmentCount 累计城墙分段数 @param ladderCount 梯长计算次数 @param
- `SiegeStatsRecorder` class，`core/campaign/siege2/SiegeStats.kt:29`，文件 57 行 —— 攻城计数累加器：逐次上报城墙分段与梯长推算，快照冻结一帧。 为什么计数与求解器分件：求解器保持纯函数口径，统计由上层链路按需挂载， 互不引用
- `WallOutcome` data class，`core/campaign/siege2/Wall.kt:10`，文件 38 行 —— 城墙分段结果快照。 @param parts 各段长度表；等分后每段等长 @param segmentCount 实际分段数；invalid
- `Wall` object，`core/campaign/siege2/Wall.kt:23`，文件 38 行 —— 城墙分段器：给定总长与段数等分城墙。 口径与兜底： - 段数 ≤0 判 invalid，回退单段（整墙一段），不除零、不抛异常。 - 总长为
