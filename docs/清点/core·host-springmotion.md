# core / host/springmotion 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `SpringMotionHost` class，`core/host/springmotion/SpringMotionHost.kt:24`，文件 201 行 —— 弹簧动效状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 默认参数为绸缎落下手感 180  22  1.0；未配置前停在
- `SpringSpec` data class，`core/host/springmotion/SpringMotionModel.kt:28`，文件 150 行 ⚠同名3处 —— 弹簧参数：刚度 [stiffness]、阻尼 [damping]、质量 [mass]。 纯数据容器，不做钳制；越界钳制由 Host 在 [S
- `SpringState` data class，`core/host/springmotion/SpringMotionModel.kt:81`，文件 150 行 ⚠同名2处 —— 弹簧运动快照（不可变，外部只读）。 @property spec 当前生效弹簧参数。 @property from 上一次目标变更时的起点位
- `SpringMotionEvent` sealed interface，`core/host/springmotion/SpringMotionModel.kt:104`，文件 150 行 —— 弹簧事件封闭集合：迁移规则收口在 [SpringMotionHost]。 *
- `SpringMotionMark` enum class，`core/host/springmotion/SpringMotionModel.kt:123`，文件 150 行 —— 最近一次事件的处置标记，供观测打点与单测断言。 *
- `SpringMotionStage` enum class，`core/host/springmotion/SpringMotionModel.kt:144`，文件 150 行 —— 宿主显式状态。 [Ready] 正常积分；[Degraded] 出现过参数钳制；[Empty] 尚未配置参数；[Failed] 收到非法非有
- `SpringMotionStats` data class，`core/host/springmotion/SpringMotionStats.kt:14`，文件 36 行 —— 弹簧动效统计只读快照（累计计数，不参与状态判定）。 口径（对齐三包统计契约，按本包取子集）： - 事件总数 = Host 收到的每一条事件；
