package io.legado.app.core.host.offeringweight

/**
 * 庙室荐献双权重排序模型：龛位段与祭品段分别归一后加权，输出 TopK 与逐条贡献分解。
 *
 * 为什么两段各自归一再加权：龛位单位是尊、祭品单位是量纲不同，直接相加会让量大的一段
 * 压过另一段；先各自除以批次最大值落到 0–1，再按方案权重合并，两段才可互校。
 * 两套权重方案可切，方案只改权重不改口径。
 */

/** 权重方案：TEMPLE_FIRST 庙制优先（龛位重）；OFFERING_FIRST 荐献优先（祭品重）。 */
enum class WeightScheme(
    val alcoveWeight: Double,
    val offeringWeight: Double,
    val label: String,
) {
    TEMPLE_FIRST(0.6, 0.4, "庙制优先"),
    OFFERING_FIRST(0.4, 0.6, "荐献优先"),
    ;

    /** 权重和恒为 1：归一化后总分仍落在 0–1，避免两套方案量纲漂移。 */
    val weightSum: Double
        get() = alcoveWeight + offeringWeight

    /** 方案注记：把两段权重写成可读短句，供注记层随报告一并回读。 */
    fun describe(): String = "$label（龛位 ${(alcoveWeight * 100).toInt()}%，祭品 ${(offeringWeight * 100).toInt()}%）"

    /** 对侧方案：庙制优先与荐献优先互为对照，供排位差异回看时一键切换。 */
    fun opposite(): WeightScheme = if (this == TEMPLE_FIRST) OFFERING_FIRST else TEMPLE_FIRST
}

/** 非法条目归因：VALID 合法；其余各码对应一类入参越界，码位即 Host 校验次序。 */
enum class InvalidReason(val code: Int, val note: String) {
    VALID(0, "条目可入排序"),
    NEGATIVE_ALCOVE(1, "龛位为负：龛位只增不欠"),
    NAN_OFFERING(2, "祭品量为 NaN：量纲未立"),
    INF_OFFERING(3, "祭品量为无穷大：超出丈量域"),
    NEGATIVE_OFFERING(4, "祭品量为负：荐献不欠量"),
}

/** 待排序条目：id 为庙室标号，alcoveCount 为龛位数，offeringAmount 为祭品量。 */
data class WeightEntry(
    val id: String,
    val alcoveCount: Int,
    val offeringAmount: Double,
)

/**
 * 排序结果行：贡献分解到两段，便于回读总分由哪一段撑起。
 *
 * @property id 庙室标号。
 * @property alcoveCount 龛位原值。
 * @property offeringAmount 祭品量原值。
 * @property normAlcove 龛位段归一值 0–1；批次最大龛位为 0 时回 0，不做除零。
 * @property normOffering 祭品段归一值 0–1；批次最大祭品为 0 时回 0。
 * @property alcoveContribution 龛位段得分 = 方案龛位权 × normAlcove。
 * @property offeringContribution 祭品段得分 = 方案祭品权 × normOffering。
 * @property total 两段得分之和。
 * @property rank 名次（1 起）；无效条目排在末位且名次为 0。
 * @property valid 条目是否合法；非法条目得分全 0，不出 null。
 * @property invalidReason 非法归因；合法条目为 VALID。
 * @property alcoveShare 龛位段占总分比重：总分非零时为龛位贡献 / 总分，总分零回 0。
 * @property offeringShare 祭品段占总分比重，口径同 [alcoveShare]。
 */
data class WeightRow(
    val id: String,
    val alcoveCount: Int,
    val offeringAmount: Double,
    val normAlcove: Double,
    val normOffering: Double,
    val alcoveContribution: Double,
    val offeringContribution: Double,
    val total: Double,
    val rank: Int,
    val valid: Boolean,
    val invalidReason: InvalidReason = InvalidReason.VALID,
    val alcoveShare: Double = 0.0,
    val offeringShare: Double = 0.0,
)

/**
 * 一批排序的收口报告。
 *
 * @property scheme 本次采用的权重方案。
 * @property topK 前列条目，按总分降序、同分按 id 升序，名次稳定可复算。
 * @property all 批次全量行（含无效条目），顺序与 topK 同口径。
 * @property entryCount 入批条目数。
 * @property invalidCount 非法条目数。
 * @param avgTotal 合法条目总分均值；无合法条目回 0。
 * @param maxTotal 合法条目总分最大值；无合法条目回 0。
 * @param meanAlcoveContribution 合法条目龛位段贡献均值，供两段体量对照。
 * @param meanOfferingContribution 合法条目祭品段贡献均值，口径同 [meanAlcoveContribution]。
 * @property schemeLabel 方案可读注记，随报告回读。
 */
data class WeightReport(
    val scheme: WeightScheme,
    val topK: List<WeightRow>,
    val all: List<WeightRow>,
    val entryCount: Int,
    val invalidCount: Int,
    val avgTotal: Double = 0.0,
    val maxTotal: Double = 0.0,
    val meanAlcoveContribution: Double = 0.0,
    val meanOfferingContribution: Double = 0.0,
    val schemeLabel: String = "",
    val rankedValidCount: Int = 0,
    val topId: String = "",
)

/** 事件封闭集合：壳层发动作，排序规则收口在 [OfferingweightHost]。 */
sealed interface WeightEvent {

    /** 按条目批次、取前 K、权重方案排序；非法条目得分归零，不抛异常。 */
    data class Rank(
        val entries: List<WeightEntry>,
        val k: Int,
        val scheme: WeightScheme,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空报告结论（累计统计不清零）。 */
    data object Reset : WeightEvent
}

/** 宿主显式二态：Ready 已出报告；Empty 无有效条目。 */
sealed interface WeightStage {

    data object Ready : WeightStage

    data object Empty : WeightStage
}
