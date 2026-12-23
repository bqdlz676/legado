# core / host/voiceread 类清单（机检）

类 8 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `VoiceReadHost` class，`core/host/voiceread/VoiceReadHost.kt:22`，文件 243 行 —— TTS 朗读状态机迁移器（纯 JVM，可单测）。 迁移要点（对应派单判据）： - 判据①：[VoiceEvent.SetProfile] 语
- `SpeakPhase` enum class，`core/host/voiceread/VoiceReadModel.kt:9`，文件 98 行 —— 朗读五相位：空闲  朗读中  已暂停  缓冲中  失败。 *
- `VoiceProfile` data class，`core/host/voiceread/VoiceReadModel.kt:24`，文件 98 行 —— 语音配置（不可变）。 @property speechRate 语速，合法区间 [0.5, 2.0]，越界由 Host 钳制。 @prope
- `VoiceState` data class，`core/host/voiceread/VoiceReadModel.kt:39`，文件 98 行 —— 朗读快照（不可变，外部只读）。 @property profile 当前语音配置。 @property phase 当前朗读相位。 @pro
- `VoiceEvent` sealed interface，`core/host/voiceread/VoiceReadModel.kt:48`，文件 98 行 —— 事件封闭集合：朗读壳层发动作，迁移规则收口在 [VoiceReadHost]。 *
- `VoiceMark` enum class，`core/host/voiceread/VoiceReadModel.kt:75`，文件 98 行 —— 本包内收口标记：最近一条事件的处置结果。 *
- `VoiceStage` enum class，`core/host/voiceread/VoiceReadModel.kt:92`，文件 98 行 —— 宿主显式状态。 - [Ready] 常规； - [Degraded] 有钳制或非法入参； - [Empty] 尚未载入章节； - [Fail
- `VoiceReadStats` data class，`core/host/voiceread/VoiceReadStats.kt:11`，文件 39 行 —— 朗读状态机统计快照（只读累计，不参与状态判定）。 口径：事件总数 = Host 收到的每一条事件；拒数 = 暂停相位下被丢弃的句完成上报； 
