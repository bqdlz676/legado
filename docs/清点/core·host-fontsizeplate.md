# core / host/fontsizeplate 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `FontSizePlateHost` class，`core/host/fontsizeplate/FontSizePlateHost.kt:21`，文件 218 行 —— 字号面板状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 判据①：字号恒钳到 [minSize, maxSize]，越界
- `FontPlate` data class，`core/host/fontsizeplate/FontSizePlateModel.kt:11`，文件 86 行 —— 字号档位快照（不可变，外部只读）。 @property sizeSp 当前字号（sp），恒钳在 [minSize, maxSize] 内。 
- `PlateState` data class，`core/host/fontsizeplate/FontSizePlateModel.kt:25`，文件 86 行 ⚠同名3处 —— 字号面板快照（不可变，外部只读）。 @property plate 当前档位。 @property presetIndex 命中的预设下标（
- `PlateEvent` sealed interface，`core/host/fontsizeplate/FontSizePlateModel.kt:32`，文件 86 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [FontSizePlateHost]。 *
- `PlateMark` enum class，`core/host/fontsizeplate/FontSizePlateModel.kt:53`，文件 86 行 ⚠同名2处 —— 本包内收口标记：最近一条事件的处置结果。 *
- `PlateStage` enum class，`core/host/fontsizeplate/FontSizePlateModel.kt:80`，文件 86 行 —— 宿主显式状态： - [Ready] 常规； - [Degraded] 出现过钳制； - [Empty] 未提交且非预设； - [Failed
- `FontSizePlateStats` data class，`core/host/fontsizeplate/FontSizePlateStats.kt:11`，文件 39 行 —— 字号面板统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 钳后无变化  被拒收次数； 非法数
