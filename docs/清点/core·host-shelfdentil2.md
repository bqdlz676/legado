# core / host/shelfdentil2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Shelfdentil2Host` class，`core/host/shelfdentil2/Shelfdentil2Host.kt:16`，文件 200 行 —— 檐齿状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，齿深  齿距钳制、 节奏匀称度折算与节奏达成判定收口在本类，接线侧只能发
- `DentilSpec` data class，`core/host/shelfdentil2/Shelfdentil2Model.kt:14`，文件 76 行 ⚠同名2处 —— 檐齿规格（不可变，外部只读）。 @property toothDepth 齿深归一值，钳到 [0, 1]（判据①）。 @property s
- `DentilState` data class，`core/host/shelfdentil2/Shelfdentil2Model.kt:26`，文件 76 行 ⚠同名2处 —— 檐齿状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property r
- `Shelfdentil2Event` sealed interface，`core/host/shelfdentil2/Shelfdentil2Model.kt:33`，文件 76 行 —— 事件封闭集合：檐齿发动作，齿深  齿距  凿齿规则收口在 [Shelfdentil2Host]。 *
- `DentilMark` enum class，`core/host/shelfdentil2/Shelfdentil2Model.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  节奏达成  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `DentilStage` enum class，`core/host/shelfdentil2/Shelfdentil2Model.kt:70`，文件 76 行 —— 宿主四态：Blank（初始未凿） Marked（已调参未达节奏） Rhythmical（节奏达成） Reset（已复位）。 *
- `Shelfdentil2Stats` data class，`core/host/shelfdentil2/Shelfdentil2Stats.kt:13`，文件 69 行 —— 檐齿统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费
