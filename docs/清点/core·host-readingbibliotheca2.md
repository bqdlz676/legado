# core / host/readingbibliotheca2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Readingbibliotheca2Host` class，`core/host/readingbibliotheca2/Readingbibliotheca2Host.kt:16`，文件 212 行 —— 藏书阁状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，架位  目录深度钳制、 充盈度折算与满架判定收口在本类，接线侧只能发事
- `BibliothecaSpec` data class，`core/host/readingbibliotheca2/Readingbibliotheca2Model.kt:14`，文件 76 行 ⚠同名2处 —— 藏书阁规格（不可变，外部只读）。 @property shelfCap 架位容量（册），钳到 [1, 500]（判据①）。 @propert
- `BibliothecaState` data class，`core/host/readingbibliotheca2/Readingbibliotheca2Model.kt:26`，文件 76 行 ⚠同名2处 —— 藏书阁状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property 
- `Readingbibliotheca2Event` sealed interface，`core/host/readingbibliotheca2/Readingbibliotheca2Model.kt:33`，文件 76 行 —— 事件封闭集合：藏书阁发动作，上架  下架  编目规则收口在 [Readingbibliotheca2Host]。 *
- `BibliothecaMark` enum class，`core/host/readingbibliotheca2/Readingbibliotheca2Model.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  满架  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `BibliothecaStage` enum class，`core/host/readingbibliotheca2/Readingbibliotheca2Model.kt:70`，文件 76 行 —— 宿主四态：Empty（空架） Shelving（在架未满） Full（满架） Sealed（已复位）。 *
- `Readingbibliotheca2Stats` data class，`core/host/readingbibliotheca2/Readingbibliotheca2Stats.kt:13`，文件 69 行 —— 藏书阁统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消
