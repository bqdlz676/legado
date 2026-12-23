# core / host/bookemboss 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `BookembossHost` class，`core/host/bookemboss/BookembossHost.kt:24`，文件 204 行 —— 封面压印状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，深度钳制  角度回绕  偏置投影规则收口在本类，接线侧只能发事件不能
- `EmbossSpec` data class，`core/host/bookemboss/BookembossModel.kt:14`，文件 70 行 —— 压印规格（不可变，外部只读）。 @property depthMm 印压深度（毫米），钳到 [0.1, 1.2]，越界计 clamped（判
- `EmbossState` data class，`core/host/bookemboss/BookembossModel.kt:26`，文件 70 行 —— 压印状态快照（不可变，外部只读）。 @property spec 当前压印规格；未设深度时为 Empty（判据⑥）。 @property h
- `BookembossEvent` sealed interface，`core/host/bookemboss/BookembossModel.kt:33`，文件 70 行 —— 事件封闭集合：压印侧发动作，钳制  回绕  无压印判定规则收口在 [BookembossHost]。 *
- `BookembossMark` enum class，`core/host/bookemboss/BookembossModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  深度或偏置钳制  角度回绕  无压印  空态或 Failed 拒入。 *
- `BookembossStage` enum class，`core/host/bookemboss/BookembossModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  wrapped  flat） Empty（未设深度） Failed。 *
- `BookembossStats` data class，`core/host/bookemboss/BookembossStats.kt:12`，文件 36 行 —— 封面压印统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
