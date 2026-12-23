# core / host/inkbistre 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkbistreHost` class，`core/host/inkbistre/InkbistreHost.kt:24`，文件 258 行 —— 焦茶墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，茶汤  烘焙温钳制、 褐润度折算与焦苦判定收口在本类，接线侧只能发事件
- `BistreSpec` data class，`core/host/inkbistre/InkbistreModel.kt:14`，文件 73 行 —— 焦茶墨规格（不可变，外部只读）。 @property teaLiquorRatio 茶汤浓度（茶汤  茶体），钳到 [0, 1]（判据①）。
- `BistreState` data class，`core/host/inkbistre/InkbistreModel.kt:26`，文件 73 行 —— 焦茶墨状态快照（不可变，外部只读）。 @property spec 当前焦茶墨规格；未设茶汤时浓度恒 0、烘焙温恒下限 60（判据⑥ Emp
- `InkbistreEvent` sealed interface，`core/host/inkbistre/InkbistreModel.kt:33`，文件 73 行 —— 事件封闭集合：焦茶墨发动作，茶汤  烘焙温规则收口在 [InkbistreHost]。 *
- `InkbistreMark` enum class，`core/host/inkbistre/InkbistreModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  焦苦  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkbistreStage` enum class，`core/host/inkbistre/InkbistreModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  bitter） Empty（未设茶汤） Failed。 *
- `InkbistreStats` data class，`core/host/inkbistre/InkbistreStats.kt:12`，文件 36 行 —— 焦茶墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
