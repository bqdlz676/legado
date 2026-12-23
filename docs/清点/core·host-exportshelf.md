# core / host/exportshelf 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ExportShelfHost` class，`core/host/exportshelf/ExportShelfHost.kt:22`，文件 243 行 —— 书架导出状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 判据①：空选择时 [ExportShelfEvent.SetF
- `ExportFormat` enum class，`core/host/exportshelf/ExportShelfModel.kt:9`，文件 87 行 —— 导出格式三态：纯文本  逗号分隔表  JSON。 *
- `ExportRow` data class，`core/host/exportshelf/ExportShelfModel.kt:22`，文件 87 行 —— 待导出书目行。 @property id 书号；选择与去重按此键。 @property title 书名；CSV 下含逗号或引号需转义（判据
- `ExportState` data class，`core/host/exportshelf/ExportShelfModel.kt:36`，文件 87 行 —— 导出状态快照（不可变，外部只读）。 @property rows 书架空清单；空清单落 Empty。 @property format 当前
- `ExportShelfEvent` sealed interface，`core/host/exportshelf/ExportShelfModel.kt:44`，文件 87 行 —— 事件封闭集合：上层发动作，迁移规则收口在 [ExportShelfHost]。 *
- `ExportShelfMark` enum class，`core/host/exportshelf/ExportShelfModel.kt:72`，文件 87 行 —— 本包内收口标记。 [PLAIN] 常规；[REJECTED] 空选择切换  导出、未知书号被拒；[CLAMPED] 全选超上限截断； [FA
- `ExportShelfStage` enum class，`core/host/exportshelf/ExportShelfModel.kt:81`，文件 87 行 —— 宿主状态：Ready  Degraded(有 fallback 或 escaped)  Empty(无书)  Failed。 *
- `ExportShelfStats` data class，`core/host/exportshelf/ExportShelfStats.kt:12`，文件 36 行 —— 书架导出统计快照（只读累计，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数 =
