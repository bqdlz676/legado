# core / host/readingscrinium2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Readingscrinium2Host` class，`core/host/readingscrinium2/Readingscrinium2Host.kt:16`，文件 152 行 —— 书匣室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，匣容  封缄度钳制、 在册匣数封顶落地与满匣封缄判定收口在本类，接线侧
- `ScriniumSpec` data class，`core/host/readingscrinium2/Readingscrinium2Model.kt:14`，文件 76 行 ⚠同名2处 —— 书匣室规格（不可变，外部只读）。 @property capsuleCount 匣容（可藏书匣上限），钳到 [1, 80]（判据①）。 @p
- `ScriniumState` data class，`core/host/readingscrinium2/Readingscrinium2Model.kt:26`，文件 76 行 ⚠同名2处 —— 书匣室状态快照（不可变，外部只读）。 @property spec 当前规格；构造入参越界在 Host 入口钳回区间。 @property 
- `Readingscrinium2Event` sealed interface，`core/host/readingscrinium2/Readingscrinium2Model.kt:33`，文件 76 行 —— 事件封闭集合：书匣室发动作，入匣  启封  封缄  复位规则收口在 [Readingscrinium2Host]。 *
- `ScriniumMark` enum class，`core/host/readingscrinium2/Readingscrinium2Model.kt:49`，文件 76 行 —— 本包内收口标记：常规接受  越界钳制  满匣封缄  同参幂等  空态拒入  非有限输入进 INVALID。 *
- `ScriniumStage` enum class，`core/host/readingscrinium2/Readingscrinium2Model.kt:70`，文件 76 行 —— 宿主四态：Empty（空匣未藏） Stored（已藏未满） Sealed（满匣封缄） Opened（已启封）。 *
- `Readingscrinium2Stats` data class，`core/host/readingscrinium2/Readingscrinium2Stats.kt:13`，文件 69 行 —— 书匣室统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消
