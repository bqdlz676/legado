# core / core/audio 类清单（机检）

类 2 个，跨文件 2 个，其中简单类名在他处另有同名 0 个。

- `GainEnvelopePlanner` object，`core/audio/GainEnvelopePlanner.kt:25`，文件 446 行 —— 增益包络与朗读闪避（ducking）裁决内核（纯 JVM，零平台依赖）。 为什么存在：[SfxPriorityPolicy] 只裁决「谁先响
- `SfxPriorityPolicy` object，`core/audio/SfxPriorityPolicy.kt:24`，文件 229 行 —— 音效优先级与打断裁决内核（纯 JVM，零平台依赖）。 为什么存在：多路音效同刻请求播放时，谁先响、谁打断谁、谁排队、谁丢弃、长音被打断后 要
