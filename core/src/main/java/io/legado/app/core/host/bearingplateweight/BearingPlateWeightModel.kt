package io.legado.app.core.host.bearingplateweight

/**
 * 双权重排序模型：按刻度密度与偏角误差两套得分算盘品排序，
 * 输出 TopK 与逐条贡献分解（密度段占比、误差段占比）；两套权重方案可切。
 *
 * 口径：总分 = 密度权重 × 密度分 + 误差权重 × 误差分；
 * 贡献分解拆回两项，占比 = 单项贡献 / 总分，供注记层说明每件盘片靠哪一项上榜。
 */

/** 排序方案：权重写死在枚举里，调用方不能传入负数权重。
 *  BALANCED 等权，PRECISION_FIRST 重误差精度。 */
enum class BearingPlateWeightScheme(
    val densityWeight: Double,
    val errorWeight: Double,
    val label: String
) {
    /** 均衡：密度与误差各占五成。 */
    BALANCED(0.5, 0.5, "均衡"),

    /** 精度优先：误差分占七成，密度分占三成。 */
    PRECISION_FIRST(0.3, 0.7, "精度优先");

    companion object {
        /** 按名取方案；未知名回落均衡，避免调用方拿到 null。 */
        fun byName(name: String): BearingPlateWeightScheme {
            return values().firstOrNull { it.name == name } ?: BALANCED
        }
    }
}

/** 待排序盘片：
 *  @param id 盘片唯一标识，平分时按 id 升序兜底，保证排序确定；
 *  @param densityScore 刻度密度分，建议取值 [0,1]，本包不做区间强制；
 *  @param errorScore 误差段得分（误差越小得分越高），建议取值 [0,1]。
 */
data class BearingPlateWeightItem(
    val id: String,
    val densityScore: Double,
    val errorScore: Double
)

/** 排序配置：方案与 TopK 条数。
 *  @param scheme 权重方案；
 *  @param topK 期望上榜条数，必须为正整数；超过条目数时截断为全部条目。
 */
data class BearingPlateWeightConfig(
    val scheme: BearingPlateWeightScheme,
    val topK: Int
)

/** 单条上榜记录：
 *  @param id 盘片标识；
 *  @param rank 名次，从 1 起；
 *  @param total 合成总分；
 *  @param densityContrib 密度贡献 = 密度权重 × 密度分；
 *  @param errorContrib 误差贡献 = 误差权重 × 误差分；
 *  @param densityShare 密度段占比 = 密度贡献 / 总分；
 *  @param errorShare 误差段占比 = 误差贡献 / 总分。
 */
data class BearingPlateWeightRanked(
    val id: String,
    val rank: Int,
    val total: Double,
    val densityContrib: Double,
    val errorContrib: Double,
    val densityShare: Double,
    val errorShare: Double
) {
    /** 贡献自洽校验：两项贡献之和必须等于总分，容差内视为一致。
     *  适用条件：调试与测试层核对分解口径时使用。 */
    fun contributionsMatch(): Boolean {
        val sum = densityContrib + errorContrib
        return kotlin.math.abs(sum - total) <= BearingPlateWeightConstants.CONTRIBUTION_EPS
    }

    /** 占比自洽校验：两段占比之和必须等于 1，容差内视为一致。 */
    fun sharesMatch(): Boolean {
        val sum = densityShare + errorShare
        return kotlin.math.abs(sum - 1.0) <= BearingPlateWeightConstants.CONTRIBUTION_EPS
    }
}

/** 错误码：0 为排序成功，其余为入参非法。 */
enum class BearingPlateWeightCode(val code: Int, val reason: String) {
    /** 排序成功。 */
    OK(0, "排序成功"),

    /** 待排条目为空，没有可排序对象。 */
    ERR_EMPTY(1, "待排条目为空"),

    /** TopK 必须为正整数。 */
    ERR_TOPK_INVALID(2, "TopK 必须为正整数"),

    /** 分数含 NaN 或无穷大，合成总分不可比。 */
    ERR_SCORE_NAN(3, "分数含 NaN 或无穷大"),

    /** 盘片标识为空，平分兜底与回源都无法进行。 */
    ERR_ID_BLANK(4, "盘片标识为空"),

    /** 内部兜底：理论上不应到达。 */
    ERR_INTERNAL(5, "内部兜底，不应到达");

    companion object {
        fun fromCode(code: Int): BearingPlateWeightCode {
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
data class BearingPlateWeightResult(
    val ok: Boolean,
    val code: Int,
    val message: String,
    val scheme: BearingPlateWeightScheme,
    val requestedK: Int,
    val topK: List<BearingPlateWeightRanked>,
    val allRanked: List<BearingPlateWeightRanked>
) {
    companion object {
        /** 错误工厂：榜单回落空表，杜绝半初始化。 */
        fun error(
            code: BearingPlateWeightCode,
            scheme: BearingPlateWeightScheme,
            requestedK: Int
        ): BearingPlateWeightResult {
            return BearingPlateWeightResult(
                ok = false,
                code = code.code,
                message = code.reason,
                scheme = scheme,
                requestedK = requestedK,
                topK = emptyList(),
                allRanked = emptyList()
            )
        }

        /** 成功工厂：全量榜单与 TopK 切片分别填入。 */
        fun success(
            scheme: BearingPlateWeightScheme,
            requestedK: Int,
            allRanked: List<BearingPlateWeightRanked>,
            topK: List<BearingPlateWeightRanked>
        ): BearingPlateWeightResult {
            return BearingPlateWeightResult(
                ok = true,
                code = BearingPlateWeightCode.OK.code,
                message = BearingPlateWeightCode.OK.reason,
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

    /** 上榜条数；错误时为 0。 */
    fun rankedCount(): Int = topK.size
}

/** 排序常量：平分兜底方向与自洽容差写死在此处。 */
object BearingPlateWeightConstants {
    /** 平分时 id 升序：字典序在前的盘片名次靠前，保证榜单可复现。 */
    const val TIE_BREAK_ASC_ID: Boolean = true

    /** 贡献与占比自洽容差：浮点合成与拆回的差值在此范围内视为一致。 */
    const val CONTRIBUTION_EPS: Double = 1e-9
}
