# core / host/readingdormitorium 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingdormitoriumHost` class，`core/host/readingdormitorium/ReadingdormitoriumHost.kt:23`，文件 257 行 —— 寝阁状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，铺位  熄灯钳制、 安睡折算与辗转判定收口在本类，接线侧只能发事件不能就
- `DormitoriumSpec` data class，`core/host/readingdormitorium/ReadingdormitoriumModel.kt:14`，文件 73 行 —— 寝阁规格（不可变，外部只读）。 @property cotCount 铺位数，钳到 [1, 40]（判据①）。 @property dark
- `DormitoriumState` data class，`core/host/readingdormitorium/ReadingdormitoriumModel.kt:26`，文件 73 行 —— 寝阁状态快照（不可变，外部只读）。 @property spec 当前寝阁规格；未设铺位时铺位恒 1、熄灯恒 0（判据⑥ Empty 口径）
- `ReadingdormitoriumEvent` sealed interface，`core/host/readingdormitorium/ReadingdormitoriumModel.kt:33`，文件 73 行 —— 事件封闭集合：寝阁发动作，安睡规则收口在 [ReadingdormitoriumHost]。 *
- `ReadingdormitoriumMark` enum class，`core/host/readingdormitorium/ReadingdormitoriumModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  辗转  同参幂等  空态拒入  非有限输入进 Failed。 *
- `ReadingdormitoriumStage` enum class，`core/host/readingdormitorium/ReadingdormitoriumModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  restless） Empty（未设铺位） Failed。 *
- `ReadingdormitoriumStats` data class，`core/host/readingdormitorium/ReadingdormitoriumStats.kt:12`，文件 36 行 —— 寝阁统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
