package io.legado.app.core.annotfold.summary

/**
 * 摘要来源口径：标明折叠处摘要文本是哪条路径产出，供上层回显与对账。
 *
 * [RAW] 直接采用批注自带摘要；[FIRST_SENTENCE] 自带摘要为空，回落取正文首句；
 * [EMPTY_FALLBACK] 正文与自带摘要皆空，回落空串（不抛异常、不出 null）。
 */
enum class SummarySource {
    RAW,
    FIRST_SENTENCE,
    EMPTY_FALLBACK,
}

/**
 * 折叠处摘要成品（不可变纯数据）。
 *
 * 为什么独立成件：摘要文本、来源口径、截断标记、生成时刻一次成型；展示层只读本件，
 * 不反推提炼过程。生成时刻由入参 nowMs 灌入，本件不读系统钟。
 *
 * @param text 摘要成品文本；截断后带省略号，空兜底时为空串
 * @param source 产出路径，见 [SummarySource]
 * @param truncated 是否经过超长截断；true 时 text 尾部带省略号
 * @param generatedAtMs 提炼时刻（毫秒，入参化快照；本层禁读系统钟）
 */
data class FoldSummary(
    val text: String,
    val source: SummarySource,
    val truncated: Boolean,
    val generatedAtMs: Long,
)
