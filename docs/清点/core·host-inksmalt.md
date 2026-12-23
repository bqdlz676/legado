# core / host/inksmalt 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InksmaltHost` class，`core/host/inksmalt/InksmaltHost.kt:18`，文件 255 行 —— 雪青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，钴料量与烧成温钳制、 明净折算与发紫判定收口在本类，接线侧只能发事件不
- `SmaltSpec` data class，`core/host/inksmalt/InksmaltModel.kt:14`，文件 73 行 ⚠同名2处 —— 雪青墨规格（不可变，外部只读）。 @property cobaltG 钴料量（g），钳到 [0, 50]（判据①）。 @property f
- `SmaltState` data class，`core/host/inksmalt/InksmaltModel.kt:26`，文件 73 行 ⚠同名2处 —— 雪青墨状态快照（不可变，外部只读）。 @property spec 当前雪青墨规格；未设钴料时钴料取下限、烧成温取下限（判据⑥ Empty）
- `InksmaltEvent` sealed interface，`core/host/inksmalt/InksmaltModel.kt:33`，文件 73 行 —— 事件封闭集合：排版侧发动作，钴料量  烧成温钳制与发紫判定收口在 [InksmaltHost]。 *
- `InksmaltMark` enum class，`core/host/inksmalt/InksmaltModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发紫  同参幂等  拒入  非法输入进 Failed。 *
- `InksmaltStage` enum class，`core/host/inksmalt/InksmaltModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  purpling） Empty（未设钴料） Failed。 *
- `InksmaltStats` data class，`core/host/inksmalt/InksmaltStats.kt:12`，文件 36 行 —— 雪青墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
