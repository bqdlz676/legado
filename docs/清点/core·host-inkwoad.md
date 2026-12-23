# core / host/inkwoad 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkwoadHost` class，`core/host/inkwoad/InkwoadHost.kt:17`，文件 251 行 —— 菘蓝墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，天数  石灰钳制、 靛蓝深度折算与发绿判定收口在本类，接线侧只能发事件
- `WoadSpec` data class，`core/host/inkwoad/InkwoadModel.kt:14`，文件 73 行 —— 菘蓝墨规格（不可变，外部只读）。 @property fermentDays 发酵天数，钳到 [1, 30]（判据①）。 @property
- `WoadState` data class，`core/host/inkwoad/InkwoadModel.kt:26`，文件 73 行 —— 菘蓝墨状态快照（不可变，外部只读）。 @property spec 当前规格；未设发酵时天数恒取下限、石灰恒取下限（判据⑥ Empty 口径
- `InkwoadEvent` sealed interface，`core/host/inkwoad/InkwoadModel.kt:33`，文件 73 行 —— 事件封闭集合：菘蓝墨发动作，天数  石灰规则收口在 [InkwoadHost]。 *
- `InkwoadMark` enum class，`core/host/inkwoad/InkwoadModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  发绿  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkwoadStage` enum class，`core/host/inkwoad/InkwoadModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  greened） Empty（未设发酵） Failed。 *
- `InkwoadStats` data class，`core/host/inkwoad/InkwoadStats.kt:12`，文件 36 行 —— 菘蓝墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
