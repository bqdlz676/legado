# core / host/readingtablinum2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Readingtablinum2Host` class，`core/host/readingtablinum2/Readingtablinum2Host.kt:24`，文件 202 行 —— 书斋状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，架格档数  采光档钳制、 册数上下限收口与满架判定收口在本类，接线侧只能
- `TablinumSpec` data class，`core/host/readingtablinum2/Readingtablinum2Model.kt:14`，文件 76 行 ⚠同名2处 —— 书斋规格（不可变，外部只读）。 @property shelfSlots 架格档数，钳到 [1, 120]（判据①）。 @property 
- `TablinumState` data class，`core/host/readingtablinum2/Readingtablinum2Model.kt:26`，文件 76 行 ⚠同名2处 —— 书斋状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property v
- `TablinumEvent` sealed interface，`core/host/readingtablinum2/Readingtablinum2Model.kt:33`，文件 76 行 —— 事件封闭集合：书斋发动作，上架  下架  采光规则收口在 [Readingtablinum2Host]。 *
- `TablinumMark` enum class，`core/host/readingtablinum2/Readingtablinum2Model.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  满架  同参幂等  非正册数拒入  非有限输入进 INVALID。 *
- `TablinumStage` enum class，`core/host/readingtablinum2/Readingtablinum2Model.kt:70`，文件 76 行 —— 宿主四态：Bare（空架） Filling（上架未满） Full（满架） Shut（已复位）。 *
- `Readingtablinum2Stats` data class，`core/host/readingtablinum2/Readingtablinum2Stats.kt:13`，文件 69 行 —— 书斋统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费
