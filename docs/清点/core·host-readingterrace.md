# core / host/readingterrace 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingterraceHost` class，`core/host/readingterrace/ReadingterraceHost.kt:22`，文件 226 行 —— 阅读露台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，露台宽  围板高钳制与 外露判定收口在本类，接线侧只能发事件不能就地
- `TerraceSpec` data class，`core/host/readingterrace/ReadingterraceModel.kt:14`，文件 70 行 —— 露台规格（不可变，外部只读）。 @property terraceWidthDp 露台宽（dp），钳到 [400, 2000]，越界计 cl
- `TerraceState` data class，`core/host/readingterrace/ReadingterraceModel.kt:26`，文件 70 行 —— 露台状态快照（不可变，外部只读）。 @property spec 当前露台规格。 @property privacy 私密感 = min(1
- `ReadingterraceEvent` sealed interface，`core/host/readingterrace/ReadingterraceModel.kt:33`，文件 70 行 —— 事件封闭集合：排版侧发动作，露台宽  围板高钳制与外露判定规则收口在 [ReadingterraceHost]。 *
- `ReadingterraceMark` enum class，`core/host/readingterrace/ReadingterraceModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  层级钳制  私密不足外露  空态或 Failed 拒入  重复幂等。 *
- `ReadingterraceStage` enum class，`core/host/readingterrace/ReadingterraceModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  exposed） Empty（未设露台宽） Failed。 *
- `ReadingterraceStats` data class，`core/host/readingterrace/ReadingterraceStats.kt:11`，文件 35 行 —— 阅读露台统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
