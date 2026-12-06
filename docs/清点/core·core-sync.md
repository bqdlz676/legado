# core / core/sync 类清单（机检）

类 6 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `ProgressMergePolicy` object，`core/sync/ProgressMergePolicy.kt:22`，文件 418 行 —— 阅读进度云同步合并策略（纯 JVM 内核，零状态、零平台依赖）。 为什么归 core：两台（或多台）设备各自上报一条「bookId + ch
- `MergeSide` enum class，`core/sync/ProgressMergePolicy.kt:301`，文件 418 行 —— 进度记录归属侧别：本地、远端，或多设备合并时的第三方设备。 为什么外露：合并结论要能回源说明「胜者来自哪一侧」，单边采纳与冲突留痕都按侧别记
- `ConflictKind` enum class，`core/sync/ProgressMergePolicy.kt:317`，文件 418 行 —— 裁决性质：晚覆盖先写，还是同时间戳靠 deviceId 字典序裁决。 为什么外露：上层需要区分「正常后写覆盖」与「同刻并列裁决」，后者要在同
- `MergeNote` enum class，`core/sync/ProgressMergePolicy.kt:330`，文件 418 行 —— 合并过程留痕项：单边、同刻冲突、偏移越界、负偏移钳制、章长未知。 为什么用枚举而不是自由文本：留痕要被上层逐态消费（如打日志、提示用户），枚
- `ProgressRecord` data class，`core/sync/ProgressMergePolicy.kt:360`，文件 418 行 —— 一条阅读进度记录（不可变纯数据）。 @param bookId 书籍标识；两侧  多侧不一致时拒绝合并。 @param chapterId 
- `ProgressMergeResult` sealed class，`core/sync/ProgressMergePolicy.kt:374`，文件 418 行 —— 阅读进度合并结果（sealed 六态；每个分支携带定位信息与非空理由，供接线层逐态消费）。 视觉样式不在本件：进度条形态、冲突提示文案、徽标
