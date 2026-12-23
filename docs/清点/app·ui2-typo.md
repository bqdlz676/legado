# app / ui2/typo 类清单（机检）

类 4 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `LineBreaker` class，`ui2/typo/metric/TextMeasurer.kt:16`，文件 172 行 ⚠同名2处 —— 纯函数断行器：中文按字断、英文按词断，并做避头尾处理。 规则： - 汉字  全角字符：逐字为换行机会； - 拉丁字母  数字：整词为换行机会
- `TypeMetrics` data class，`ui2/typo/metric/TypeMetrics.kt:13`，文件 43 行 —— 一套排版度量：字号  行高倍率  字距  首行缩进（em） 左右边距（dp）。 纯 Kotlin 数据类，零 Compose 依赖，可在 J
- `PxMetrics` data class，`ui2/typo/metric/TypeMetrics.kt:37`，文件 43 行 —— px 口径度量，供画布  分页器直接消费，不再二次换算。 *
- `TypeKind` enum class，`ui2/typo/metric/TypeScale.kt:9`，文件 58 行 —— 排印层级：标题  正文  题注  夹注  夹批眉批。 [Rubric] 即夹批、眉批等随文小注，字号最小。
