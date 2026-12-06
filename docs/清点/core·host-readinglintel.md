# core / host/readinglintel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadinglintelHost` class，`core/host/readinglintel/ReadinglintelHost.kt:23`，文件 231 行 —— 阅读门楣状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，净空  调整 公式与钳制回落规则收口在本类，接线侧只能发事件不能就地
- `LintelSpec` data class，`core/host/readinglintel/ReadinglintelModel.kt:15`，文件 75 行 —— 门楣规格（不可变，外部只读）。 @property lintelHeightDp 楣高（dp），钳到 [120,400]，越界计 clamp
- `LintelState` data class，`core/host/readinglintel/ReadinglintelModel.kt:27`，文件 75 行 —— 门楣状态快照（不可变，外部只读）。 @property spec 当前楣高与书高；未设楣高时为 Empty（判据⑥）。 @property 
- `ReadinglintelEvent` sealed interface，`core/host/readinglintel/ReadinglintelModel.kt:34`，文件 75 行 —— 事件封闭集合：设楣高  设书高  复位；钳制、调整与幂等规则收口在 [ReadinglintelHost]。 *
- `ReadinglintelMark` enum class，`core/host/readinglintel/ReadinglintelModel.kt:47`，文件 75 行 —— 本包内收口标记：常规接受  楣高或书高钳制  需调整触发  连续相同幂等  拒入  非法输入。 *
- `ReadinglintelStage` enum class，`core/host/readinglintel/ReadinglintelModel.kt:69`，文件 75 行 —— 宿主四态：Ready  Degraded（有 clamped  adjust） Empty（未设楣高） Failed。 *
- `ReadinglintelStats` data class，`core/host/readinglintel/ReadinglintelStats.kt:13`，文件 39 行 —— 阅读门楣统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
