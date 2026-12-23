# core / host/inkfresco 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkfrescoHost` class，`core/host/inkfresco/InkfrescoHost.kt:23`，文件 245 行 —— 墨壁画状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，画面数  颜料厚度钳制、 层次感折算与剥落判定收口在本类，接线侧只能发
- `FrescoSpec` data class，`core/host/inkfresco/InkfrescoModel.kt:15`，文件 74 行 —— 壁画规格（不可变，外部只读）。 @property panelCount 画面数，钳到 [1, 12]（判据①）。 @property pi
- `FrescoState` data class，`core/host/inkfresco/InkfrescoModel.kt:27`，文件 74 行 —— 壁画状态快照（不可变，外部只读）。 @property spec 当前壁画规格；未设画面数时块数取下限、厚度取下限（判据⑥ Empty）。 
- `InkfrescoEvent` sealed interface，`core/host/inkfresco/InkfrescoModel.kt:34`，文件 74 行 —— 事件封闭集合：排版侧发动作，壁画规则收口在 [InkfrescoHost]。 *
- `FrescoMark` enum class，`core/host/inkfresco/InkfrescoModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  剥落  同参幂等  拒入  非有限输入进 Failed。 *
- `FrescoStage` enum class，`core/host/inkfresco/InkfrescoModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  peeling） Empty（未设画面数） Failed。 *
- `InkfrescoStats` data class，`core/host/inkfresco/InkfrescoStats.kt:12`，文件 36 行 —— 墨壁画统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
