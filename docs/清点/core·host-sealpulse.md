# core / host/sealpulse 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `SealPulseHost` class，`core/host/sealpulse/SealPulseHost.kt:24`，文件 229 行 —— 印章脉冲状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - ① 压力越大墨色浓度越高，线性映射 0.2..1.0；压力超 
- `SealSpec` data class，`core/host/sealpulse/SealPulseModel.kt:18`，文件 98 行 ⚠同名2处 —— 印章规格（不可变，外部只读）。 @property sizeDp 印面尺寸 dp，钳到 [24, 96]（判据②）。 @property p
- `SealState` data class，`core/host/sealpulse/SealPulseModel.kt:31`，文件 98 行 —— 印章状态快照（不可变，外部只读）。 @property spec 归一化之后的规格。 @property phase 当前阶段名（IDLE 
- `SealPulseEvent` sealed interface，`core/host/sealpulse/SealPulseModel.kt:38`，文件 98 行 —— 事件封闭集合：按下、抬起、规格下发、复位；迁移规则收口在 [SealPulseHost]。 *
- `SealMark` enum class，`core/host/sealpulse/SealPulseModel.kt:53`，文件 98 行 —— 处置标记：常规接受  浓度封顶  越界钳制  非法阶段  拒入  完成一次盖印。 *
- `SealStage` enum class，`core/host/sealpulse/SealPulseModel.kt:74`，文件 98 行 —— 宿主四态：Ready  Degraded(有 saturatedclampedinvalid)  Empty(未盖印)  Failed(携带
- `SealPhase` enum class，`core/host/sealpulse/SealPulseModel.kt:82`，文件 98 行 —— 盖印阶段白名单：IDLE 静置  PRESSED 按落中  STAMPED 已落印（判据③）。 *
- `SealPulseStats` data class，`core/host/sealpulse/SealPulseStats.kt:12`，文件 38 行 —— 印章脉冲统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： 事件总数 = Host 收到的每一条事件；拒数
