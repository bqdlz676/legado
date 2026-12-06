# core / host/volumetristate 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `VolumeTriStateHost` class，`core/host/volumetristate/VolumeTriStateHost.kt:21`，文件 218 行 —— 喇叭三态开关状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单 §4 判据）： - 默认 [VolumeMode.FULL]；Togg
- `VolumeMode` enum class，`core/host/volumetristate/VolumeTriStateModel.kt:9`，文件 59 行 —— 三态：FULL 全响  SFX_ONLY 仅音效  MUTED 全静。 *
- `VolumeState` data class，`core/host/volumetristate/VolumeTriStateModel.kt:19`，文件 59 行 —— 音量状态快照。 @property mode 当前三态。 @property bgmGain 配乐增益，恒 ≤ [sfxGain]。 @pr
- `VolumeEvent` sealed interface，`core/host/volumetristate/VolumeTriStateModel.kt:27`，文件 59 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [VolumeTriStateHost]。 *
- `VolumeMark` enum class，`core/host/volumetristate/VolumeTriStateModel.kt:48`，文件 59 行 —— 本包内收口标记。[PLAIN] 常规；[INVALID] 持久化记录非法  缺失已回落； [SUPPRESSED] BGM 被压制；[RES
- `VolumeStage` enum class，`core/host/volumetristate/VolumeTriStateModel.kt:54`，文件 59 行 —— 宿主三态：Ready  Degraded（持久化记录缺失或非法，已回落） Failed（无法解释的 坏状态）。音量恒有默认值，因此没有 Em
- `VolumeTriStateStats` data class，`core/host/volumetristate/VolumeTriStateStats.kt:10`，文件 34 行 —— 喇叭三态统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；被拒数  隐式关闭数  钳制数本包语义下恒为
