# core / host/inkfiligree 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkfiligreeHost` class，`core/host/inkfiligree/InkfiligreeHost.kt:23`，文件 254 行 —— 墨镂状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，孔数  细度钳制、 精微度折算与破碎判定收口在本类，接线侧只能发事件不能
- `FiligreeSpec` data class，`core/host/inkfiligree/InkfiligreeModel.kt:14`，文件 73 行 —— 镂饰规格（不可变，外部只读）。 @property openworkCount 镂空孔数，钳到 [4, 40]（判据①）。 @propert
- `FiligreeState` data class，`core/host/inkfiligree/InkfiligreeModel.kt:26`，文件 73 行 —— 镂饰状态快照（不可变，外部只读）。 @property spec 当前镂饰规格；未设镂空时孔数恒 0、细度恒 0（判据⑥ Empty 口径）
- `InkfiligreeEvent` sealed interface，`core/host/inkfiligree/InkfiligreeModel.kt:33`，文件 73 行 —— 事件封闭集合：墨镂发动作，镂空孔数  墨丝细度规则收口在 [InkfiligreeHost]。 *
- `InkfiligreeMark` enum class，`core/host/inkfiligree/InkfiligreeModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  破碎  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkfiligreeStage` enum class，`core/host/inkfiligree/InkfiligreeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  fractured） Empty（未设镂空） Failed。 *
- `InkfiligreeStats` data class，`core/host/inkfiligree/InkfiligreeStats.kt:12`，文件 36 行 —— 墨镂统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
