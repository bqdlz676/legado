# core / core/quote 类清单（机检）

类 8 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `QuoteCardLayout` object，`core/quote/QuoteCardLayout.kt:20`，文件 381 行 —— 存图卡片（书摘分享图）版式计算纯 JVM 内核（W185 对齐切片-25 §十）。 为什么存在：P-18 口径「分享＝存图到相册 + toa
- `QuoteDirection` enum class，`core/quote/QuoteCardLayout.kt:243`，文件 381 行 —— 排版方向：竖排  横排两值，[code] 用于与上层配置串接；非法 code 解析为 null 走拒入分支。 *
- `QuoteBackground` enum class，`core/quote/QuoteCardLayout.kt:259`，文件 381 行 —— 卡片背景四套（纸白  暗色  护眼  宣纸纹理）；仅作枚举透传给渲染层，不参与盒高计算。 *
- `QuoteCardInput` data class，`core/quote/QuoteCardLayout.kt:288`，文件 381 行 —— 存图卡片版式输入（不可变纯数据）。 [excerpt] 摘录正文；[attribution] 出处一行（书名 · 作者等，恒横排 10sp）
- `QuoteCardMeasure` data class，`core/quote/QuoteCardLayout.kt:305`，文件 381 行 —— 卡片版式快照（不可变；上层渲染层逐块消费，拿不到内核可变状态）。 行数口径：[bodyLines] 正文折行行数（横排）  列数（竖排）；[
- `QuoteCardPage` data class，`core/quote/QuoteCardLayout.kt:329`，文件 381 行 —— 分页态单页快照（不可变）：[startLine]  [endLine] 为正文行号（1 起始，含端点）。 *
- `QuoteCardLayoutResult` sealed class，`core/quote/QuoteCardLayout.kt:341`，文件 381 行 —— 版式决策封闭结果（sealed 五态；每个分支携带版式快照或非空原因）。 画图、位图、Canvas 绘制归后置皮肤层  渲染层，不在本件。
- `InvalidReason` enum class，`core/quote/QuoteCardLayout.kt:365`，文件 381 行 —— 入参非法原因枚举；每条对应一条独立拒入分支。 *
