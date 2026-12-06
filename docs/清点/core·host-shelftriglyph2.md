# core / host/shelftriglyph2 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 7 个。

- `ShelftriglyphHost` class，`core/host/shelftriglyph2/ShelftriglyphHost.kt:8`，文件 80 行 ⚠同名2处 —— 三联槽 Host：用途为接收 [ShelftriglyphEvent]，收口规格校验、派生量、阈值判定与四态迁移； 适用条件：纯 JVM，无
- `TriglyphSpec` data class，`core/host/shelftriglyph2/ShelftriglyphModel.kt:14`，文件 63 行 ⚠同名2处 —— 三联槽规格（不可变，外部只读）。 @property grooveDepth 槽深归一值，判据① 钳在 [0,1]。 @property g
- `ShelftriglyphStage` enum class，`core/host/shelftriglyph2/ShelftriglyphModel.kt:25`，文件 63 行 ⚠同名2处 —— 四态穷尽（判据⑥）：未开槽 Blank  已开槽 Grooved  雕成 Carved  复位 Reset。 *
- `ShelftriglyphMark` enum class，`core/host/shelftriglyph2/ShelftriglyphModel.kt:28`，文件 63 行 ⚠同名2处 —— 处置标记：常规落改  同参幂等未改  复位。 *
- `TriglyphState` data class，`core/host/shelftriglyph2/ShelftriglyphModel.kt:38`，文件 63 行 ⚠同名2处 —— 三联槽状态快照（不可变，外部只读）。 @property spec 当前规格。 @property carved 雕版完成度归一值，判据③ 
- `ShelftriglyphEvent` sealed class，`core/host/shelftriglyph2/ShelftriglyphModel.kt:46`，文件 63 行 ⚠同名2处 —— 事件封闭集合：动作只经 [ShelftriglyphHost.dispatch] 收口，规格校验与阈值判定不外泄。 *
- `ShelftriglyphMarkEntry` data class，`core/host/shelftriglyph2/ShelftriglyphModel.kt:62`，文件 63 行 —— 本包内收口标记条目：记录某次处置的标记与备注，仅供审计快照使用。 *
- `ShelftriglyphStats` data class，`core/host/shelftriglyph2/ShelftriglyphStats.kt:7`，文件 33 行 ⚠同名2处 —— 三联槽计数统计（monoid）：用途为累计事件次数、落改次数与幂等次数；适用条件：纯 JVM，可序列化比对。 结合律：merge(a, me
