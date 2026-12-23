# core / host/readinglantern 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinglanternHost` class，`core/host/readinglantern/ReadinglanternHost.kt:22`，文件 233 行 —— 阅读灯笼状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，亮度  透光率钳制 与刺目判定收口在本类，接线侧只能发事件不能就地改
- `LanternSpec` data class，`core/host/readinglantern/ReadinglanternModel.kt:15`，文件 71 行 —— 灯笼规格（不可变，外部只读）。 @property wickLumen 灯芯亮度（流明），钳到 [0, 500]，越界计 clamped（判
- `LanternState` data class，`core/host/readinglantern/ReadinglanternModel.kt:27`，文件 71 行 —— 灯笼状态快照（不可变，外部只读）。 @property spec 当前灯笼规格。 @property illuminance 照度 = mi
- `ReadinglanternEvent` sealed interface，`core/host/readinglantern/ReadinglanternModel.kt:34`，文件 71 行 —— 事件封闭集合：排版侧发动作，亮度  透光率钳制与刺目判定规则收口在 [ReadinglanternHost]。 *
- `ReadinglanternMark` enum class，`core/host/readinglantern/ReadinglanternModel.kt:47`，文件 71 行 —— 本包内收口标记：常规接受  层级钳制  刺目  空态或 Failed 拒入  重复幂等。 *
- `ReadinglanternStage` enum class，`core/host/readinglantern/ReadinglanternModel.kt:65`，文件 71 行 —— 宿主四态：Ready  Degraded（有 clamped  glaring） Empty（未设灯芯） Failed。 *
- `ReadinglanternStats` data class，`core/host/readinglantern/ReadinglanternStats.kt:11`，文件 35 行 —— 阅读灯笼统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
