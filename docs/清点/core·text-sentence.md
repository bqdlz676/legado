# core / text/sentence 类清单（机检）

类 8 个，跨文件 5 个，其中简单类名在他处另有同名 1 个。

- `Sentence` data class，`core/text/sentence/Sentence.kt:18`，文件 28 行 ⚠同名2处 —— 一句切分结果：偏移相对传入片段——调用方把哪一段正文传给切分器，[start]  [end] 就从哪一段的 0 起算，不跨段、不补章内前缀。
- `SentenceProfile` data class，`core/text/sentence/SentenceProfile.kt:12`，文件 52 行 —— 句读切分可配置项；默认值集中在 companion 常量区，供排版  注疏两层覆写。 为什么做成值对象而不是散落布尔参数：断句口径会被典故锚
- `SentenceSplitter` class，`core/text/sentence/SentenceSplitter.kt:18`，文件 142 行 —— 古汉语句读切分内核：给上层「句级锚点」提供半开区间句列（纯 Kotlin 标准库，零平台依赖）。 切分规则： - 断句标点见 [Senten
- `SentenceBrackets` internal object，`core/text/sentence/SentenceSplitter.kt:59`，文件 142 行 —— 配对括号  引号表：开字符 → 闭字符；扫描时按栈顶匹配，嵌套深套不断句。 书名号开符单独标记，便于按 [SentenceProfile.p
- `SentenceStats` data class，`core/text/sentence/SentenceStats.kt:12`，文件 70 行 —— 句级统计结果；最长句以偏移区间返回，不回传句对象，供大段正文直接落数。 @property sentenceCount 句数；0 表示片段无
- `SentenceStatsAnalyzer` class，`core/text/sentence/SentenceStats.kt:37`，文件 70 行 —— 句长统计：单趟扫描，只累加基本类型计数器，不建句对象数组，供大段正文直接过。 断句口径与 [SentenceSplitter] 一致（分类判
- `WindowHit` data class，`core/text/sentence/SentenceWindow.kt:7`，文件 53 行 —— 偏移落句结果：[sentence] 为命中句；[approx] 为 true 表示偏移不在任何句正文区间内 （落在标点串  句间空隙  越界
- `SentenceWindow` object，`core/text/sentence/SentenceWindow.kt:19`，文件 53 行 —— 句级偏移定位：给定全文偏移，返回覆盖它的那一句。 命中口径： - 偏移落在句半开区间 `[start, end)` 内 → 精确命中，[Wi
