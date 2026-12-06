# core / host/toccurrent 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `TocCurrentHost` class，`core/host/toccurrent/TocCurrentHost.kt:21`，文件 188 行 —— 当前章定位状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §3 判据）： - ReadPosition 的 chapterInde
- `ChapterRef` data class，`core/host/toccurrent/TocCurrentModel.kt:15`，文件 64 行 ⚠同名3处 —— 章节引用。 @property id 章节唯一标识。 @property index 在全量章节列表中的下标（全量下标，与折叠无关）。 @p
- `CurrentState` data class，`core/host/toccurrent/TocCurrentModel.kt:28`，文件 64 行 —— 当前定位快照（不可变，外部只读）。 @property currentId 当前章节 id；无定位时为 null。 @property sc
- `CurrentEvent` sealed interface，`core/host/toccurrent/TocCurrentModel.kt:35`，文件 64 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [TocCurrentHost]。 *
- `CurrentMark` enum class，`core/host/toccurrent/TocCurrentModel.kt:53`，文件 64 行 —— 本包内收口标记。[PLAIN] 常规；[CLAMPED] 下标或比例被钳制；[INVALID] 目标不存在；[DEGRADED] 数据被降级
- `CurrentStage` enum class，`core/host/toccurrent/TocCurrentModel.kt:58`，文件 64 行 —— 宿主四态：[Ready] 常规；[Degraded] 章节缺失或 id 重复；[Empty] 零章节；[Failed] 数据缺失。
- `TocCurrentStats` data class，`core/host/toccurrent/TocCurrentStats.kt:11`，文件 35 行 —— 当前章定位统计快照（只读累计，不参与状态判定）。 口径：eventTotal = Host 收到的每一条事件；rejectedCount 本
