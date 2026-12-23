# core / host/inksepia2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Inksepia2Host` class，`core/host/inksepia2/Inksepia2Host.kt:16`，文件 212 行 —— 乌贼墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，提取率  盐料钳制、 浓度折算与固定判定收口在本类，接线侧只能发事件不
- `SepiaSpec` data class，`core/host/inksepia2/Inksepia2Model.kt:14`，文件 81 行 ⚠同名2处 —— 乌贼墨规格（不可变，外部只读）。 @property extractRatio 墨汁提取率归一值，构造时校验 ∈ [0, 1]（判据①）。 
- `SepiaState` data class，`core/host/inksepia2/Inksepia2Model.kt:31`，文件 81 行 ⚠同名2处 —— 乌贼墨状态快照（不可变，外部只读）。 @property spec 当前规格。 @property density 墨色浓度，按判据③折算并
- `SepiaEvent` sealed class，`core/host/inksepia2/Inksepia2Model.kt:38`，文件 81 行 —— 事件封闭集合：乌贼墨发动作，提取  盐料  固定  复位规则收口在 [Inksepia2Host]。 *
- `SepiaMark` enum class，`core/host/inksepia2/Inksepia2Model.kt:54`，文件 81 行 —— 本包内收口标记：常规接受  越界钳制  固定达成  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `SepiaStage` enum class，`core/host/inksepia2/Inksepia2Model.kt:75`，文件 81 行 —— 宿主四态：Thin（初始） Thick（已调参或固定未成） Fixed（固定达成） Reset（已复位）。 *
- `Inksepia2Stats` data class，`core/host/inksepia2/Inksepia2Stats.kt:13`，文件 69 行 —— 乌贼墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
