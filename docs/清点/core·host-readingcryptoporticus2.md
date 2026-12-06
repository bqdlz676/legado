# core / host/readingcryptoporticus2 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `Readingcryptoporticus2Host` class，`core/host/readingcryptoporticus2/Readingcryptoporticus2Host.kt:20`，文件 216 行 —— 阅览室地下廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，亮度钳制、 辉光折算与巡廊完成判定收口在本类，接线侧只能发事件不
- `CryptoporticusSpec` data class，`core/host/readingcryptoporticus2/Readingcryptoporticus2Model.kt:25`，文件 90 行 ⚠同名2处 —— 地下廊规格（不可变，外部只读）。 @property bayCount 廊间总数，取值 [2, 40]：间数为巡廊完成的上限（判据①）。 @
- `CryptoporticusState` data class，`core/host/readingcryptoporticus2/Readingcryptoporticus2Model.kt:37`，文件 90 行 ⚠同名2处 —— 地下廊状态快照（不可变，外部只读）。 @property spec 当前规格（钳后取值）；未发事件时为构造基线。 @property bay
- `CryptoporticusEvent` sealed interface，`core/host/readingcryptoporticus2/Readingcryptoporticus2Model.kt:44`，文件 90 行 —— 事件封闭集合：巡廊侧发动作，地下廊规则收口在 [Readingcryptoporticus2Host]。 *
- `CryptoporticusMark` enum class，`core/host/readingcryptoporticus2/Readingcryptoporticus2Model.kt:60`，文件 90 行 —— 本包内收口标记：常规接受  越界钳制  点亮  巡廊完成  同参幂等  空态拒入  非法输入。 *
- `CryptoporticusStage` enum class，`core/host/readingcryptoporticus2/Readingcryptoporticus2Model.kt:84`，文件 90 行 —— 宿主四态：Dark（暗） Lit（点亮） Walked（巡廊完成） Sealed（已复位）。 *
- `Readingcryptoporticus2Stats` data class，`core/host/readingcryptoporticus2/Readingcryptoporticus2Stats.kt:14`，文件 69 行 —— 地下廊统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离， Host 迁移不读统计；适用条件：后续壳层接线观测打点只消
