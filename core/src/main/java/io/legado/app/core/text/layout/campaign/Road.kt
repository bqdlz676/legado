package io.legado.app.core.text.layout.campaign

/**
 * 路况系数回执。
 *
 * @property coefficient 行程折减系数：在基速上相乘。
 * @property assumed 路况未登记，按无路兜底；宁慢勿快，快出来的日程会把读者带到不存在的日期。
 */
data class RoadResult(
    val coefficient: Double,
    val assumed: Boolean,
)

/**
 * 路况折减表：道越好折减越小，山道栈道盘旋难行，无路只能探步推进。
 */
object Road {

    private val TABLE = mapOf(
        "官道" to 1.0,
        "驿道" to 0.9,
        "山道" to 0.5,
        "栈道" to 0.4,
        "无路" to 0.2,
    )

    /** 未知路况兜底系数：无路。 */
    const val FALLBACK: Double = 0.2

    fun factor(label: String): RoadResult {
        val known = TABLE[label]
        if (known != null) return RoadResult(known, false)
        // 未知路况不猜成大路：按无路慢算，日程偏长可被后续校正，偏短则直接错史。
        return RoadResult(FALLBACK, true)
    }
}
