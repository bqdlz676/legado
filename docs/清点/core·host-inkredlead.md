# core / host/inkredlead 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkredleadHost` class，`core/host/inkredlead/InkredleadHost.kt:22`，文件 253 行 —— 铅丹状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，细度与油比 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
- `RedleadSpec` data class，`core/host/inkredlead/InkredleadModel.kt:14`，文件 73 行 —— 丹料规格（不可变，外部只读）。 @property fineness 丹粉细度，钳到 [0, 1]，越细越接近 1（判据①）。 @prope
- `RedleadState` data class，`core/host/inkredlead/InkredleadModel.kt:26`，文件 73 行 —— 丹料状态快照（不可变，外部只读）。 @property spec 当前丹料规格；无丹况时细度恒 0、油比恒 0（判据⑥ Empty 口径）。
- `InkredleadEvent` sealed interface，`core/host/inkredlead/InkredleadModel.kt:33`，文件 73 行 —— 事件封闭集合：封面侧发动作，丹料规则收口在 [InkredleadHost]。 *
- `InkredleadMark` enum class，`core/host/inkredlead/InkredleadModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  返碱置位  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkredleadStage` enum class，`core/host/inkredlead/InkredleadModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  effloresced） Empty（未设细度） Failed。 *
- `InkredleadStats` data class，`core/host/inkredlead/InkredleadStats.kt:12`，文件 36 行 —— 铅丹统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
