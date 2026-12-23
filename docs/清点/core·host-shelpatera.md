# core / host/shelpatera 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelpateraHost` class，`core/host/shelpatera/ShelpateraHost.kt:17`，文件 244 行 —— 书架盘饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，盘径钳制、 浮雕锐度折算与积垢判定收口在本类，接线侧只能发事件不能就
- `PateraSpec` data class，`core/host/shelpatera/ShelpateraModel.kt:14`，文件 73 行 —— 盘饰规格（不可变，外部只读）。 @property dishDiameterMm 盘径（mm），钳到 [20, 160]（判据①）。 @pr
- `PateraState` data class，`core/host/shelpatera/ShelpateraModel.kt:26`，文件 73 行 —— 盘饰状态快照（不可变，外部只读）。 @property spec 当前盘饰规格；未设盘径时盘径恒 0、刻深 0（判据⑥ Empty 口径）。
- `ShelpateraEvent` sealed interface，`core/host/shelpatera/ShelpateraModel.kt:33`，文件 73 行 —— 事件封闭集合：书架盘饰发动作，盘饰规则收口在 [ShelpateraHost]。 *
- `ShelpateraMark` enum class，`core/host/shelpatera/ShelpateraModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  积垢  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ShelpateraStage` enum class，`core/host/shelpatera/ShelpateraModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  grimed） Empty（未设盘径） Failed。 *
- `ShelpateraStats` data class，`core/host/shelpatera/ShelpateraStats.kt:12`，文件 36 行 —— 书架盘饰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
