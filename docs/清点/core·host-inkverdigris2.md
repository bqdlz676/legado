# core / host/inkverdigris2 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 7 个。

- `InkverdigrisHost` class，`core/host/inkverdigris2/InkverdigrisHost.kt:8`，文件 80 行 ⚠同名2处 —— 铜绿墨 Host：用途为接收 [InkverdigrisEvent]，收口规格校验、派生量、阈值判定与四态迁移； 适用条件：纯 JVM，无 
- `VerdigrisSpec` data class，`core/host/inkverdigris2/InkverdigrisModel.kt:14`，文件 63 行 ⚠同名2处 —— 铜绿墨规格（不可变，外部只读）。 @property oxidationRatio 氧化比归一值，判据① 钳在 [0,1]。 @proper
- `InkverdigrisStage` enum class，`core/host/inkverdigris2/InkverdigrisModel.kt:25`，文件 63 行 ⚠同名2处 —— 四态穷尽（判据⑥）：未氧化 Fresh  氧化中 Oxidizing  结壳 Patina  复位 Reset。 *
- `InkverdigrisMark` enum class，`core/host/inkverdigris2/InkverdigrisModel.kt:28`，文件 63 行 ⚠同名2处 —— 处置标记：常规落改  同参幂等未改  复位。 *
- `VerdigrisState` data class，`core/host/inkverdigris2/InkverdigrisModel.kt:38`，文件 63 行 ⚠同名2处 —— 铜绿墨状态快照（不可变，外部只读）。 @property spec 当前规格。 @property patina 包浆程度归一值，判据③ 由
- `InkverdigrisEvent` sealed class，`core/host/inkverdigris2/InkverdigrisModel.kt:46`，文件 63 行 ⚠同名2处 —— 事件封闭集合：动作只经 [InkverdigrisHost.dispatch] 收口，规格校验与阈值判定不外泄。 *
- `InkverdigrisMarkEntry` data class，`core/host/inkverdigris2/InkverdigrisModel.kt:62`，文件 63 行 —— 本包内收口标记条目：记录某次处置的标记与备注，仅供审计快照使用。 *
- `InkverdigrisStats` data class，`core/host/inkverdigris2/InkverdigrisStats.kt:7`，文件 33 行 ⚠同名2处 —— 铜绿墨计数统计（monoid）：用途为累计事件次数、落改次数与幂等次数；适用条件：纯 JVM，可序列化比对。 结合律：merge(a, me
