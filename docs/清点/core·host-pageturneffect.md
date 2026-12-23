# core / host/pageturneffect 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 3 个。

- `PageTurnEffectHost` class，`core/host/pageturneffect/PageTurnEffectHost.kt:22`，文件 209 行 —— 翻页效果迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ratio 恒钳在 [0,1]，由相对锚点的位移线性映射，随 x 单
- `TurnKind` enum class，`core/host/pageturneffect/PageTurnEffectModel.kt:17`，文件 89 行 —— 翻页手势效果种类。 [CURL] 仿真卷曲仅在横屏（宽高比 ≥ [PageTurnEffectHost.LANDSCAPE_ASPECT]）
- `TurnState` data class，`core/host/pageturneffect/PageTurnEffectModel.kt:36`，文件 89 行 ⚠同名2处 —— 翻页交互快照（不可变）。 @property kind 当前生效效果种类。 @property dragging 是否处于拖拽中。 @pro
- `PageTurnEvent` sealed interface，`core/host/pageturneffect/PageTurnEffectModel.kt:44`，文件 89 行 —— 事件封闭集合：动作只经此进入 Host，不允许外部就地改 [TurnState]。 *
- `TurnMark` enum class，`core/host/pageturneffect/PageTurnEffectModel.kt:65`，文件 89 行 ⚠同名2处 —— 事件处置标记：最近一次事件被 Host 如何收口。 *
- `TurnStage` enum class，`core/host/pageturneffect/PageTurnEffectModel.kt:83`，文件 89 行 ⚠同名2处 —— 宿主显式状态：Ready  Degraded（回落或钳制） Empty（未开始） Failed（不可解释的坏状态）。 *
- `PageTurnEffectStats` data class，`core/host/pageturneffect/PageTurnEffectStats.kt:15`，文件 37 行 —— 翻页效果统计快照（只读累计，不参与状态判定）。 口径（本包子集）： - eventTotal：Host 收到的每一条事件； - reject
