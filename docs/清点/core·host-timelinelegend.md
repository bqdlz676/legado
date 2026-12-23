# core / host/timelinelegend 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `TimelineLegendHost` class，`core/host/timelinelegend/TimelineLegendHost.kt:24`，文件 181 行 —— 时间轴图例状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① 绘制序按 [LegendBand.startYear] 
- `LegendBand` data class，`core/host/timelinelegend/TimelineLegendModel.kt:20`，文件 81 行 —— 一条纪年图例带。 @property id 稳定标识，[LegendEvent.Toggle] 按它定位可见性。 @property lab
- `LegendState` data class，`core/host/timelinelegend/TimelineLegendModel.kt:35`，文件 81 行 —— 图例当前快照（不可变，外部只读）。 @property bands 已归一的带清单，按绘制序排列：startYear 升序、null 排末；
- `LegendEvent` sealed interface，`core/host/timelinelegend/TimelineLegendModel.kt:42`，文件 81 行 —— 事件封闭集合：图例侧发动作，迁移规则收口在 [TimelineLegendHost]。 *
- `LegendMark` enum class，`core/host/timelinelegend/TimelineLegendModel.kt:60`，文件 81 行 —— 本包内收口标记：常规接受  越界钳制  非法输入  去重丢弃。 *
- `LegendStage` enum class，`core/host/timelinelegend/TimelineLegendModel.kt:75`，文件 81 行 —— 宿主四态：Ready  Degraded（存在缺年份带） Empty（零带未装载） Failed（携带 reason）。 *
- `TimelineLegendStats` data class，`core/host/timelinelegend/TimelineLegendStats.kt:12`，文件 38 行 —— 时间轴图例统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒
