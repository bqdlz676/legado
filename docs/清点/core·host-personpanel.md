# core / host/personpanel 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `PersonPanelHost` class，`core/host/personpanel/PersonPanelHost.kt:24`，文件 223 行 —— 人物面板状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §4 判据）： - 同名分组只看 `name`：name 完全相同归一组，
- `PersonRef` data class，`core/host/personpanel/PersonPanelModel.kt:18`，文件 84 行 —— 人物条目。 @property id 人物唯一标识。 @property name 正式名；同名分组只认这个字段。 @property al
- `PanelState` data class，`core/host/personpanel/PersonPanelModel.kt:35`，文件 84 行 —— 人物快照（不可变，外部只读）。 @property persons 当前关系过滤后可见的人物；原始全量保存在 Host 内部。 @prope
- `PanelEvent` sealed interface，`core/host/personpanel/PersonPanelModel.kt:43`，文件 84 行 —— 事件封闭集合：人物侧发动作，迁移规则收口在 [PersonPanelHost]。 *
- `PanelMark` enum class，`core/host/personpanel/PersonPanelModel.kt:68`，文件 84 行 —— 本包内收口标记。 [PLAIN] 常规通过；[INVALID] 引用了不存在的人物 id；[DEGRADED] 有缺章或错序被钳制。
- `PanelStage` enum class，`core/host/personpanel/PersonPanelModel.kt:78`，文件 84 行 —— 宿主四态：[Ready] 常规；[Degraded] 有缺章或钳制；[Empty] 零人物或关系过滤零结果； [Failed] 数据缺失，携
- `PersonPanelStats` data class，`core/host/personpanel/PersonPanelStats.kt:11`，文件 35 行 —— 人物面板统计只读快照（累计计数，不参与状态判定）。 口径（对齐 §5 统计契约，按本包取子集）：eventTotal = Host 收到的每
