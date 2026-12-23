# core / host/readingdawn 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingdawnHost` class，`core/host/readingdawn/ReadingdawnHost.kt:22`，文件 212 行 —— 晨读状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，色温渐变与 钳制回绕规则收口在本类，接线侧只能发事件不能就地改状态；适用
- `DawnSpec` data class，`core/host/readingdawn/ReadingdawnModel.kt:14`，文件 76 行 —— 晨读规格（不可变，外部只读）。 @property dawnMinute 日出时刻（当日分钟），钳到 [240, 660]（4:00–11:
- `DawnState` data class，`core/host/readingdawn/ReadingdawnModel.kt:26`，文件 76 行 —— 晨读状态快照（不可变，外部只读）。 @property spec 当前日出时刻与当前分钟；未设日出时为 Empty（判据⑥）。 @prope
- `ReadingdawnEvent` sealed interface，`core/host/readingdawn/ReadingdawnModel.kt:33`，文件 76 行 —— 事件封闭集合：设日出  推进当前分钟  复位；钳制、回绕与渐变规则收口在 [ReadingdawnHost]。 *
- `ReadingdawnMark` enum class，`core/host/readingdawn/ReadingdawnModel.kt:46`，文件 76 行 —— 本包内收口标记：常规接受  日出钳制  分钟回绕  日出前  渐变结束  拒入  非法输入。 *
- `ReadingdawnStage` enum class，`core/host/readingdawn/ReadingdawnModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（有 clamped  wrapped  preDawn） Empty（未设日出） Failed。 
- `ReadingdawnStats` data class，`core/host/readingdawn/ReadingdawnStats.kt:13`，文件 41 行 —— 晨读统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
