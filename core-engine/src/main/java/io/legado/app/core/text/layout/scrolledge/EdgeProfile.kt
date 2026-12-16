package io.legado.app.core.text.layout.scrolledge

/** 卷轴四条边；点列坐标仍按页面系（x 向右、y 向下）给，朝向由渲染层映射。 */
enum class EdgeSide { TOP, BOTTOM, LEFT, RIGHT }

/**
 * 一条边的轮廓采样：沿走向等距取 [samples] 个点，叠加包边内距与起伏偏移。
 *
 * 〔采样口径〕沿走向归一位置 t=i/(n−1)，首点 t=0、末点 t=1，与起伏基底首尾同相；
 * 点数恒等于钳制后的样本数，退化样本不缩成单点。
 *
 * 〔钳制口径〕samples <2 钳 2；insetPx <0 钳 0；任一被钳并入结果 [EdgeOutline.clamped]。
 */
data class EdgeProfile(
    val side: EdgeSide,
    val lengthPx: Double,
    val samples: Int,
) {

    /** 钳制后的采样点数；少于 2 无法成线，退回 2。 */
    val sampleCount: Int = if (samples < 2) 2 else samples

    /** 构造期样本数被钳制。 */
    val samplesClamped: Boolean = samples < 2

    /**
     * 出轮廓点列。
     *
     * @param wave 起伏参数；逐点取偏移。
     * @param insetPx 包边内距（px），正文与边沿基线之间的固定留白；负值钳 0。
     */
    fun points(wave: EdgeWave, insetPx: Double): EdgeOutline {
        val insetClamped = !insetPx.isFinite() || insetPx < 0.0
        val inset = if (insetClamped) 0.0 else insetPx
        val length = if (!lengthPx.isFinite()) 0.0 else lengthPx
        val n = sampleCount
        val points = ArrayList<EdgePoint>(n)
        for (i in 0 until n) {
            val t = if (n == 1) 0.0 else i.toDouble() / (n - 1)
            val along = t * length
            val inward = inset + wave.offsetAt(t).offset
            points += EdgePoint(along = along, inward = inward)
        }
        return EdgeOutline(points = points, clamped = samplesClamped || insetClamped)
    }
}

/**
 * 一条边的轮廓采样结果。
 *
 * @property points 轮廓点列；首末点归一走向 0 / 1。
 * @property clamped 样本数或内距被钳制过。
 */
data class EdgeOutline(
    val points: List<EdgePoint>,
    val clamped: Boolean,
)

/**
 * 边沿轮廓点：沿走向坐标 + 离基线向内的距离。
 *
 * @property along 沿走向距离（px）；横边为 x，竖边为 y。
 * @property inward 离基线向内距离（px）；含固定内距与起伏偏移，可负（向外鼓）。
 */
data class EdgePoint(
    val along: Double,
    val inward: Double,
)
