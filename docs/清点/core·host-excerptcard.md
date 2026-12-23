# core / host/excerptcard 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `ExcerptCardHost` class，`core/host/excerptcard/ExcerptCardHost.kt:13`，文件 84 行 —— 摘录卡片生成宿主（W568 · 纯 JVM，可单测）。 规则口径： - 正文字符上限 [maxChars] 夹取到 [MIN_CHARS].
- `ExcerptCard` data class，`core/host/excerptcard/ExcerptCardModel.kt:19`，文件 59 行 —— 一张摘录卡片的原始数据。 @property bookTitle 书名；空白视为缺书名（validate 报错）。 @property ch
- `CardStyle` enum class，`core/host/excerptcard/ExcerptCardModel.kt:28`，文件 59 行 —— 卡片视觉风格枚举：[Silk] 绢帛、[Ink] 墨爆、[Paper] 纸本；样式只影响外部渲染，不改文本。 *
- `CardRender` data class，`core/host/excerptcard/ExcerptCardModel.kt:41`，文件 59 行 —— 渲染后的卡片三分栏文本。 @property title 卡片标题（取书名）。 @property body 卡片正文（超长截断加省略号；可
- `CardOptions` data class，`core/host/excerptcard/ExcerptCardModel.kt:54`，文件 59 行 —— 渲染选项。 @property style 目标视觉风格；不改变标题  正文  落款文本。 @property maxChars 正文字符上
- `CardStatsSnapshot` data class，`core/host/excerptcard/ExcerptCardStats.kt:10`，文件 74 行 —— 摘录卡片统计只读快照（不可变，外部观测用）。 @property built 累计成功渲染的卡片张数。 @property truncate
- `ExcerptCardStats` class，`core/host/excerptcard/ExcerptCardStats.kt:25`，文件 74 行 —— 摘录卡片累计计数器（W568 · 纯内存，不参与渲染判定）。 口径：built = Host 产出卡片总数；truncated = 其中正文
