# core / host/titleplate 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `TitleplateHost` class，`core/host/titleplate/TitleplateHost.kt:22`，文件 197 行 —— 题牌状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，分列与溢出判定 收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
- `PlateSpec` data class，`core/host/titleplate/TitleplateModel.kt:14`，文件 70 行 ⚠同名3处 —— 题牌规格（不可变，外部只读）。 @property title 题签文字；空白时题牌不可用，计 rejected（判据①）。 @proper
- `PlateState` data class，`core/host/titleplate/TitleplateModel.kt:26`，文件 70 行 ⚠同名3处 —— 题牌状态快照（不可变，外部只读）。 @property spec 当前题牌规格；无题时 title 为空串。 @property colum
- `TitleplateEvent` sealed interface，`core/host/titleplate/TitleplateModel.kt:33`，文件 70 行 —— 事件封闭集合：题牌侧发动作，分列  溢出  字距钳制规则收口在 [TitleplateHost]。 *
- `TitleplateMark` enum class，`core/host/titleplate/TitleplateModel.kt:46`，文件 70 行 —— 本包内收口标记：常规接受  无题拒入  字距钳制  溢出  换题保字距。 *
- `TitleplateStage` enum class，`core/host/titleplate/TitleplateModel.kt:64`，文件 70 行 —— 宿主四态：Ready  Degraded（有 clamped  overflow） Empty（无题） Failed。 *
- `TitleplateStats` data class，`core/host/titleplate/TitleplateStats.kt:12`，文件 36 行 —— 题牌统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot]
