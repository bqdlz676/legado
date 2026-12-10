package io.legado.app.core.a2.timeline2

import kotlin.math.floor

/** 吸附结论：吸附到网格 / 偏移过大保留原值 / 网格非法，三者互斥。 */
sealed interface SnapOutcome {

    /**
     * 已吸附到所在格的下沿刻度。
     *
     * @param original 原始时刻
     * @param snapped 吸附后的网格时刻
     * @param offset 原始时刻到下沿刻度的距离（秒）
     */
    data class Aligned(
        val original: Double,
        val snapped: Double,
        val offset: Double,
    ) : SnapOutcome

    /**
     * 偏移超过半格：不吸附，保留原值。
     *
     * @param original 原始时刻
     * @param offset 到所在格下沿刻度的距离（秒）；留痕供上层判断是否需要放宽网格
     */
    data class Kept(
        val original: Double,
        val offset: Double,
    ) : SnapOutcome

    /** 网格间距 <=0：网格未就绪，整条判 Invalid，不做吸附推算。 */
    data object Invalid : SnapOutcome
}

/**
 * 批量吸附结果。
 *
 * @param results 逐条吸附结论；网格非法时全部为 Invalid
 * @param invalid 本批是否因网格非法整体失效
 */
data class SnapBatch(
    val results: List<SnapOutcome>,
    val invalid: Boolean,
)

/**
 * 网格吸附器：时刻落在所在格的下半格则贴到下沿刻度，上半格保留原值。
 *
 * 为什么以下沿刻度为锚而不是最近刻度：时间轴刻度常是年代或章节分界，吸附语义是
 * "归到本格起点"；若按最近刻度，上半格的点会被推到下一格起点，跨格挪动超出了
 * "对齐到所属刻度"的预期。半格为界：偏移不超半格贴下沿，超半格说明原值更靠格尾，
 * 强行下拉位移过大，故保留原值。
 */
object SnapGrid {

    /**
     * 吸附单个时刻。
     *
     * @param value 原始时刻（秒）
     * @param grid 网格间距（秒）；<=0 判 Invalid
     */
    fun snap(value: Double, grid: Double): SnapOutcome {
        if (grid <= 0.0) {
            return SnapOutcome.Invalid
        }
        val anchor = floor(value / grid) * grid
        val offset = value - anchor
        return if (offset <= grid / 2.0) {
            SnapOutcome.Aligned(original = value, snapped = anchor, offset = offset)
        } else {
            SnapOutcome.Kept(original = value, offset = offset)
        }
    }

    /**
     * 批量吸附；网格非法时整批标 invalid，逐条结论同为 Invalid，不部分吸附。
     *
     * @param values 原始时刻序列
     * @param grid 网格间距（秒）；<=0 整批 Invalid
     */
    fun snapAll(values: List<Double>, grid: Double): SnapBatch {
        if (grid <= 0.0) {
            return SnapBatch(results = values.map { SnapOutcome.Invalid }, invalid = true)
        }
        return SnapBatch(results = values.map { snap(it, grid) }, invalid = false)
    }
}
