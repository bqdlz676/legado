package io.legado.app.core.host.whistlerank

/**
 * 陶哨双权重排序模块 —— 数据模型与权重方案。
 * 口径：按音孔数与壁厚一致性双权重排序，输出 TopK 与逐条贡献分解；
 * 两套权重方案可切：均衡 / 音孔优先。
 */

/** 参评哨件：编号、音孔数、各测点壁厚标准差 mm（越小越一致）。 */
data class RankEntry(
    val id: String,
    val holeCount: Int,
    val wallStdMm: Double
)

/** 权重方案：孔段权重 + 壁段权重，两套之和应为 1，排序时各自归一。 */
class WeightScheme(
    val name: String,
    val holeWeight: Double,
    val wallWeight: Double
) {

    companion object {
        /** 均衡方案：孔数与壁厚一致性各占一半。 */
        val BALANCED = WeightScheme("均衡", 0.5, 0.5)

        /** 音孔优先方案：孔数占七成，一致性占三成，适合先比可奏音域。 */
        val HOLE_FIRST = WeightScheme("音孔优先", 0.7, 0.3)

        /** 全部预置方案，供批量切换对照。 */
        fun all(): List<WeightScheme> = listOf(BALANCED, HOLE_FIRST)
    }
}

/** 归一化参考常量：孔数参考上限、一致性失效标准差 mm。 */
object RankBounds {
    /** 音孔数参考上限：达到即孔段满分。 */
    const val REFERENCE_HOLES = 8
    /** 壁厚标准差达到此值即壁段零分；小于零视为非法。 */
    const val STD_FAIL_MM = 2.0
    /** 排序并列时的名次兜底偏移，保证结果确定。 */
    const val MIN_SHARE = 0.0
}

/** 排序单行：含总分与两段加权分、两段贡献占比。 */
data class RankRow(
    val id: String,
    val rank: Int,
    val totalScore: Double,
    val holeSegment: Double,
    val wallSegment: Double,
    val holeShare: Double,
    val wallShare: Double
)

/** 排序结果：完整行、TopK 行与被剔除的非法编号分列存放。 */
data class RankResult(
    val schemeName: String,
    val rows: List<RankRow>,
    val topK: List<RankRow>,
    val invalidIds: List<String>
) {
    /** 参评件数（合法件），供统计层取用。 */
    val validCount: Int
        get() = rows.size
}

/** 单件归一化与分段明细：供调试与贡献分解回显，口径与排序行一致。 */
data class ScoreBreakdown(
    val id: String,
    val holeRaw: Double,
    val wallRaw: Double,
    val holeSegment: Double,
    val wallSegment: Double,
    val totalScore: Double
)

/** 入参校验口径集中处：Host 与测试共用同一套非法理由。 */
object RankValidator {

    /**
     * 返回非法理由；合法返回 null。
     * 判据顺序：编号非空 → 孔数非负 → 标准差有限且非负，
     * 先报最先命中的问题，避免一条件携带多个含糊结论。
     */
    fun invalidReason(entry: RankEntry): String? {
        if (entry.id.isBlank()) {
            return "编号为空"
        }
        if (entry.holeCount < 0) {
            return "音孔数为负"
        }
        if (!entry.wallStdMm.isFinite()) {
            return "壁厚标准差非有限数"
        }
        if (entry.wallStdMm < 0.0) {
            return "壁厚标准差为负"
        }
        return null
    }
}
