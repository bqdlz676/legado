# core / host/shelfbead 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BeadSpec` data class，`core/host/shelfbead/BeadModel.kt:14`，文件 80 行 —— 串珠规格（不可变，外部只读）。 @property beadPitch 珠距归一值，构造时校验 ∈ [0, 1]（判据①）。 @proper
- `BeadState` data class，`core/host/shelfbead/BeadModel.kt:32`，文件 80 行 —— 串珠状态快照（不可变，外部只读）。 @property spec 当前规格。 @property evenly 均匀度，按判据③折算并钳到 
- `BeadEvent` sealed class，`core/host/shelfbead/BeadModel.kt:40`，文件 80 行 —— 事件封闭集合：串珠线脚发动作，珠距  珠数  穿串  复位规则收口在 [ShelfbeadHost]。 *
- `BeadMark` enum class，`core/host/shelfbead/BeadModel.kt:56`，文件 80 行 —— 本包内收口标记：常规接受  越界钳制  均匀达成  同参幂等  非有限输入进 INVALID。 *
- `BeadStage` enum class，`core/host/shelfbead/BeadModel.kt:74`，文件 80 行 —— 宿主四态：Loose（初始未穿） Threaded（已穿未均匀） Even（均匀达成） Reset（已复位）。 *
- `ShelfbeadHost` class，`core/host/shelfbead/ShelfbeadHost.kt:16`，文件 198 行 —— 串珠线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，珠距  珠数钳制、 均匀度折算与均匀判定收口在本类，接线侧只能发事件
- `ShelfbeadStats` data class，`core/host/shelfbead/ShelfbeadStats.kt:12`，文件 64 行 —— 串珠统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
