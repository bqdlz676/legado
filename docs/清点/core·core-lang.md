# core / core/lang 类清单（机检）

类 6 个，跨文件 4 个，其中简单类名在他处另有同名 2 个。

- `PolyphoneResolver` object，`core/lang/PolyphoneResolver.kt:20`，文件 316 行 —— 中文「多音字读音裁决与置信分档」纯 JVM 内核（core 侧只出读音决策，不接 TTS、不查外部词典、不引平台类型）。 〔分工划界〕给定一
- `ScriptVariantMapper` object，`core/lang/ScriptVariantMapper.kt:20`，文件 434 行 —— 文本「简繁转换与异体字映射裁决」纯 JVM 内核（纯规则、零平台依赖、确定性）。 归 corelang：竖排古籍与台版书正文常混繁简、俗体与
- `TextNormalizer` object，`core/lang/TextNormalizer.kt:16`，文件 426 行 ⚠同名3处 —— 站点正文「文本规范归一」纯 JVM 内核（纯规则、零平台依赖、确定性）。 为什么归 corelang：书源抓来的正文常混全角半角、异体引号、
- `TokenKind` enum class，`core/lang/ZhSegmenter.kt:10`，文件 182 行 ⚠同名3处 —— 现代文分词结果类别（FU-125 派单口径下限五档）。 〔口径〕判不出来一律 [OTHER]；[PERSON] 只能由调用方注入的词典命中，
- `Token` data class，`core/lang/ZhSegmenter.kt:35`，文件 182 行 —— 一个分词结果。 @property text 原文切片，不折叠、不改写、不去空白； @property start 半开区间起点（含），UT
- `ZhSegmenter` object，`core/lang/ZhSegmenter.kt:60`，文件 182 行 —— 现代文轻量分词器（FU-125；纯 Kotlin 标准库，零 `android.*` 依赖、零 IO、零全局可变、 零随机、零系统时钟）。 
