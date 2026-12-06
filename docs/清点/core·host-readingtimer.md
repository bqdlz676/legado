# core / host/readingtimer 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingTimerHost` class，`core/host/readingtimer/ReadingTimerHost.kt:25`，文件 208 行 —— 阅读计时状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 前台开口段累计，后台结算暂停；开口段不读时钟，起点  截止全靠
- `TimerState` data class，`core/host/readingtimer/ReadingTimerModel.kt:27`，文件 89 行 —— 计时状态快照（不可变，外部只读）。 @property sessionStartMs 当前开口段起点；null 表示后台  未开始。 @pr
- `TimerEvent` sealed interface，`core/host/readingtimer/ReadingTimerModel.kt:46`，文件 89 行 —— 计时事件封闭集合：迁移规则收口在 [ReadingTimerHost]。 *
- `TimerStage` enum class，`core/host/readingtimer/ReadingTimerModel.kt:65`，文件 89 行 —— 宿主显式状态。 [Ready] 正常计时；[Degraded] 存在被丢弃的过短片段；[Empty] 尚未开始；[Failed] 时间倒流 
- `TimerMark` enum class，`core/host/readingtimer/ReadingTimerModel.kt:73`，文件 89 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `ReadingTimerStats` data class，`core/host/readingtimer/ReadingTimerStats.kt:14`，文件 36 行 —— 阅读计时统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
