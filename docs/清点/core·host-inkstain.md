# core / host/inkstain 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkstainHost` class，`core/host/inkstain/InkstainHost.kt:23`，文件 247 行 —— 纸上墨渍状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，墨点半径与吸墨性钳制、 扩散折算与透背判定收口在本类，接线侧只能发事
- `StainSpec` data class，`core/host/inkstain/InkstainModel.kt:14`，文件 73 行 —— 墨渍规格（不可变，外部只读）。 @property dropRadiusMm 墨点半径（mm），钳到 [0.2, 8]（判据①）。 @pro
- `StainState` data class，`core/host/inkstain/InkstainModel.kt:26`，文件 73 行 —— 墨渍状态快照（不可变，外部只读）。 @property spec 当前墨渍规格；未设墨点时墨点半径 0、吸墨性 0（判据⑥ Empty 口径
- `InkstainEvent` sealed interface，`core/host/inkstain/InkstainModel.kt:33`，文件 73 行 —— 事件封闭集合：墨渍侧发动作，扩散规则收口在 [InkstainHost]。 *
- `InkstainMark` enum class，`core/host/inkstain/InkstainModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  透背  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkstainStage` enum class，`core/host/inkstain/InkstainModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  bleedThrough） Empty（未设墨点） Failed。 *
- `InkstainStats` data class，`core/host/inkstain/InkstainStats.kt:12`，文件 36 行 —— 纸上墨渍统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
