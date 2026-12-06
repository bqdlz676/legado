# core / host/inkazurite2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 5 个。

- `InkazuriteHost` class，`core/host/inkazurite2/InkazuriteHost.kt:15`，文件 218 行 ⚠同名2处 —— 石青墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，细度  胶料钳制、 饱和度折算与鲜妍判定收口在本类，接线侧只能发事件不
- `AzuriteSpec` data class，`core/host/inkazurite2/InkazuriteModel.kt:14`，文件 76 行 ⚠同名2处 —— 石青墨规格（不可变，外部只读）。 @property grindRatio 研磨细度归一值，钳到 [0, 1]（判据①）。 @propert
- `AzuriteState` data class，`core/host/inkazurite2/InkazuriteModel.kt:26`，文件 76 行 ⚠同名2处 —— 石青墨状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property 
- `InkazuriteEvent` sealed interface，`core/host/inkazurite2/InkazuriteModel.kt:33`，文件 76 行 ⚠同名2处 —— 事件封闭集合：石青墨发动作，细度  胶料  落胶规则收口在 [InkazuriteHost]。 *
- `AzuriteMark` enum class，`core/host/inkazurite2/InkazuriteModel.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  鲜妍达成  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `AzuriteStage` enum class，`core/host/inkazurite2/InkazuriteModel.kt:70`，文件 76 行 —— 宿主四态：Raw（初始） Ground（已入磨未臻鲜妍） Vivid（落胶成妍） Reset（已复位）。 *
- `InkazuriteStats` data class，`core/host/inkazurite2/InkazuriteStats.kt:13`，文件 69 行 ⚠同名2处 —— 石青墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
