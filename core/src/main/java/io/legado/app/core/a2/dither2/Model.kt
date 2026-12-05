package io.legado.app.core.a2.dither2

/**
 * dither2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么抖动必须标态：正常出栅、边界收口、退化口径占位三类回执口径不同；
 * 类型化标记防止上层把边界截断结果当成全帧抖动结果。
 */
enum class Dither2Mark2 {
    /** 正常抖动出栅。 */
    PLAIN,

    /** 兜底推定态：单点或退化样本按持平口径处理。 */
    ASSUMED,

    /** 边界收口态：贴边像素按框内口径处理，向外不扩散。 */
    CLAMPED,

    /** 非法输入态：宽 / 高 ≤0、级数 <2、像素长度与尺寸不齐、矩阵阶数非法；回执占位空数组。 */
    INVALID,
}

/**
 * 有序抖动回执。
 *
 * @param pixels 输出灰度 ARGB 序列，行优先；非法为空数组
 * @param width 帧宽
 * @param height 帧高
 * @param mark 三态标记
 */
data class OrderedDither2(val pixels: IntArray, val width: Int, val height: Int, val mark: Dither2Mark2)

/**
 * Floyd-Steinberg 误差扩散回执。
 *
 * @param pixels 输出灰度 ARGB 序列，行优先；非法为空数组
 * @param width 帧宽
 * @param height 帧高
 * @param rowsDiffused 实际向下扩散过误差的行数（末行不向下扩散）
 * @param mark 三态标记
 */
data class FsDither2(
    val pixels: IntArray,
    val width: Int,
    val height: Int,
    val rowsDiffused: Int,
    val mark: Dither2Mark2,
)
