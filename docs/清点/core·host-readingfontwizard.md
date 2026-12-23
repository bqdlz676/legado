# core / host/readingfontwizard 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ReadingFontWizardHost` class，`core/host/readingfontwizard/ReadingFontWizardHost.kt:20`，文件 202 行 —— 阅读字体向导状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 步骤顺序推进：未选字体就 PickSize  PickWe
- `WizardStep` enum class，`core/host/readingfontwizard/ReadingFontWizardModel.kt:9`，文件 74 行 —— 向导步骤：必须按枚举顺序单向推进，Back 逐级回退。 *
- `WizardState` data class，`core/host/readingfontwizard/ReadingFontWizardModel.kt:25`，文件 74 行 —— 向导快照（不可变，外部只读）。 @property step 当前步骤。 @property family 字体家族；null 表示尚未选择
- `ReadingFontWizardEvent` sealed interface，`core/host/readingfontwizard/ReadingFontWizardModel.kt:34`，文件 74 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [ReadingFontWizardHost]。 *
- `ReadingFontWizardMark` enum class，`core/host/readingfontwizard/ReadingFontWizardModel.kt:59`，文件 74 行 —— 本包内收口标记。[PLAIN] 常规；[REJECTED] 跳步  非法确认  首步回退被拒；[INVALID] 字重非法回落； [KEPT
- `ReadingFontWizardStage` enum class，`core/host/readingfontwizard/ReadingFontWizardModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 invalid  kept） Empty（未开始） Failed（预留）。 *
- `ReadingFontWizardStats` data class，`core/host/readingfontwizard/ReadingFontWizardStats.kt:10`，文件 30 行 —— 字体向导统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 跳步  非法确认  首步回退； 非
