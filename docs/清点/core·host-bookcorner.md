# core / host/bookcorner 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `BookcornerHost` class，`core/host/bookcorner/BookcornerHost.kt:22`，文件 223 行 —— 书角折页状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，折角与标记 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件
- `CornerSpec` data class，`core/host/bookcorner/BookcornerModel.kt:14`，文件 74 行 ⚠同名2处 —— 折角规格（不可变，外部只读）。 @property angleDeg 翻折角度，钳到 [0, 180]；180 为完全翻折（判据①②）。 @
- `CornerState` data class，`core/host/bookcorner/BookcornerModel.kt:25`，文件 74 行 ⚠同名2处 —— 书角状态快照（不可变，外部只读）。 @property spec 当前折角规格；无书况时角度恒 0、marked 为 false（判据③）。
- `BookcornerEvent` sealed interface，`core/host/bookcorner/BookcornerModel.kt:31`，文件 74 行 —— 事件封闭集合：封面侧发动作，折角规则收口在 [BookcornerHost]。 *
- `BookcornerMark` enum class，`core/host/bookcorner/BookcornerModel.kt:44`，文件 74 行 —— 本包内收口标记：常规接受  越界钳制  标记强制满折  角度归零清标记  同角幂等  拒入  非有限输入进 Failed。 *
- `BookcornerStage` enum class，`core/host/bookcorner/BookcornerModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  forced  cleared） Empty（无书况） Failed。 *
- `BookcornerStats` data class，`core/host/bookcorner/BookcornerStats.kt:12`，文件 38 行 —— 书角折页统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
