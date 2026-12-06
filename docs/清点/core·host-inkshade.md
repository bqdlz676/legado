# core / host/inkshade 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InkshadeHost` class，`core/host/inkshade/InkshadeHost.kt:23`，文件 255 行 —— 墨阴状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，背光比  灰度钳制、 阴翳深度折算与死黑判定收口在本类，接线侧只能发事件
- `ShadeSpec` data class，`core/host/inkshade/InkshadeModel.kt:14`，文件 73 行 ⚠同名2处 —— 墨阴规格（不可变，外部只读）。 @property shadowAreaRatio 背光面比，钳到 [0, 1]（判据①）。 @proper
- `ShadeState` data class，`core/host/inkshade/InkshadeModel.kt:26`，文件 73 行 ⚠同名2处 —— 墨阴状态快照（不可变，外部只读）。 @property spec 当前墨阴规格；未设背光比时背光比恒 0、灰度 0（判据⑥ Empty 口径
- `InkshadeEvent` sealed interface，`core/host/inkshade/InkshadeModel.kt:33`，文件 73 行 —— 事件封闭集合：墨阴发动作，背光比  灰度规则收口在 [InkshadeHost]。 *
- `InkshadeMark` enum class，`core/host/inkshade/InkshadeModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  死黑  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkshadeStage` enum class，`core/host/inkshade/InkshadeModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  deadBlack） Empty（未设背光比） Failed。 *
- `InkshadeStats` data class，`core/host/inkshade/InkshadeStats.kt:12`，文件 36 行 —— 墨阴统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
