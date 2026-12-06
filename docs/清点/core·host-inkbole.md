# core / host/inkbole 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkboleHost` class，`core/host/inkbole/InkboleHost.kt:17`，文件 244 行 —— 红土墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，土量钳制、 匀净度折算与夹砂判定收口在本类，接线侧只能发事件不能就地改
- `BoleSpec` data class，`core/host/inkbole/InkboleModel.kt:14`，文件 73 行 —— 红土墨规格（不可变，外部只读）。 @property boleG 红土量（g），钳到 [0, 120]（判据①）。 @property wa
- `BoleState` data class，`core/host/inkbole/InkboleModel.kt:26`，文件 73 行 —— 红土墨状态快照（不可变，外部只读）。 @property spec 当前红土墨规格；未设红土时红土量恒 0、淘洗 0（判据⑥ Empty 口
- `InkboleEvent` sealed interface，`core/host/inkbole/InkboleModel.kt:33`，文件 73 行 —— 事件封闭集合：红土墨发动作，墨色规则收口在 [InkboleHost]。 *
- `InkboleMark` enum class，`core/host/inkbole/InkboleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  夹砂  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkboleStage` enum class，`core/host/inkbole/InkboleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  sandy） Empty（未设红土） Failed。 *
- `InkboleStats` data class，`core/host/inkbole/InkboleStats.kt:12`，文件 36 行 —— 红土墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
