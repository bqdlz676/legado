# core / host/audiobar 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `AudioBarHost` class，`core/host/audiobar/AudioBarHost.kt:20`，文件 220 行 —— 配乐五段切换与播放条状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 五段切轨：[AudioEvent.SetStage
- `TrackStage` enum class，`core/host/audiobar/AudioBarModel.kt:9`，文件 93 行 —— 五段配乐：部署 → 进军 → 交战 → 尾声 → 终曲。 *
- `AudioState` data class，`core/host/audiobar/AudioBarModel.kt:26`，文件 93 行 —— 播放条快照（不可变，外部只读）。 @property stage 当前配乐段落。 @property playing 是否在播放。 @pro
- `AudioEvent` sealed interface，`core/host/audiobar/AudioBarModel.kt:35`，文件 93 行 —— 事件封闭集合：视觉侧发动作，迁移规则收口在 [AudioBarHost]。 *
- `AudioMark` enum class，`core/host/audiobar/AudioBarModel.kt:59`，文件 93 行 —— 本包内收口标记：最近一条事件的处置结果。 *
- `AudioStage` enum class，`core/host/audiobar/AudioBarModel.kt:87`，文件 93 行 —— 宿主显式状态。 - [Ready] 常规； - [Degraded] 有进度钳制； - [Empty] 未选轨； - [Failed] 状态
- `AudioBarStats` data class，`core/host/audiobar/AudioBarStats.kt:11`，文件 37 行 —— 配乐播放条统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数本包语义下恒为 0，保留字段位； 非法
