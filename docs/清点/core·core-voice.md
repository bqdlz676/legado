# core / core/voice 类清单（机检）

类 20 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `SpeechChunkPlanner` object，`core/voice/SpeechChunkPlanner.kt:21`，文件 271 行 —— 朗读断句排队纯 JVM 内核（W193；core 侧只出切块决策，不接 TTS 引擎、不起线程、不引平台 API）。 〔分工划界〕给定一章正
- `ChunkBoundary` enum class，`core/voice/SpeechChunkPlanner.kt:209`，文件 271 行 —— 朗读块收口边界类型：句末  逗号类  空白  字数硬切。 接线层可按边界类型分别取停顿档位；本件只标类型，不定时长。
- `SpeechChunk` data class，`core/voice/SpeechChunkPlanner.kt:224`，文件 271 行 —— 单个朗读排队块（不可变；下标对齐原文，[sourceEndExclusive] 为排他上界）。 @param seq 块序号：本次返回序列内
- `SpeechChunkResult` sealed class，`core/voice/SpeechChunkPlanner.kt:241`，文件 271 行 —— 朗读断句排队封闭结果：就绪  无正文  下标越界  超量拒绝  上限非法 五态互斥，禁 `null`。 TTS 引擎选择、播放控制与高亮样式
- `SpeechResumeResolver` object，`core/voice/SpeechResumeResolver.kt:27`，文件 440 行 —— 朗读断点续播定位与失败重试裁决纯 JVM 内核（core 侧只出位置与重试决策，不接 TTS 引擎、 不起线程、不读时钟  网络  文件、不
- `SpeechChunkInfo` data class，`core/voice/SpeechResumeResolver.kt:322`，文件 440 行 —— 朗读块定位信息（不可变；块序号对齐块列表下标）。 @param blockIndex 块序号：0 起，与块列表下标一致。 @param fi
- `SpeechResumeRequest` data class，`core/voice/SpeechResumeResolver.kt:342`，文件 440 行 —— 续播裁决入参（不可变；时间戳与耗时由调用方注入，本件不读时钟）。 @param chunks 朗读块列表；空列表落 [SpeechResum
- `ResumePosition` data class，`core/voice/SpeechResumeResolver.kt:361`，文件 440 行 —— 续播落点（不可变）。 @param blockIndex 续播块号。 @param sentenceInBlock 续播块内首句号（0 起）
- `InterruptReason` enum class，`core/voice/SpeechResumeResolver.kt:368`，文件 440 行 —— 中断原因封闭枚举：暂停  切后台  引擎错误  网络错误  用户跳章  播放完成。 *
- `RetryDecision` sealed class，`core/voice/SpeechResumeResolver.kt:389`，文件 440 行 —— 重试决策封闭四档 + 无需动作：立即  退避毫秒  换下一块  放弃并提示  无需动作。 *
- `SpeechResumeOutcome` sealed class，`core/voice/SpeechResumeResolver.kt:415`，文件 440 行 —— 续播裁决封闭结论四态：正常  位置失效  数据不足  不可受理，互斥禁 `null`。 落点与重试档位只在 [Normal] 内给出；失效态
- `TtsFallbackResolver` object，`core/voice/TtsFallbackResolver.kt:27`，文件 400 行 —— 朗读「TTS 引擎降级链与音色补偿裁决」纯 JVM 内核（core 侧只出引擎  音色选择与补偿决策， 不起线程、不读时钟  网络  文件、
- `NetworkState` enum class，`core/voice/TtsFallbackResolver.kt:276`，文件 400 行 ⚠同名2处 —— 网络状态封闭枚举：在线  离线  未知；未知按从严口径先取离线池。 *
- `VoiceQuality` enum class，`core/voice/TtsFallbackResolver.kt:281`，文件 400 行 —— 引擎质量档封闭枚举：决胜按 [rank] 降序；档序规格未给，兜底三档待 B 段对齐。 *
- `FallbackLevel` enum class，`core/voice/TtsFallbackResolver.kt:290`，文件 400 行 ⚠同名2处 —— 降级级数封闭四档；[pitchBias]  [speedBias] 为该级在用户偏好之上叠加的补偿偏移。 偏移规格未给：默认  离线包音色音
- `TtsVoice` data class，`core/voice/TtsFallbackResolver.kt:308`，文件 400 行 —— 单个音色能力描述（不可变）。[voiceId] 请求音色按此匹配；[languages] 空集合随引擎判不可用。 *
- `TtsEngineCapability` data class，`core/voice/TtsFallbackResolver.kt:318`，文件 400 行 —— 引擎能力表条目（不可变）。 [languages] 空集合视为不可用；[voices] 空列表视为不可用；[systemDefault] L
- `TtsPreference` data class，`core/voice/TtsFallbackResolver.kt:328`，文件 400 行 —— 用户音高  语速偏好（不可变）；取值 [-100, 100]，越界由裁决件钳位并留痕。 *
- `TtsFallbackRequest` data class，`core/voice/TtsFallbackResolver.kt:334`，文件 400 行 —— 降级裁决请求（不可变；网络探测结果由调用方注入，本件不读时钟  网络）。 [requestedVoiceId]  [requestedEng
- `TtsFallbackOutcome` sealed class，`core/voice/TtsFallbackResolver.kt:347`，文件 400 行 —— 裁决封闭结论五态：正常  已降级  不可朗读  数据不足  不可受理，互斥禁 `null`。 选中引擎、音色、补偿只在 [Normal]  
