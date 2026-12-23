package io.legado.app.core.importsdeepen.encoding

/**
 * 单条编码候选：编码种类 + 置信度 + 人话依据。
 *
 * 为什么置信度是 0.0..1.0 双精度：BOM 定死给 1.0，启发式按命中比例落在中间档；
 * 上层按置信度排序选首项，证据不足时首项仍是 UNKNOWN，不会硬猜。
 */
data class EncodingCandidate(
    val kind: EncodingKind,
    val confidence: Double,
    /** 依据说明：哪一路命中（BOM 字节 / UTF-8 严格校验 / 双字节命中比例 / 零字节模式）。 */
    val evidence: String,
)
