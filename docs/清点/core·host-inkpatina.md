# core / host/inkpatina 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkpatinaHost` class，`core/host/inkpatina/InkpatinaHost.kt:23`，文件 262 行 —— 墨锈状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，年数  氧化度钳制、 包浆折算与蚀穿判定收口在本类，接线侧只能发事件不能
- `PatinaSpec` data class，`core/host/inkpatina/InkpatinaModel.kt:14`，文件 73 行 —— 墨锈规格（不可变，外部只读）。 @property agingYears 陈化年数，钳到 [0, 200]（判据①）。 @property 
- `PatinaState` data class，`core/host/inkpatina/InkpatinaModel.kt:26`，文件 73 行 —— 墨锈状态快照（不可变，外部只读）。 @property spec 当前墨锈规格；未设年数时年数恒 0、氧化度恒 0（判据⑥ Empty 口径
- `InkpatinaEvent` sealed interface，`core/host/inkpatina/InkpatinaModel.kt:33`，文件 73 行 —— 事件封闭集合：墨锈发动作，年数  氧化度规则收口在 [InkpatinaHost]。 *
- `InkpatinaMark` enum class，`core/host/inkpatina/InkpatinaModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  蚀穿  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkpatinaStage` enum class，`core/host/inkpatina/InkpatinaModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  eroded） Empty（未设年数） Failed。 *
- `InkpatinaStats` data class，`core/host/inkpatina/InkpatinaStats.kt:12`，文件 36 行 —— 墨锈统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
