# core / host/gildedglow 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `GildedGlowHost` class，`core/host/gildedglow/GildedGlowHost.kt:26`，文件 269 行 —— 暖金辉光状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① intensity 钳到 [0, 1]、radiusDp 
- `GlowMode` enum class，`core/host/gildedglow/GildedGlowModel.kt:12`，文件 98 行 —— 辉光作用模式：外缘  内缘  关闭（判据③）。 *
- `GlowSpec` data class，`core/host/gildedglow/GildedGlowModel.kt:30`，文件 98 行 ⚠同名2处 —— 辉光规格（不可变，外部只读）。 @property intensity 辉光强度，钳到 [0, 1]（判据①）。 @property rad
- `GlowState` data class，`core/host/gildedglow/GildedGlowModel.kt:43`，文件 98 行 —— 辉光状态快照（不可变，外部只读）。 @property spec 钳制之后的规格。 @property mode 当前模式名（OUTER  
- `GildedGlowEvent` sealed interface，`core/host/gildedglow/GildedGlowModel.kt:50`，文件 98 行 —— 事件封闭集合：辉光侧发动作，衰减与防抖规则收口在 [GildedGlowHost]。 *
- `GlowMark` enum class，`core/host/gildedglow/GildedGlowModel.kt:68`，文件 98 行 —— 本包内收口标记：常规接受  越界钳制  模式忽略  同时刻防抖  衰减完毕  拒入  非法模式。 *
- `GlowStage` enum class，`core/host/gildedglow/GildedGlowModel.kt:92`，文件 98 行 —— 宿主四态：Ready  Degraded（有 clamped  ignored） Empty（未触发） Failed（携带 reason）。
- `GildedGlowStats` data class，`core/host/gildedglow/GildedGlowStats.kt:13`，文件 43 行 —— 暖金辉光统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
