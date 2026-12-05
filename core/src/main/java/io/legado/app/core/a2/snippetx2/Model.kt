package io.legado.app.core.a2.snippetx2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 区间完整落在文本内部，无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：本层当前无缺省回落场景，预留档位供上层默认标签口径。
 * - [CLAMPED] 越界钳制态：区间起点 / 终点被文本边界夹回。
 * - [INVALID] 非法输入态：空文本、全部区间反转或夹空、无有效高亮段。
 */
enum class MarkX2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 高亮区间（不可变），半开半闭 [start, end)。 */
data class XRange2(
    val start: Int,
    val end: Int,
    val mark: MarkX2,
)

/** 展示段（不可变）：原文切片 + 是否高亮。 */
data class XSegment2(
    val text: String,
    val highlighted: Boolean,
)

/**
 * 标记插入回执（不可变）。
 *
 * @param segments 切分后的展示段序列（普通段 / 高亮段交替）
 * @param marked 插入开签闭签后的成品串
 * @param rangeCount 入账的有效高亮区间数（合并后）
 * @param escapedCount 正文侧转义的标记字面量处数
 * @param mark 三态标记
 */
data class MarkedX2(
    val segments: List<XSegment2>,
    val marked: String,
    val rangeCount: Int,
    val escapedCount: Int,
    val mark: MarkX2,
)
