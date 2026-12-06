# core / host/readingspeed 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `ReadingSpeedHost` class，`core/host/readingspeed/ReadingSpeedHost.kt:27`，文件 195 行 —— 阅读速度状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 只保留窗口内样本，窗口外剔除计 pruned（判据①）； - 
- `SpeedSample` data class，`core/host/readingspeed/ReadingSpeedModel.kt:24`，文件 94 行 ⚠同名3处 —— 单条阅读样本。 @property atMs 样本时间戳（epoch 毫秒，由事件携带，Host 不取系统时钟）。 @property ch
- `SpeedState` data class，`core/host/readingspeed/ReadingSpeedModel.kt:36`，文件 94 行 —— 速度状态快照（不可变，外部只读）。 @property samples 窗口内保留的样本（按到达顺序）。 @property windowM
- `ReadingSpeedEvent` sealed interface，`core/host/readingspeed/ReadingSpeedModel.kt:53`，文件 94 行 —— 速度事件封闭集合：迁移规则收口在 [ReadingSpeedHost]。 *
- `ReadingSpeedMark` enum class，`core/host/readingspeed/ReadingSpeedModel.kt:69`，文件 94 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `ReadingSpeedStage` enum class，`core/host/readingspeed/ReadingSpeedModel.kt:79`，文件 94 行 —— 宿主显式状态：[Ready] 正常；[Degraded] 有剔除  丢弃  零跨度  裁剪；[Empty] 无样本；[Failed] 失败预
- `ReadingSpeedStats` data class，`core/host/readingspeed/ReadingSpeedStats.kt:15`，文件 41 行 —— 阅读速度统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
