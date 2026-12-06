# core / host/inkweld 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkweldHost` class，`core/host/inkweld/InkweldHost.kt:17`，文件 247 行 —— 木犀草墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，草量与明矾比钳制、 澄黄明亮折算与沉淀判定收口在本类，接线侧只能发事
- `WeldSpec` data class，`core/host/inkweld/InkweldModel.kt:14`，文件 73 行 —— 木犀草墨规格（不可变，外部只读）。 @property weldG 木犀草量（g），钳到 [0, 70]，越界计 clamped（判据①）。
- `WeldState` data class，`core/host/inkweld/InkweldModel.kt:26`，文件 73 行 —— 木犀草墨状态快照（不可变，外部只读）。 @property spec 当前木犀草量与明矾比；未设草量时草量取下限、明矾比取下限（判据⑥ Em
- `InkweldEvent` sealed interface，`core/host/inkweld/InkweldModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，草量  明矾比钳制与沉淀判定收口在 [InkweldHost]。 *
- `InkweldMark` enum class，`core/host/inkweld/InkweldModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  沉淀  同参幂等  拒入  非法输入进 Failed。 *
- `InkweldStage` enum class，`core/host/inkweld/InkweldModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  settled） Empty（未设草量） Failed。 *
- `InkweldStats` data class，`core/host/inkweld/InkweldStats.kt:12`，文件 36 行 —— 木犀草墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
