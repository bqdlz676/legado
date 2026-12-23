# core / host/lampglow 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `LampglowHost` class，`core/host/lampglow/LampglowHost.kt:24`，文件 240 行 —— 烛光晕状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① 环境亮度 level 钳到 [0, 1]，越界计 clamp
- `LampSpec` data class，`core/host/lampglow/LampglowModel.kt:19`，文件 76 行 —— 烛光规格（不可变，外部只读）。 @property warmth 暖度 [0,1]，由环境亮度反向推得：越暗越暖。 @property br
- `LampState` data class，`core/host/lampglow/LampglowModel.kt:31`，文件 76 行 —— 烛光状态快照（不可变，外部只读）。 @property spec 归一化之后的烛光规格。 @property nightMode 当前是否夜
- `LampglowEvent` sealed interface，`core/host/lampglow/LampglowModel.kt:37`，文件 76 行 —— 事件封闭集合：设环境亮度  设夜间开关  复位；迁移规则收口在 [LampglowHost]。 *
- `LampglowMark` enum class，`core/host/lampglow/LampglowModel.kt:49`，文件 76 行 —— 处置标记：常规接受  亮度钳制  色温量化  白天回落  幂等重复  拒入。 *
- `LampglowStage` enum class，`core/host/lampglow/LampglowModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded(有 clampedquantized)  Empty(未设环境)  Failed(携带 reaso
- `LampglowStats` data class，`core/host/lampglow/LampglowStats.kt:12`，文件 38 行 —— 烛光晕统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数 
