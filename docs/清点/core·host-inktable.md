# core / host/inktable 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `InktableHost` class，`core/host/inktable/InktableHost.kt:24`，文件 189 行 —— 墨案状态机迁移器（纯 JVM，可单测）。 职责：接收 [InktableEvent]，依据本包冻结的迁移规则产出下一个 [InktableS
- `TableItem` data class，`core/host/inktable/InktableModel.kt:16`，文件 74 行 —— 案上单件器物。 @property name 器物名，同名列去重时以此为键（先到者保留，判据③）。 @property x 案面横向归一化坐
- `InktableState` data class，`core/host/inktable/InktableModel.kt:28`，文件 74 行 —— 书案状态快照（不可变，外部只读）。 @property items 当前案面器物，超过 6 件只留前 6 件（判据④）。 @property
- `InktableEvent` sealed interface，`core/host/inktable/InktableModel.kt:34`，文件 74 行 —— 事件封闭集合：视觉侧只发事件，钳制  去重  裁切  重映射规则收口在 [InktableHost]。 *
- `InktableMark` enum class，`core/host/inktable/InktableModel.kt:47`，文件 74 行 —— 本包内收口标记：常规接受  坐标或宽度钳制  同名去重  超量裁切  宽度重映射  非法输入拒入。 *
- `InktableStage` enum class，`core/host/inktable/InktableModel.kt:68`，文件 74 行 —— 宿主四态：Ready  Degraded（有 clamped  deduped  trimmed  remapped） Empty（无器物）
- `InktableStats` data class，`core/host/inktable/InktableStats.kt:11`，文件 35 行 —— 墨案统计快照（只读累计，不参与状态判定）。 口径：eventTotal = Host 收到的事件总数；rejectedCount = 非有限
