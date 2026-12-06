# core / host/inkpounce 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkpounceHost` class，`core/host/inkpounce/InkpounceHost.kt:17`，文件 249 行 —— 墨扑粉状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粉量钳制、 匀细覆盖度折算与结块判定收口在本类，接线侧只能发事件不能就
- `PounceSpec` data class，`core/host/inkpounce/InkpounceModel.kt:14`，文件 73 行 —— 扑粉规格（不可变，外部只读）。 @property sootPowderG 松烟粉量（克），钳到 [0, 40]（判据①）。 @proper
- `PounceState` data class，`core/host/inkpounce/InkpounceModel.kt:26`，文件 73 行 —— 扑粉状态快照（不可变，外部只读）。 @property spec 当前扑粉规格；未设粉量时粉量恒 0、目数 0（判据⑥ Empty 口径）。
- `InkpounceEvent` sealed interface，`core/host/inkpounce/InkpounceModel.kt:33`，文件 73 行 —— 事件封闭集合：墨扑粉发动作，扑粉规则收口在 [InkpounceHost]。 *
- `InkpounceMark` enum class，`core/host/inkpounce/InkpounceModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  结块  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkpounceStage` enum class，`core/host/inkpounce/InkpounceModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  clumped） Empty（未设粉量） Failed。 *
- `InkpounceStats` data class，`core/host/inkpounce/InkpounceStats.kt:12`，文件 36 行 —— 墨扑粉统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
