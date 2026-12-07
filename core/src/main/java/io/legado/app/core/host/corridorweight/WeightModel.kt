package io.legado.app.core.host.corridorweight

/**
 * 游线权重模型：按景深与游时双权重给景点排序，输出 TopK 与贡献分解。
 * 口径：每个景点有 depth 景深（米或归一深度）与 stayMinutes 游时（分钟）；
 * 两套预置权重可切——景深优先偏重景深，游时优先偏重游时；自定义方案在 Host 内归一化。
 */

/** 错误码：0 正常；1 TopK 数量非法；2 权重方案非法；3 景点含非有限值；4 景点列表为空（空结果仍属确定对象）。 */
object WeightCode {
    const val OK = 0
    const val BAD_K = 1
    const val BAD_SCHEME = 2
    const val SPOT_NON_FINITE = 3
    const val EMPTY = 4
}

/** 待排序景点：id 标识；depth 景深；stayMinutes 游时。 */
data class Spot(
    val id: String,
    val depth: Double,
    val stayMinutes: Double
)

/**
 * 权重方案：depthRatio 景深权重，timeRatio 游时权重。
 * 比值不必预先归一，Host 会按两者之和归一；和为 0 判非法。
 */
data class WeightScheme(
    val name: String,
    val depthRatio: Double,
    val timeRatio: Double
) {
    companion object {
        /** 景深优先：重视线纵深，适合观景台、远眺点排序。 */
        val DEPTH_FIRST = WeightScheme("景深优先", 0.7, 0.3)

        /** 游时优先：重停留时长，适合休憩点、节点空间排序。 */
        val TIME_FIRST = WeightScheme("游时优先", 0.3, 0.7)

        /** 预置方案清单：方案切换与查询统一从这里取，避免各处各造一份。 */
        val PRESETS = listOf(DEPTH_FIRST, TIME_FIRST)
    }
}

/**
 * 排序后景点：totalScore 综合分；depthContribution / timeContribution 为两项贡献分解；
 * rank 为名次（从 1 起）。贡献分解相加应等于综合分，供界面拆解“为什么排前面”。
 */
data class WeightedSpot(
    val id: String,
    val totalScore: Double,
    val depthContribution: Double,
    val timeContribution: Double,
    val rank: Int
)

/** 排序结果：topK 为截取后的列表；totalSpots 为参与排序的有效景点数。 */
data class WeightResult(
    val topK: List<WeightedSpot>,
    val schemeName: String,
    val totalSpots: Int,
    val errorCode: Int,
    val message: String
) {
    /** 是否成功：错误码为 0。 */
    val isOk: Boolean
        get() = errorCode == WeightCode.OK
}

/** 综合分档位：按相对均值分高、中、低三档，供界面分组展示。 */
enum class ScoreBand(val code: Int, val label: String) {
    HIGH(1, "高"),
    MID(2, "中"),
    LOW(3, "低")
}

/** 名次条目：id 与名次的轻量对照，供名次表与切换方案后的位次核对。 */
data class RankEntry(
    val id: String,
    val rank: Int,
    val totalScore: Double
)

/** 方案对照快照：两套方案的头部名单、交集与头部稳定度。 */
data class SchemeStability(
    val schemeA: String,
    val schemeB: String,
    val overlapCount: Int,
    val stability: Double
)

/** 权重测算常数：名次起始值与 TopK 下限集中在此。 */
object WeightConstants {
    const val RANK_START = 1
    const val MIN_K = 1
    /** 高档阈值：综合分不低于均值乘此系数判高；低档不高于均值的倒数系数判低，其余居中。 */
    const val HIGH_FACTOR = 1.2
    const val LOW_FACTOR = 0.8
}
