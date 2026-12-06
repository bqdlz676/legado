# core / host/inkviridian 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkviridianHost` class，`core/host/inkviridian/InkviridianHost.kt:24`，文件 256 行 —— 铬绿墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，氧化铬比例与时长钳制、 冷翠沉着折算与发黑判定收口在本类，接线侧只能发
- `ViridianSpec` data class，`core/host/inkviridian/InkviridianModel.kt:14`，文件 73 行 —— 铬绿墨规格（不可变，外部只读）。 @property chromeOxideRatio 氧化铬比例，钳到 [0, 1]（判据①）。 @pro
- `ViridianState` data class，`core/host/inkviridian/InkviridianModel.kt:26`，文件 73 行 —— 铬绿墨状态快照（不可变，外部只读）。 @property spec 当前铬绿墨规格；未设氧化铬时比例恒 0、时长恒下限 0（判据⑥ Empt
- `InkviridianEvent` sealed interface，`core/host/inkviridian/InkviridianModel.kt:33`，文件 73 行 —— 事件封闭集合：铬绿墨发动作，比例  时长规则收口在 [InkviridianHost]。 *
- `InkviridianMark` enum class，`core/host/inkviridian/InkviridianModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发黑  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkviridianStage` enum class，`core/host/inkviridian/InkviridianModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  blackened） Empty（未设氧化铬） Failed。 *
- `InkviridianStats` data class，`core/host/inkviridian/InkviridianStats.kt:13`，文件 39 行 —— 铬绿墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
