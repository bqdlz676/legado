# core / host/inknutgall 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InknutgallHost` class，`core/host/inknutgall/InknutgallHost.kt:23`，文件 255 行 —— 五倍子墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，单宁  铁盐钳制、 墨黑坚度折算与沉淀判定收口在本类，接线侧只能发事
- `GallnutSpec` data class，`core/host/inknutgall/InknutgallModel.kt:18`，文件 77 行 ⚠同名2处 —— 五倍子墨规格（不可变，外部只读）。 @property tanninRatio 单宁比例，钳到 [0, 1]（判据①）。 @property
- `GallnutState` data class，`core/host/inknutgall/InknutgallModel.kt:30`，文件 77 行 ⚠同名2处 —— 五倍子墨状态快照（不可变，外部只读）。 @property spec 当前五倍子墨规格；未设单宁时单宁比例恒 0、铁盐比例恒 0（判据⑥ E
- `InknutgallEvent` sealed interface，`core/host/inknutgall/InknutgallModel.kt:37`，文件 77 行 —— 事件封闭集合：五倍子墨发动作，单宁  铁盐规则收口在 [InknutgallHost]。 *
- `InknutgallMark` enum class，`core/host/inknutgall/InknutgallModel.kt:50`，文件 77 行 —— 本包内收口标记：常规接受  越界钳制  沉淀  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InknutgallStage` enum class，`core/host/inknutgall/InknutgallModel.kt:71`，文件 77 行 —— 宿主四态：Ready  Degraded（有 clamped  sediment） Empty（未设单宁） Failed。 *
- `InknutgallStats` data class，`core/host/inknutgall/InknutgallStats.kt:13`，文件 39 行 —— 五倍子墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
