# core / host/inkplate 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InkplateHost` class，`core/host/inkplate/InkplateHost.kt:23`，文件 229 行 —— 雕版墨版状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，版数钳制、 磨损折算与补版判定收口在本类，接线侧只能发事件不能就地改
- `PlateSpec` data class，`core/host/inkplate/InkplateModel.kt:14`，文件 70 行 ⚠同名3处 —— 版片规格（不可变，外部只读）。 @property plateCount 雕版版数，钳到 [1, 500]（判据①）。 @property 
- `PlateState` data class，`core/host/inkplate/InkplateModel.kt:26`，文件 70 行 ⚠同名3处 —— 墨版状态快照（不可变，外部只读）。 @property spec 当前版片规格；未设版数时版数恒 0、印次 0（判据⑥ Empty 口径）。
- `InkplateEvent` sealed interface，`core/host/inkplate/InkplateModel.kt:33`，文件 70 行 —— 事件封闭集合：雕版发动作，版片规则收口在 [InkplateHost]。 *
- `InkplateMark` enum class，`core/host/inkplate/InkplateModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  越界钳制  需补版  同参幂等  空态拒入。 *
- `InkplateStage` enum class，`core/host/inkplate/InkplateModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  needsRecut） Empty（未设版数） Failed。 *
- `InkplateStats` data class，`core/host/inkplate/InkplateStats.kt:12`，文件 36 行 —— 雕版墨版统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
