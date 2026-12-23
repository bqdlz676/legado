# core / host/inkbamboo 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkbambooHost` class，`core/host/inkbamboo/InkbambooHost.kt:22`，文件 223 行 —— 画中墨竹状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，竹节  墨色钳制 与过满判定收口在本类，接线侧只能发事件不能就地改状
- `BambooSpec` data class，`core/host/inkbamboo/InkbambooModel.kt:15`，文件 71 行 —— 墨竹规格（不可变，外部只读）。 @property nodeCount 竹节数，钳到 [0, 120]，越界计 clamped（判据①）。 
- `BambooState` data class，`core/host/inkbamboo/InkbambooModel.kt:27`，文件 71 行 —— 墨竹状态快照（不可变，外部只读）。 @property spec 当前墨竹规格。 @property balance 画面平衡度 = min
- `InkbambooEvent` sealed interface，`core/host/inkbamboo/InkbambooModel.kt:34`，文件 71 行 —— 事件封闭集合：排版侧发动作，竹节  墨色钳制与过满判定规则收口在 [InkbambooHost]。 *
- `InkbambooMark` enum class，`core/host/inkbamboo/InkbambooModel.kt:47`，文件 71 行 —— 本包内收口标记：常规接受  层级钳制  画面过满  空态或 Failed 拒入  重复幂等。 *
- `InkbambooStage` enum class，`core/host/inkbamboo/InkbambooModel.kt:65`，文件 71 行 —— 宿主四态：Ready  Degraded（有 clamped  tooFull） Empty（未设竹节） Failed。 *
- `InkbambooStats` data class，`core/host/inkbamboo/InkbambooStats.kt:11`，文件 35 行 —— 墨竹统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
