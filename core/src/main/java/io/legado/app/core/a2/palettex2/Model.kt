package io.legado.app.core.a2.palettex2

/**
 * palettex2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么调色板必须标态：正常出板、像素不足按实截断、空候选 / 非法口径占位，
 * 三类回执口径不同；类型化标记防止上层把截断板或兜底占位当成完整主色板。
 */
enum class Palettex2Mark2 {
    /** 正常出板 / 正常查找。 */
    PLAIN,

    /** 兜底推定态：单点或退化样本按持平口径处理。 */
    ASSUMED,

    /** 越界截断态：候选像素数少于请求色数，按实有像素截断，不硬凑空色箱。 */
    CLAMPED,

    /** 非法输入态：请求色数 ≤0、频次下限 <0、容量 ≤0、候选为空；回执占位空列表。 */
    INVALID,
}

/** 量化色 + 频次计数，供频次裁剪与加权挑选。 */
data class FreqColor2(val argb: Int, val count: Long)

/**
 * 中位切分出板回执。
 *
 * @param colors 各色箱质心主色 ARGB 列表
 * @param requested 调用方请求色数
 * @param actual 实际产出颜色数
 * @param trimmed 因频次 / 容量裁剪掉的候选条数
 * @param mark 三态标记
 */
data class Palettex2Out2(
    val colors: List<Int>,
    val requested: Int,
    val actual: Int,
    val trimmed: Int,
    val mark: Palettex2Mark2,
)

/**
 * 最近色查找回执。
 *
 * @param argb 命中的调色板颜色
 * @param distance 与目标色的 RGB 平方距离（dr²+dg²+db²）
 * @param index 命中标号；空调色板为 -1
 * @param mark 三态标记
 */
data class Nearest2(val argb: Int, val distance: Int, val index: Int, val mark: Palettex2Mark2)

/**
 * 调色板合并回执。
 *
 * @param colors 合并去重后的稳定色板（先左板后右板，首次出现优先）
 * @param droppedDuplicates 合并时按重复色剔除的条数
 * @param mark 三态标记
 */
data class MergedPalette2(val colors: List<Int>, val droppedDuplicates: Int, val mark: Palettex2Mark2)

/**
 * 频次裁剪回执。
 *
 * @param kept 保留下来的频次色
 * @param trimmed 被裁剪掉的候选条数
 * @param mark 三态标记
 */
data class TrimOut2(val kept: List<FreqColor2>, val trimmed: Int, val mark: Palettex2Mark2)
