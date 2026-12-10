package io.legado.app.core.a2.kwic2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 窗口完整落在文本内部，无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：本层当前无缺省回落场景，预留档位供上层默认字数口径。
 * - [CLAMPED] 越界钳制态：请求字数 / 命中区间被文本边界夹回。
 * - [INVALID] 非法输入态：空文本、命中起点为负、终点超长、起点晚于终点。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 命中窗口半开区间 [start, end)。 */
data class KwicWindow2(
    val start: Int,
    val end: Int,
    val mark: Mark2,
) {
    /** 窗口字数；反转区间长度记 0。 */
    val length: Int get() = if (end > start) end - start else 0
}

/**
 * 命中片段回执：前段 / 命中段 / 后段 + 边界留痕。
 *
 * @param left 前段原文（不含省略号；省略号插入位置由 [headTrim] 定）
 * @param match 命中原文，原样取自文本
 * @param right 后段原文（不含省略号；省略号插入位置由 [tailTrim] 定）
 * @param windowStart 窗口半开起点
 * @param windowEnd 窗口半开终点
 * @param headTrim 前段在文本首侧被截：可往前取的字数少于请求值
 * @param tailTrim 后段在文本尾侧被截：可往后取的字数少于请求值
 * @param mark 三态标记
 */
data class KwicHit2(
    val left: String,
    val match: String,
    val right: String,
    val windowStart: Int,
    val windowEnd: Int,
    val headTrim: Boolean,
    val tailTrim: Boolean,
    val mark: Mark2,
)
