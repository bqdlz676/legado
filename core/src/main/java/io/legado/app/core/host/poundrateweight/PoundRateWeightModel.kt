package io.legado.app.core.host.poundrateweight

// 本包口径：双权重排序——按舂捣率与水利耗用给碓次排序，并逐条分解两段贡献。
// 只做纯计算，不接界面、不读外部数据源。

/**
 * 权重方案。
 * @param wRate 舂捣段权重；
 * @param wWater 水利段权重；两段权重之和为 1，得分才是可比较的加权和。
 */
enum class PoundRateScheme(
    val label: String,
    val wRate: Double,
    val wWater: Double
) {
    /** 均衡：舂捣与省水各半，默认方案。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 出水优先：水利耗用占七成，偏向省水的碓次。 */
    WATER_FIRST("出水优先", 0.3, 0.7);

    /** 权重和校验：恒为 1，越界方案不应出现。 */
    val weightSum: Double get() = wRate + wWater

    companion object {
        /** 两套方案有序清单，供上层切换方案时直读。 */
        fun all(): List<PoundRateScheme> = values().toList()
    }
}

/**
 * 待排序碓次条目。
 * @param id 碓次标识；
 * @param rate 舂捣率（次/分），越高越好；
 * @param waterUse 水利耗用（流量单位），越低越好。
 */
data class PoundRateWeightItem(
    val id: String,
    val rate: Double,
    val waterUse: Double
) {
    /** 是否可入算：两段都有限且非负；非法条目交给 Host 体检分支拦截。 */
    val isUsable: Boolean
        get() = rate.isFinite() && waterUse.isFinite() && rate >= 0.0 && waterUse >= 0.0

    companion object {
        /** 空条目：id 留空、数值归零，兜底占位，不返回 null。 */
        val Empty = PoundRateWeightItem("", 0.0, 0.0)
    }
}

/**
 * 排序后的一行结果。
 * @param rank 名次，1 起；
 * @param score 加权总分；
 * @param rateContribution 舂捣段原始贡献（未归一的加权项）；
 * @param waterContribution 水利段原始贡献；
 * @param rateShare 舂捣段占比（两段贡献归一到 1）；
 * @param waterShare 水利段占比。
 */
data class RankedPoundRow(
    val item: PoundRateWeightItem,
    val rank: Int,
    val score: Double,
    val rateContribution: Double,
    val waterContribution: Double,
    val rateShare: Double,
    val waterShare: Double
)

/**
 * 排序汇总：条数、头名、均分与方案名的扁平形态，供统计层只读引用。
 * 从 Ready 状态归约而来，不保留整行列表引用。
 */
data class PoundRateSummary(
    val count: Int,
    val topId: String,
    val avgScore: Double,
    val schemeLabel: String
)

/** 排序错误码：入参不合法时出码，不抛异常。 */
enum class PoundRateWeightCode(val label: String) {
    OK("排序成立"),
    EMPTY_LIST("条目为空"),
    NOT_FINITE("数值含 NaN 或无穷"),
    NEGATIVE("数值为负");

    val valid: Boolean get() = this == OK
}

/** 宿主状态：排序结果 / 非法说明 / 空态。 */
sealed interface PoundRateWeightState {

    /** 命中结果：附采用的方案与有序行。 */
    data class Ready(
        val scheme: PoundRateScheme,
        val rows: List<RankedPoundRow>
    ) : PoundRateWeightState

    /** 非法入参：错误码 + 原因。 */
    data class Invalid(val code: PoundRateWeightCode, val reason: String) : PoundRateWeightState

    /** 空态：无条目可排时占位。 */
    data object Empty : PoundRateWeightState
}
