# core / host/inkpaletteflow 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `InkPaletteFlowHost` class，`core/host/inkpaletteflow/InkPaletteFlowHost.kt:26`，文件 182 行 —— 墨色盘状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① recent 上限 4；重复墨色前置去重（只留一份、移到首位
- `InkTone` enum class，`core/host/inkpaletteflow/InkPaletteFlowModel.kt:12`，文件 76 行 ⚠同名2处 —— 五档墨色：墨  朱  金  黛蓝  赭石。 *
- `PaletteState` data class，`core/host/inkpaletteflow/InkPaletteFlowModel.kt:36`，文件 76 行 —— 色盘快照（不可变，外部只读）。 @property current 当前墨色。 @property recent 最近用色，首位为最新；上限
- `PaletteEvent` sealed interface，`core/host/inkpaletteflow/InkPaletteFlowModel.kt:43`，文件 76 行 —— 事件封闭集合：色盘侧发动作，迁移规则收口在 [InkPaletteFlowHost]。 *
- `PaletteMark` enum class，`core/host/inkpaletteflow/InkPaletteFlowModel.kt:55`，文件 76 行 —— 本包内收口标记：常规接受  非法输入  逐出尾部  低对比提示。 *
- `PaletteStage` enum class，`core/host/inkpaletteflow/InkPaletteFlowModel.kt:70`，文件 76 行 —— 宿主四态：Ready  Degraded（当前组合低对比） Empty（未初始化） Failed（携带 reason）。 *
- `InkPaletteFlowStats` data class，`core/host/inkpaletteflow/InkPaletteFlowStats.kt:12`，文件 38 行 —— 墨色盘统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数 
