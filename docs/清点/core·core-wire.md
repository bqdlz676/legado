# core / core/wire 类清单（机检）

类 13 个，跨文件 2 个，其中简单类名在他处另有同名 0 个。

- `CorePipelines` object，`core/wire/CorePipelines.kt:41`，文件 440 行 —— 〔wire 内核流水线〕把已入库的纯 JVM 内核串成两条可端到端跑夹具的纯函数流水线： [shelfPipeline] 体检 → 角标 →
- `WireStep` enum class，`core/wire/CorePipelines.kt:420`，文件 440 行 —— 流水线步骤标识：故障留痕与丢弃清单按此定位是哪一步出的问题。 *
- `StepOutcome` sealed interface，`core/wire/CorePipelines.kt:434`，文件 440 行 —— 一步执行结论封闭集合：上游 sealed 结论原样包进 [Ok]；[Fault] 是防御性收口（上游内核 KDoc 均声明纯函数不抛运行时异
- `WireReasonKeys` object，`core/wire/HostViewDescriptor.kt:33`，文件 445 行 —— 文案  理由键一处集中；键值即 i18n 层回源标识，本层不持任何展示文案。 *
- `HealthPanelDescriptor` sealed interface，`core/wire/HostViewDescriptor.kt:54`，文件 445 行 —— 体检面板描述：与上游 [LibraryHealthScan.HealthReport] 四态一一对应，穷尽无遗漏。 上游中文理由句不下 wi
- `HealthIssueDescriptor` data class，`core/wire/HostViewDescriptor.kt:81`，文件 445 行 —— 单条体检问题描述：宿主可直接渲染的问题条目；严重级  动作码原样取上游码。 *
- `BadgePanelDescriptor` sealed interface，`core/wire/HostViewDescriptor.kt:133`，文件 445 行 —— 封面角标面板描述：与上游 [BadgeResult] 五态一一对应。上游解析后文案  兜底文案  已拼装细节串不下 wire；宿主只读本层类
- `BadgeSlotDescriptor` data class，`core/wire/HostViewDescriptor.kt:156`，文件 445 行 —— 入选角标描述：封面单角标的纯数据槽位；tone 为 P1 五槽配色语义位，本层不持裸色值。 *
- `BadgeDropDescriptor` data class，`core/wire/HostViewDescriptor.kt:167`，文件 445 行 —— 落选候选留痕描述：解释该候选为何没进入选列表。 *
- `ShelfOrderDescriptor` sealed interface，`core/wire/HostViewDescriptor.kt:211`，文件 445 行 —— 排序结论描述：与上游 [ShelfSortResult] 六态一一对应。上游最终次序完全透传； 本层只补位置索引、胜出层级标注与缺值标记，不
- `OrderedItemDescriptor` data class，`core/wire/HostViewDescriptor.kt:246`，文件 445 行 —— 单个列表项的顺序描述。 *
- `SortWinner` enum class，`core/wire/HostViewDescriptor.kt:255`，文件 445 行 —— 胜出层级标注：只读相邻项按上游冻结层级口径（置顶 → 主键 → 次键 → 原输入次序）判定。 *
- `MissingField` enum class，`core/wire/HostViewDescriptor.kt:273`，文件 445 行 —— 排序键缺值标记：与上游缺值兜底口径一一对应。 *
