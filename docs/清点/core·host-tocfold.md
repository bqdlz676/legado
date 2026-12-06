# core / host/tocfold 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `TocFoldHost` class，`core/host/tocfold/TocFoldHost.kt:24`，文件 234 行 —— 目录层级折叠状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §2 判据）： - 深度从 0 起；与父级深度不衔接（含跳级、负深度）
- `TocNode` data class，`core/host/tocfold/TocFoldModel.kt:20`，文件 74 行 —— 目录节点。 @property id 节点唯一标识。 @property title 展示标题。 @property depth 层级深度，
- `FoldState` data class，`core/host/tocfold/TocFoldModel.kt:34`，文件 74 行 ⚠同名2处 —— 折叠快照（不可变，外部只读）。 @property nodes 归一化后的全量节点，保持原始输入序。 @property collapsed
- `FoldEvent` sealed interface，`core/host/tocfold/TocFoldModel.kt:41`，文件 74 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [TocFoldHost]。 *
- `FoldMark` enum class，`core/host/tocfold/TocFoldModel.kt:62`，文件 74 行 —— 本包内收口标记。[PLAIN] 常规；[INVALID] 目标节点不存在；[DEGRADED] 数据被降级处置。 *
- `FoldStage` enum class，`core/host/tocfold/TocFoldModel.kt:68`，文件 74 行 —— 宿主四态：[Ready] 常规；[Degraded] 存在非法深度或 parentId 成环；[Empty] 零节点； [Failed] 数
- `TocFoldStats` data class，`core/host/tocfold/TocFoldStats.kt:11`，文件 35 行 —— 目录折叠统计快照（只读累计，不参与状态判定）。 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 
