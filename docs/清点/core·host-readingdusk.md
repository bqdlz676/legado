# core / host/readingdusk 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingduskHost` class，`core/host/readingdusk/ReadingduskHost.kt:22`，文件 219 行 —— 黄昏状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，日落钳制  分钟回绕与 色温曲线收口在本类，接线侧只能发事件不能就地改状
- `DuskSpec` data class，`core/host/readingdusk/ReadingduskModel.kt:14`，文件 76 行 —— 黄昏规格（不可变，外部只读）。 @property duskMinute 日落时刻（一天内分钟数），钳到 [960, 1380]（16:00
- `DuskState` data class，`core/host/readingdusk/ReadingduskModel.kt:26`，文件 76 行 —— 黄昏状态快照（不可变，外部只读）。 @property spec 当前黄昏规格。 @property warmth 活动色温：日落前 60 
- `ReadingduskEvent` sealed interface，`core/host/readingdusk/ReadingduskModel.kt:33`，文件 76 行 —— 事件封闭集合：阅读侧发动作，日落钳制、分钟回绕与色温判定规则收口在 [ReadingduskHost]。 *
- `ReadingduskMark` enum class，`core/host/readingdusk/ReadingduskModel.kt:46`，文件 76 行 —— 本包内收口标记：常规接受  日落钳制  分钟回绕  已结束  日落前空闲  空态拒入  重复幂等。 *
- `ReadingduskStage` enum class，`core/host/readingdusk/ReadingduskModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（有 clamped  wrapped  ended） Empty（未设日落） Failed。 *
- `ReadingduskStats` data class，`core/host/readingdusk/ReadingduskStats.kt:11`，文件 39 行 —— 黄昏统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
