# core / host/inkashen 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InkashenHost` class，`core/host/inkashen/InkashenHost.kt:23`，文件 256 行 —— 墨灰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，覆盖比  冷度钳制、 萧索折算与死灰判定收口在本类，接线侧只能发事件不能
- `AshenSpec` data class，`core/host/inkashen/InkashenModel.kt:14`，文件 73 行 —— 墨灰规格（不可变，外部只读）。 @property ashCoverRatio 灰面覆盖比，钳到 [0, 1]（判据①）。 @propert
- `AshenState` data class，`core/host/inkashen/InkashenModel.kt:26`，文件 73 行 —— 墨灰状态快照（不可变，外部只读）。 @property spec 当前墨灰规格；未设覆盖比时覆盖比恒 0、冷度恒 0（判据⑥ Empty 口
- `InkashenEvent` sealed interface，`core/host/inkashen/InkashenModel.kt:33`，文件 73 行 —— 事件封闭集合：墨灰发动作，覆盖比  冷度规则收口在 [InkashenHost]。 *
- `InkashenMark` enum class，`core/host/inkashen/InkashenModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  死灰  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkashenStage` enum class，`core/host/inkashen/InkashenModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  deadGray） Empty（未设覆盖比） Failed。 *
- `InkashenStats` data class，`core/host/inkashen/InkashenStats.kt:12`，文件 36 行 —— 墨灰统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
