# core / core/rate 类清单（机检）

类 3 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `SpeechRatePolicy` object，`core/rate/SpeechRatePolicy.kt:23`，文件 315 行 —— 朗读语速档位与片段时长估算纯 JVM 内核（core 侧只出倍率决策与时长数据，不起线程、不读时钟、不引平台 API）。 〔分工划界〕给定用
- `FragmentKind` enum class，`core/rate/SpeechRatePolicy.kt:243`，文件 315 行 —— 片段体裁：标题  注释  正文；[slowdownFactor] 乘到倍率上，小于 1 表示相对减速。 标题需停顿充分、读得从容，减速最多；
- `SpeechRateResult` sealed class，`core/rate/SpeechRatePolicy.kt:260`，文件 315 行 —— 语速档位与时长估算封闭结果：就绪  空文本  纯空白  纯标点  倍率非法  基准非法  档位表空  估算溢出 八态互斥，禁 `null`。
