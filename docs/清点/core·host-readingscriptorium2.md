# core / host/readingscriptorium2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `Readingscriptorium2Host` class，`core/host/readingscriptorium2/Readingscriptorium2Host.kt:17`，文件 212 行 —— 抄写室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，行数累加、锐度钳制 与写满  装订判定收口在本类，接线侧只能发事件不能
- `Scriptorium2Spec` data class，`core/host/readingscriptorium2/Readingscriptorium2Model.kt:14`，文件 73 行 —— 抄写室规格（不可变，外部只读）。 @property lineCap 抄写行数上限，钳到 [1, 200]，越界计 clamped（判据①）
- `Scriptorium2State` data class，`core/host/readingscriptorium2/Readingscriptorium2Model.kt:26`，文件 73 行 —— 抄写室状态快照（不可变，外部只读）。 @property spec 当前规格。 @property lines 已抄写行数；每次 Write
- `Readingscriptorium2Event` sealed interface，`core/host/readingscriptorium2/Readingscriptorium2Model.kt:33`，文件 73 行 —— 事件封闭集合：抄写发动作，行数累加、锐度钳制与写满  装订判定规则收口在 [Readingscriptorium2Host]。 *
- `Scriptorium2Mark` enum class，`core/host/readingscriptorium2/Readingscriptorium2Model.kt:49`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  写满  同参幂等  终态或非法输入拒入。 *
- `Scriptorium2Stage` enum class，`core/host/readingscriptorium2/Readingscriptorium2Model.kt:67`，文件 73 行 —— 宿主四态：Idle（未动笔） Writing（抄写中） CapReached（写满） Bound（已装订）。 *
- `Readingscriptorium2Stats` data class，`core/host/readingscriptorium2/Readingscriptorium2Stats.kt:12`，文件 64 行 —— 抄写室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
