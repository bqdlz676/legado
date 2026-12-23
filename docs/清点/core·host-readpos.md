# core / host/readpos 类清单（机检）

类 6 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `ReadPosHost` class，`core/host/readpos/ReadPosHost.kt:21`，文件 174 行 —— 阅读位置与翻页步进状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §2 判据）： - [PosState.pageInChapte
- `PosState` data class，`core/host/readpos/ReadPosModel.kt:15`，文件 52 行 —— 位置快照。 @property chapterIndex 当前章节下标；-1 表示尚未设章节（Empty 态）。 @property pag
- `PosEvent` sealed interface，`core/host/readpos/ReadPosModel.kt:22`，文件 52 行 —— 事件封闭集合：阅读侧发动作，迁移规则收口在 [ReadPosHost]。 *
- `PosMark` enum class，`core/host/readpos/ReadPosModel.kt:43`，文件 52 行 —— 本包内收口标记。 [PLAIN] 常规步进；[CLAMPED] 位置越界被钳在边界内；[INVALID] 非法输入  空态翻页不动作。
- `PosStage` enum class，`core/host/readpos/ReadPosModel.kt:46`，文件 52 行 —— 宿主四态：Ready  Degraded（页数缺失已按 1 处理） Empty（未设章节） Failed（携带 reason）。 *
- `ReadPosStats` data class，`core/host/readpos/ReadPosStats.kt:11`，文件 33 行 ⚠同名2处 —— 阅读位置统计只读快照（累计计数，不参与状态判定）。 口径（对齐 §5 三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事
