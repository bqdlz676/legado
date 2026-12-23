# core / host/inkpararealgar 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkpararealgarHost` class，`core/host/inkpararealgar/InkpararealgarHost.kt:18`，文件 251 行 —— 雌黄显色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，矿粉  日照钳制、 明黄显色折算与转橙判定收口在本类，接线侧只能发事
- `PararealgarSpec` data class，`core/host/inkpararealgar/InkpararealgarModel.kt:15`，文件 74 行 —— 雌黄颜料规格（不可变，外部只读）。 @property powderRatio 矿粉比例，钳到 [0, 1]（判据①）。 @property
- `PararealgarState` data class，`core/host/inkpararealgar/InkpararealgarModel.kt:27`，文件 74 行 —— 雌黄显色状态快照（不可变，外部只读）。 @property spec 当前规格；未设矿粉时矿粉恒取下限、日照恒取下限（判据⑥ Empty 口
- `InkpararealgarEvent` sealed interface，`core/host/inkpararealgar/InkpararealgarModel.kt:34`，文件 74 行 —— 事件封闭集合：雌黄显色发动作，矿粉  日照规则收口在 [InkpararealgarHost]。 *
- `InkpararealgarMark` enum class，`core/host/inkpararealgar/InkpararealgarModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  转橙  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkpararealgarStage` enum class，`core/host/inkpararealgar/InkpararealgarModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  orangeShift） Empty（未设矿粉） Failed。 *
- `InkpararealgarStats` data class，`core/host/inkpararealgar/InkpararealgarStats.kt:12`，文件 36 行 —— 雌黄显色统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
