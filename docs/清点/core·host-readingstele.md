# core / host/readingstele 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingsteleHost` class，`core/host/readingstele/ReadingsteleHost.kt:23`，文件 233 行 —— 阅读碑座状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，稳定性与托架 规则收口在本类，接线侧只能发事件不能就地改状态；适用条
- `SteleSpec` data class，`core/host/readingstele/ReadingsteleModel.kt:14`，文件 73 行 —— 碑座规格（不可变，外部只读）。 @property steleHeightMm 碑高 mm，钳到 [300, 2000]（判据①）。 @pr
- `SteleState` data class，`core/host/readingstele/ReadingsteleModel.kt:26`，文件 73 行 —— 碑座状态快照（不可变，外部只读）。 @property spec 当前碑座规格；未设碑高时碑高取下限、倾角取 0（判据⑥ Empty）。 @
- `ReadingsteleEvent` sealed interface，`core/host/readingstele/ReadingsteleModel.kt:33`，文件 73 行 —— 事件封闭集合：碑帖侧发动作，碑座规则收口在 [ReadingsteleHost]。 *
- `ReadingsteleMark` enum class，`core/host/readingstele/ReadingsteleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  需托架  同参幂等  拒入  非有限输入进 Failed。 *
- `ReadingsteleStage` enum class，`core/host/readingstele/ReadingsteleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  needCradle） Empty（未设碑高） Failed。 *
- `ReadingsteleStats` data class，`core/host/readingstele/ReadingsteleStats.kt:12`，文件 36 行 —— 阅读碑座统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
