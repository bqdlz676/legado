# core / render/glyph2 类清单（机检）

类 4 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `GlyphStats2` data class，`core/render/glyph2/GlyphStats.kt:14`，文件 63 行 —— 字形  字距链路画像只读快照：度量次数、缺字段回退数、字距命中  未命中。 口径：计数在度量与缓存链路里持续累加，直接暴露可变字段会让上层读
- `GlyphStats2Recorder` class，`core/render/glyph2/GlyphStats.kt:42`，文件 63 行 —— 可变累加器：度量事件与字距事件就地上报，[snapshot] 冻结一帧。 本层只计数与求比率，度量归 [Metric2]、缓存归 [Kern
- `Kern2` class，`core/render/glyph2/Kern.kt:14`，文件 61 行 —— 字距缓存：key = (字号, 前字, 后字)。 口径：命中返回缓存值；未命中返回 0 并记 miss。纯内核不做字体引擎侧 字距查表，0 
- `Metric2` data class，`core/render/glyph2/Metric.kt:21`，文件 86 行 —— 字形度量只读结果：前进宽  字高  基线  升部  降部。 口径：纯 JVM 内核不接字体引擎轮廓解析，缺字段按标称字号比例占位， 真实轮廓
