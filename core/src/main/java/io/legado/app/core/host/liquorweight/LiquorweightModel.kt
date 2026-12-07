package io.legado.app.core.host.liquorweight

/**
 * 茶品双权重排序模型：汤色分与耐泡分按两套权重合成总分，输出 TopK 与贡献分解、档位。
 *
 * 为什么权重随枚举携带：两套口径（均衡/汤色优先）是业务可切换项，权重写在枚举上，
 * Host 只做加权与排序，Stats 只做汇总。纯 JVM，无 IO 无时钟。
 */

/** 权重方案：BALANCED 汤色/耐泡各半；COLOR_FIRST 汤色占七成、耐泡三成。 */
enum class WeightScheme(
    val weightColor: Double,
    val weightBrew: Double,
) {
    BALANCED(0.5, 0.5),
    COLOR_FIRST(0.7, 0.3),
}

/** 总分档位：EXCELLENT ≥85；GOOD 70–84；FAIR 55–69；WEAK <55。分界与评分 0–100 对齐。 */
enum class ScoreBand {
    EXCELLENT,
    GOOD,
    FAIR,
    WEAK,
}

/** 归因码：OK 入榜；SCORE_NAN 分数非数字；SCORE_INVALID 分数越界；EMPTY_LIST 入参为空。 */
enum class WeightReason {
    OK,
    SCORE_NAN,
    SCORE_INVALID,
    EMPTY_LIST,
}

/** 待排序茶品：id 稳定标识，name 用于平局展示，两维分均为 0–100。 */
data class TeaEntry(
    val id: String,
    val name: String,
    val colorScore: Double,
    val brewScore: Double,
)

/** 被拒条目：保留 id/name 与拒绝码，便于前端列出“未参评”原因，不静默丢弃。 */
data class RejectedEntry(
    val id: String,
    val name: String,
    val reason: WeightReason,
)

/**
 * 入榜条目：rank 从 1 起；score 为加权总分；colorPart/brewPart 为两维贡献分解，
 * 两者之和等于 score；colorShare/brewShare 为两维占比（0–1），供条形图逐维拆解。
 */
data class WeightedEntry(
    val rank: Int,
    val entry: TeaEntry,
    val score: Double,
    val colorPart: Double,
    val brewPart: Double,
    val colorShare: Double,
    val brewShare: Double,
    val band: ScoreBand,
)

/** 单方案汇总：方案口径、入榜条目数、该方案下平均总分，供两套方案并列对比。 */
data class SchemeSummary(
    val scheme: WeightScheme,
    val entryCount: Int,
    val averageScore: Double,
)

/** 排序结果：ranked 为全量入榜（已排序），topK 为前 K 条，rejected 为被拒清单。 */
data class WeightResult(    val scheme: WeightScheme,
    val ranked: List<WeightedEntry>,
    val rejected: List<RejectedEntry>,
    val topK: List<WeightedEntry>,
    val reason: WeightReason,
    val valid: Boolean,
) {
    companion object {
        /** 初始空态：未排序时的确定对象，三个清单均为空，禁止返回 null。 */
        fun initial(): WeightResult = WeightResult(
            scheme = WeightScheme.BALANCED,
            ranked = emptyList(),
            rejected = emptyList(),
            topK = emptyList(),
            reason = WeightReason.EMPTY_LIST,
            valid = false,
        )
    }
}

/** 分数合法区间：0–100；越界与 NaN 一律拒绝参评。 */
object ScoreBounds {
    const val SCORE_MIN: Double = 0.0
    const val SCORE_MAX: Double = 100.0

    /** 档位分界：85 以上优，70 以上良，55 以上中，其余弱。 */
    const val BAND_EXCELLENT: Double = 85.0
    const val BAND_GOOD: Double = 70.0
    const val BAND_FAIR: Double = 55.0
}
