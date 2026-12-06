# core / host/inkcochineal 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkcochinealHost` class，`core/host/inkcochineal/InkcochinealHost.kt:23`，文件 259 行 —— 胭脂虫墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，虫胶  明矾钳制、 红艳度折算与沉淀判定收口在本类，接线侧只能发事件
- `CochinealSpec` data class，`core/host/inkcochineal/InkcochinealModel.kt:14`，文件 73 行 —— 胭脂虫墨规格（不可变，外部只读）。 @property lacRatio 虫胶浓度（比值），钳到 [0, 1]（判据①）。 @propert
- `CochinealState` data class，`core/host/inkcochineal/InkcochinealModel.kt:26`，文件 73 行 —— 胭脂虫墨状态快照（不可变，外部只读）。 @property spec 当前墨色规格；未设虫胶时虫胶恒 0、明矾恒 0（判据⑥ Empty 口
- `InkcochinealEvent` sealed interface，`core/host/inkcochineal/InkcochinealModel.kt:33`，文件 73 行 —— 事件封闭集合：胭脂虫墨侧发动作，虫胶  明矾规则收口在 [InkcochinealHost]。 *
- `InkcochinealMark` enum class，`core/host/inkcochineal/InkcochinealModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  沉淀  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkcochinealStage` enum class，`core/host/inkcochineal/InkcochinealModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  precipitated） Empty（未设虫胶） Failed。 *
- `InkcochinealStats` data class，`core/host/inkcochineal/InkcochinealStats.kt:12`，文件 36 行 —— 胭脂虫墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
