package io.legado.app.core.host.abacusweight

/**
 * 器具双权重排序模型：按量程分与精度分两套权重合成总分，
 * 输出 TopK 与贡献分解；两套权重可在三种方案间切换。
 *
 * 口径：总分 = 量程权重 × 量程分 + 精度权重 × 精度分；
 * 贡献分解拆回两项，便于注记层说明每件器具靠哪一项上榜。
 */

/** 排序方案：权重写死在枚举里，调用方不能传入负数权重。
 *  RANGE_FIRST 重量程，PRECISION_FIRST 重精度，BALANCED 等权。 */
enum class AbacusWeightScheme(
    val rangeWeight: Double,
    val precisionWeight: Double,
    val label: String
) {
    /** 量程优先：量程分占七成，精度分占三成。 */
    RANGE_FIRST(0.7, 0.3, "量程优先"),

    /** 精度优先：精度分占七成，量程分占三成。 */
    PRECISION_FIRST(0.3, 0.7, "精度优先"),

    /** 均衡：两项各占五成。 */
    BALANCED(0.5, 0.5, "均衡");

    companion object {
        /** 按名取方案；未知名回落均衡，避免调用方拿到 null。 */
        fun byName(name: String): AbacusWeightScheme {
            return values().firstOrNull { it.name == name } ?: BALANCED
        }
    }
}

/** 待排序器具：
 *  @param id 器具唯一标识，平分时按 id 升序兜底，保证排序确定；
 *  @param rangeScore 量程分，取值建议 [0,1]，本包不做区间强制；
 *  @param precisionScore 精度分，取值建议 [0,1]。
 */
data class AbacusWeightItem(
    val id: String,
    val rangeScore: Double,
    val precisionScore: Double
)

/** 排序配置：方案与 TopK 条数。
 *  @param scheme 权重方案；
 *  @param topK 期望上榜条数，必须为正整数；超过条目数时截断为全部条目。
 */
data class AbacusWeightConfig(
    val scheme: AbacusWeightScheme,
    val topK: Int
)

/** 单条上榜记录：
 *  @param id 器具标识；
 *  @param rank 名次，从 1 起；
 *  @param total 合成总分；
 *  @param rangeContrib 量程贡献 = 量程权重 × 量程分；
 *  @param precisionContrib 精度贡献 = 精度权重 × 精度分。
 */
data class AbacusWeightRanked(
    val id: String,
    val rank: Int,
    val total: Double,
    val rangeContrib: Double,
    val precisionContrib: Double
) {
    /** 贡献自洽校验：两项贡献之和必须等于总分，容差内视为一致。
     *  适用条件：调试与测试层核对分解口径时使用。 */
    fun contributionsMatch(): Boolean {
        val sum = rangeContrib + precisionContrib
        return kotlin.math.abs(sum - total) <= AbacusWeightConstants.CONTRIBUTION_EPS
    }
}

/** 错误码：0 为排序成功，其余为入参非法。 */
enum class AbacusWeightCode(val code: Int, val reason: String) {
    /** 排序成功。 */
    OK(0, "排序成功"),

    /** 待排条目为空，没有可排序对象。 */
    ERR_EMPTY(1, "待排条目为空"),

    /** TopK 必须为正整数。 */
    ERR_TOPK_INVALID(2, "TopK 必须为正整数"),

    /** 分数含 NaN 或无穷大，合成总分不可比。 */
    ERR_SCORE_NAN(3, "分数含 NaN 或无穷大"),

    /** 器具标识为空，平分兜底与回源都无法进行。 */
    ERR_ID_BLANK(4, "器具标识为空"),

    /** 内部兜底：理论上不应到达。 */
    ERR_INTERNAL(5, "内部兜底，不应到达");

    companion object {
        /** 按错误码回查枚举；未登记码回落内部兜底，避免调用方拿到 null 无法分支。 */
        fun fromCode(code: Int): AbacusWeightCode {
            return values().firstOrNull { it.code == code } ?: ERR_INTERNAL
        }
    }
}

/** 排序结果：
 *  @param ok 是否成功；
 *  @param code 错误码；
 *  @param message 人读说明；
 *  @param scheme 使用的权重方案；
 *  @param requestedK 原始请求条数；
 *  @param topK 上榜记录（已截断）；
 *  @param allRanked 全量排序记录，供注记层展开完整榜单。
 */
data class AbacusWeightResult(
    val ok: Boolean,
    val code: Int,
    val message: String,
    val scheme: AbacusWeightScheme,
    val requestedK: Int,
    val topK: List<AbacusWeightRanked>,
    val allRanked: List<AbacusWeightRanked>
) {
    companion object {
        /** 错误工厂：榜单回落空表，杜绝半初始化。 */
        fun error(code: AbacusWeightCode, scheme: AbacusWeightScheme, requestedK: Int): AbacusWeightResult {
            return AbacusWeightResult(
                ok = false,
                code = code.code,
                message = code.reason,
                scheme = scheme,
                requestedK = requestedK,
                topK = emptyList(),
                allRanked = emptyList()
            )
        }

        /**
         * 成功工厂：全量榜单与 TopK 切片分别填入。
         * 为什么两处一次构造：全量与切片同源填入，避免调用方自行切片导致 K 与全量榜单脱节。
         */
        fun success(
            scheme: AbacusWeightScheme,
            requestedK: Int,
            allRanked: List<AbacusWeightRanked>,
            topK: List<AbacusWeightRanked>
        ): AbacusWeightResult {
            return AbacusWeightResult(
                ok = true,
                code = AbacusWeightCode.OK.code,
                message = AbacusWeightCode.OK.reason,
                scheme = scheme,
                requestedK = requestedK,
                topK = topK,
                allRanked = allRanked
            )
        }
    }

    /** 榜首总分；空榜回落 0.0。 */
    fun topScore(): Double {
        return allRanked.firstOrNull()?.total ?: 0.0
    }

    /**
     * 上榜条数；错误时为 0。
     * 为什么以 TopK 为准：对外只承诺上榜口径，全量条数由 allRanked 单独取，两处不混。
     */
    fun rankedCount(): Int = topK.size
}

/** 排序常量：平分兜底方向与分数合法性阈值写死在此处。 */
object AbacusWeightConstants {
    /** 平分时 id 升序：字典序在前的器具名次靠前，保证榜单可复现。 */
    const val TIE_BREAK_ASC_ID: Boolean = true

    /** 贡献自洽容差：浮点合成与拆回的差值在此范围内视为一致。 */
    const val CONTRIBUTION_EPS: Double = 1e-9
}
