# core / host/readingapse 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingapseHost` class，`core/host/readingapse/ReadingapseHost.kt:17`，文件 252 行 —— 阅读半圆后殿状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，弧半径与龛深 钳制、围合感折算与压抑判定收口在本类，接线侧只能发
- `ApseSpec` data class，`core/host/readingapse/ReadingapseModel.kt:14`，文件 73 行 —— 后殿规格（不可变，外部只读）。 @property arcRadiusMm 弧半径（mm），钳到 [800, 4000]，越界计 clamp
- `ApseState` data class，`core/host/readingapse/ReadingapseModel.kt:26`，文件 73 行 —— 后殿状态快照（不可变，外部只读）。 @property spec 当前后殿规格。 @property enclosure 围合感 = min
- `ReadingapseEvent` sealed interface，`core/host/readingapse/ReadingapseModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，弧半径  龛深钳制与压抑判定规则收口在 [ReadingapseHost]。 *
- `ReadingapseMark` enum class，`core/host/readingapse/ReadingapseModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  层级钳制  后殿压抑  空态或 Failed 拒入  非有限输入  重复幂等。 *
- `ReadingapseStage` enum class，`core/host/readingapse/ReadingapseModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  oppressive） Empty（未设弧半径） Failed。 *
- `ReadingapseStats` data class，`core/host/readingapse/ReadingapseStats.kt:12`，文件 36 行 —— 阅读半圆后殿统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snaps
