# core / host/chapterrule 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ChapterruleHost` class，`core/host/chapterrule/ChapterruleHost.kt:23`，文件 228 行 —— 章节分隔线状态机迁移器（纯 JVM，可单测）。 为什么这样做：事件进、快照出，样式归一与层级回落规则收口在本类，接线侧只能发事件不能就地改状
- `ChapterRuleStyle` data class，`core/host/chapterrule/ChapterruleModel.kt:16`，文件 73 行 —— 单层分隔线样式（不可变）。 @property level 层级，域 [1, 4]；越界在 Host 侧钳回。 @property weig
- `ChapterRuleState` data class，`core/host/chapterrule/ChapterruleModel.kt:28`，文件 73 行 —— 分隔线状态快照。 @property styles 归一后的样式序列（同 level 只留先到者）。 @property activeLev
- `ChapterruleEvent` sealed interface，`core/host/chapterrule/ChapterruleModel.kt:34`，文件 73 行 —— 事件封闭集合：分隔线侧发动作，迁移规则收口在 [ChapterruleHost]。 *
- `RuleRole` enum class，`core/host/chapterrule/ChapterruleModel.kt:46`，文件 73 行 —— 本包内收口标记：常规  越界钳制  高层级强制虚线  同层去重  回落层级  输入被拒。 *
- `RuleStage` enum class，`core/host/chapterrule/ChapterruleModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  forced  deduped  fallback） Empty（无样式） 
- `ChapterruleStats` data class，`core/host/chapterrule/ChapterruleStats.kt:13`，文件 39 行 —— 章节分隔线统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒
