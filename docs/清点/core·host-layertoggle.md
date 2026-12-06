# core / host/layertoggle 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `LayerToggleHost` class，`core/host/layertoggle/LayerToggleHost.kt:27`，文件 238 行 —— 图层开关状态机迁移器（纯 JVM，可单测）。 职责：接收 [LayerEvent]，依据本包冻结的迁移规则产出下一个 [LayerSnaps
- `LayerKind` enum class，`core/host/layertoggle/LayerToggleModel.kt:12`，文件 76 行 ⚠同名2处 —— 图层种类：地形  水系  行军路线  星空  物候节气线  势力面  标签  地名标注。 *
- `LayerState` data class，`core/host/layertoggle/LayerToggleModel.kt:22`，文件 76 行 —— 单个图层快照。 @property id 图层种类。 @property visible 是否可见。 @property opacityTi
- `LayerSnapshot` data class，`core/host/layertoggle/LayerToggleModel.kt:30`，文件 76 行 —— 整页图层快照：图层有序列表 + 当前聚焦图层（全部不可见时为 null）。 *
- `LayerEvent` sealed interface，`core/host/layertoggle/LayerToggleModel.kt:38`，文件 76 行 —— 事件封闭集合：视觉侧只发动作，Host 只认这一集合，不允许外部就地改状态。
- `Mark` enum class，`core/host/layertoggle/LayerToggleModel.kt:63`，文件 76 行 ⚠同名4处 —— 本包内收口标记：描述最近一次事件被 Host 如何处置。 [PLAIN] 常规通过；[REJECTED] 超可见上限被拒；[IMPLICIT
- `LayerStage` enum class，`core/host/layertoggle/LayerToggleModel.kt:70`，文件 76 行 —— 宿主四态：必须显式落态，禁止用 null 或空列表代替状态。 [Ready] 数据齐全；[Degraded] 部分图层无数据，已有图层仍可切
- `LayerToggleStats` data class，`core/host/layertoggle/LayerToggleStats.kt:10`，文件 34 行 —— 图层开关统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；被拒数 = 超上限拒开；隐式关闭数 = 互斥
