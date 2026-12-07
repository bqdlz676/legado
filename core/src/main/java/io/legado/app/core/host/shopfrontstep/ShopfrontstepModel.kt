package io.legado.app.core.host.shopfrontstep

/**
 * 市集五阶判定（市肆口径：村集 / 镇市 / 县市 / 州市 / 都会市）。
 *
 * 本模块只做层级归属的城市生活注记：给阶边界、给落阶判定，
 * 不接行政区划数据，不做历史沿革考证。非标准层级名的归属表写死在 Host。
 */

/**
 * 市集层级。
 * @param rank 阶序 1–5，越大层级越高
 * @param label 中文阶名
 * @param minStalls 该阶对应的摊档数下界（含）
 * @param minVisitors 该阶对应的日均客流下界（含）
 */
enum class MarketTier(
    val rank: Int,
    val label: String,
    val minStalls: Int,
    val minVisitors: Int
) {
    /** 村集：村口定期集散的小集，摊档与客流都在最低档。 */
    VILLAGE(1, "村集", 1, 1),

    /** 镇市：乡镇驻地日常集市，摊档成街、客流覆盖周边村落。 */
    TOWN(2, "镇市", 21, 501),

    /** 县市：县城关厢集市，摊档成行成市，客流跨乡镇汇集。 */
    COUNTY(3, "县市", 81, 2001),

    /** 州市：府州一级城厢大市，摊档品类齐全，客流跨县汇集。 */
    PREFECTURE(4, "州市", 301, 8001),

    /** 都会市：首府/都城级大市，摊档与客流均为最高档。 */
    METROPOLIS(5, "都会市", 801, 30001);

    companion object {
        /** 按阶序反查层级；越序返回 null，由调用方走失败分支。 */
        fun ofRank(rank: Int): MarketTier? =
            entries.firstOrNull { it.rank == rank }
    }
}

/**
 * 落阶成功结果。
 * @param tier 最终归属层级
 * @param stallRank 摊档指标单独对照出的阶序
 * @param visitorRank 客流指标单独对照出的阶序
 */
data class StepResult(
    val tier: MarketTier,
    val stallRank: Int,
    val visitorRank: Int
)

/** 落阶失败结果：错误码 + 中文说明；非法层级一律返回本对象，不抛异常。 */
data class StepError(
    val code: Int,
    val message: String
)

/** 出参封闭类型：成功/失败显式分支，杜绝 null 返回。 */
sealed class StepOutcome {
    data class Ok(val result: StepResult) : StepOutcome()
    data class Fail(val error: StepError) : StepOutcome()
}

/**
 * 阶边界描述：一阶对应的摊档/客流区间，上界为空表示该阶无上界。
 * 导出边界表供展示与测试对照，不参与落阶判定本身。
 */
data class TierBoundary(
    val tier: MarketTier,
    val stallsFrom: Int,
    val stallsTo: Int?,
    val visitorsFrom: Int,
    val visitorsTo: Int?
)

/**
 * 批次层级跨度：最低阶、最高阶与跨阶数。
 * 跨度大说明一批市集规模参差，汇总均值需要配合分阶结构一起看。
 */
data class StepSpread(
    val minRank: Int,
    val maxRank: Int,
    val span: Int
)

/** 错误码集中编号，便于测试与排障对照。 */
enum class StepErrorCode(val code: Int, val label: String) {
    /** 指标含 NaN 或无穷大，无法对照阶边界。 */
    NOT_A_FINITE_NUMBER(201, "指标不是有限数值"),

    /** 摊档数或客流为负，集市指标不允许为负。 */
    NEGATIVE_METRIC(202, "摊档数与客流均不得为负"),

    /** 别名/旧称不在写死的归属表内，无法确定层级。 */
    UNKNOWN_ALIAS(203, "层级名称未收录，无法归属");

    fun fail(message: String): StepOutcome.Fail =
        StepOutcome.Fail(StepError(code, message))
}
