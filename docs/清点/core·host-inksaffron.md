# core / host/inksaffron 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InksaffronHost` class，`core/host/inksaffron/InksaffronHost.kt:23`，文件 262 行 —— 番红花状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，占比  温度钳制、 金黄折算与褐变判定收口在本类，接线侧只能发事件不能
- `SaffronSpec` data class，`core/host/inksaffron/InksaffronModel.kt:14`，文件 73 行 —— 番红花规格（不可变，外部只读）。 @property threadRatio 花丝占比，钳到 [0, 1]（判据①）。 @property 
- `SaffronState` data class，`core/host/inksaffron/InksaffronModel.kt:26`，文件 73 行 —— 番红花状态快照（不可变，外部只读）。 @property spec 当前番红花规格；未设花丝时占比恒 0、温度恒 30（判据⑥ Empty 
- `InksaffronEvent` sealed interface，`core/host/inksaffron/InksaffronModel.kt:33`，文件 73 行 —— 事件封闭集合：番红花发动作，金黄规则收口在 [InksaffronHost]。 *
- `InksaffronMark` enum class，`core/host/inksaffron/InksaffronModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  褐变  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InksaffronStage` enum class，`core/host/inksaffron/InksaffronModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  browned） Empty（未设花丝） Failed。 *
- `InksaffronStats` data class，`core/host/inksaffron/InksaffronStats.kt:12`，文件 36 行 —— 番红花统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
