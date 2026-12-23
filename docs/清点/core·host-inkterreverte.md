# core / host/inkterreverte 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkterreverteHost` class，`core/host/inkterreverte/InkterreverteHost.kt:18`，文件 244 行 —— 绿土墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，绿泥比例与研磨时长 钳制、灰绿底调折算与发黄判定收口在本类，接线侧只能
- `TerreverteSpec` data class，`core/host/inkterreverte/InkterreverteModel.kt:15`，文件 74 行 —— 绿土墨规格（不可变，外部只读）。 @property glauconiteRatio 含铁绿泥比例，钳到 [0, 1]（判据①）。 @pro
- `TerreverteState` data class，`core/host/inkterreverte/InkterreverteModel.kt:27`，文件 74 行 —— 绿土墨状态快照（不可变，外部只读）。 @property spec 当前绿土墨规格；未设绿泥时比例取下限、时长取下限（判据⑥ Empty）。
- `InkterreverteEvent` sealed interface，`core/host/inkterreverte/InkterreverteModel.kt:34`，文件 74 行 —— 事件封闭集合：排版侧发动作，绿土墨规则收口在 [InkterreverteHost]。 *
- `InkterreverteMark` enum class，`core/host/inkterreverte/InkterreverteModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  发黄  同参幂等  拒入  非有限输入进 Failed。 *
- `InkterreverteStage` enum class，`core/host/inkterreverte/InkterreverteModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  yellowed） Empty（未设绿泥） Failed。 *
- `InkterreverteStats` data class，`core/host/inkterreverte/InkterreverteStats.kt:13`，文件 39 行 —— 绿土墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
