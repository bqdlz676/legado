# core / host/tapzone 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `TapZoneHost` class，`core/host/tapzone/TapZoneHost.kt:24`，文件 278 行 —— 触控分区状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 判据①：配置非法（任一比例 ≤0 或 ≥1、左右和 ≥1、上下
- `Zone` enum class，`core/host/tapzone/TapZoneModel.kt:7`，文件 121 行 ⚠同名2处 —— 触控分区枚举：左列上  中  下、中栏菜单区、右列上  中  下。 中栏不论纵向落点一律归 [CENTER]，仅作菜单呼出，不参与双击判定。
- `TapConfig` data class，`core/host/tapzone/TapZoneModel.kt:25`，文件 121 行 —— 分区边界比例（相对控件宽  高，取值区间 (0,1)）。 @property leftRatio 左列宽度占比；右列从 `1 - right
- `ZoneState` data class，`core/host/tapzone/TapZoneModel.kt:57`，文件 121 行 —— 触控分区快照（不可变，外部只读）。 @property config 当前生效配置；非法入参已回落到 [TapConfig.Default]
- `TapZoneEvent` sealed interface，`core/host/tapzone/TapZoneModel.kt:64`，文件 121 行 —— 事件封闭集合：视觉侧把手势翻译成事件，迁移规则收口在 [TapZoneHost]。 *
- `TapMark` enum class，`core/host/tapzone/TapZoneModel.kt:85`，文件 121 行 —— 本包内收口标记：最近一条事件的处置结果。 *
- `TapStage` enum class，`core/host/tapzone/TapZoneModel.kt:115`，文件 121 行 —— 宿主显式状态： - [Ready] 常规； - [Degraded] 出现过非法配置； - [Empty] 尚未拿到有效尺寸（w  h ≤ 
- `TapZoneStats` data class，`core/host/tapzone/TapZoneStats.kt:12`，文件 40 行 ⚠同名2处 —— 触控分区统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 无尺寸  无挂起可消费等被拒收次数
