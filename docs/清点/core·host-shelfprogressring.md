# core / host/shelfprogressring 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ShelfprogressringHost` class，`core/host/shelfprogressring/ShelfprogressringHost.kt:23`，文件 181 行 —— 书架进度环状态机迁移器（纯 JVM，可单测）：事件进、不可变快照出；弧长折算收口在本类，不读系统时钟。 迁移要点（对应派单判据）： - 判据
- `RingSpec` data class，`core/host/shelfprogressring/ShelfprogressringModel.kt:11`，文件 58 行 —— 进度环规格：[read] 已读页数，[total] 总页数（>0 为已开卷）；[snapped] 是否吸附刻度。
- `RingState` data class，`core/host/shelfprogressring/ShelfprogressringModel.kt:21`，文件 58 行 —— 进度环状态快照：[spec] 为页数与吸附开关，[arcTurns] 为弧长折算的十二分位格数，恒 ∈ [0,12]。 不可变，外部只读。
- `RingEvent` sealed interface，`core/host/shelfprogressring/ShelfprogressringModel.kt:27`，文件 58 行 —— 事件封闭集合：书架侧发动作，弧长折算收口在 [ShelfprogressringHost]。 *
- `RingMark` enum class，`core/host/shelfprogressring/ShelfprogressringModel.kt:43`，文件 58 行 —— 本包内收口标记。 [PLAIN] 常规接受；[REJECTED] 总页数 ≤0 环不可用；[CLAMPED] 已读页越界被钳； [SNAPP
- `RingStage` enum class，`core/host/shelfprogressring/ShelfprogressringModel.kt:52`，文件 58 行 —— 宿主四态：Ready  Degraded（有 clampedremapped） Empty（未开卷） Failed（契约对称预留）。 *
- `ShelfprogressringStats` data class，`core/host/shelfprogressring/ShelfprogressringStats.kt:11`，文件 35 行 —— 进度环统计只读快照（累计计数，不参与状态判定）；data class 由编译器生成 copyequalshashCodetoString，本
