# core / host/inkcharcoal 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkcharcoalHost` class，`core/host/inkcharcoal/InkcharcoalHost.kt:23`，文件 254 行 —— 墨炭状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，炭块数  墨黑度钳制、 沉厚度折算与焦死判定收口在本类，接线侧只能发事件
- `CharcoalSpec` data class，`core/host/inkcharcoal/InkcharcoalModel.kt:14`，文件 73 行 —— 墨炭规格（不可变，外部只读）。 @property carbonBlockCount 炭块数，钳到 [1, 20]（判据①）。 @prope
- `CharcoalState` data class，`core/host/inkcharcoal/InkcharcoalModel.kt:26`，文件 73 行 —— 墨炭状态快照（不可变，外部只读）。 @property spec 当前墨炭规格；未设炭块时块数恒下限 1、黑度恒 0（判据⑥ Empty 口
- `InkcharcoalEvent` sealed interface，`core/host/inkcharcoal/InkcharcoalModel.kt:33`，文件 73 行 —— 事件封闭集合：墨炭发动作，炭块数  墨黑度规则收口在 [InkcharcoalHost]。 *
- `InkcharcoalMark` enum class，`core/host/inkcharcoal/InkcharcoalModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  焦死  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkcharcoalStage` enum class，`core/host/inkcharcoal/InkcharcoalModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  scorched） Empty（未设炭块） Failed。 *
- `InkcharcoalStats` data class，`core/host/inkcharcoal/InkcharcoalStats.kt:12`，文件 36 行 —— 墨炭统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
