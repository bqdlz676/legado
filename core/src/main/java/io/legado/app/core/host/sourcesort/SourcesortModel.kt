package io.legado.app.core.host.sourcesort

/**
 * 书源排序模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明全部类型）。
 *
 * 三因子：可用性 available（0..100 整数）、响应耗时 latencyMs（毫秒，<0 视为缺失）、
 * 启用状态 enabled。加权总分由 [SortWeights] 收口，视觉层只取名次与因子贡献。
 */

/**
 * 待排序书源记录。
 *
 * @property id 书源唯一标识；空白串记为非法条目，剔除并计入 invalid。
 * @property available 可用性 0..100；越界钳到 [0,100] 并计入 clamped。
 * @property latencyMs 最近一次响应耗时；负数表示耗时缺失，排末尾并计入 missing。
 * @property enabled 是否启用；停用条目启用因子记 0 分。
 */
data class SortableSource(
    val id: String,
    val available: Int,
    val latencyMs: Long,
    val enabled: Boolean,
)

/**
 * 三因子权重（整数，合计即为归一化分母）。
 *
 * @property availability 可用性权重
 * @property latency 耗时权重
 * @property enabled 启用状态权重
 */
data class SortWeights(
    val availability: Int,
    val latency: Int,
    val enabled: Int,
) {

    /** 权重合计；为 0 时总分记 0，不做除零。 */
    val total: Int get() = availability + latency + enabled

    companion object {

        /** 默认权重：可用性 50 / 耗时 30 / 启用 20。 */
        val Default: SortWeights = SortWeights(50, 30, 20)
    }
}

/**
 * 单个书源的因子贡献明细（各项均为 0..100 整数分）。
 *
 * @property availabilityScore 可用性因子得分
 * @property latencyScore 耗时因子得分，耗时越低分越高；缺失记 0
 * @property enabledScore 启用因子得分，启用 100 / 停用 0
 * @property total 加权总分 0..100
 */
data class FactorBreakdown(
    val availabilityScore: Int,
    val latencyScore: Int,
    val enabledScore: Int,
    val total: Int,
)

/**
 * 排序结果条目：1 起始名次 + 因子贡献。
 *
 * @property rank 名次，从 1 开始
 * @property id 书源标识
 * @property breakdown 三因子贡献明细
 */
data class RankedSource(
    val rank: Int,
    val id: String,
    val breakdown: FactorBreakdown,
)

/** 排序结果显式四态：Ready / Degraded / Empty / Failed。 */
sealed interface SortHostState {

    /** 数据齐备且条目全部合法。 */
    data class Ready(
        val ordered: List<RankedSource>,
        val missing: Int,
        val clamped: Int,
        val invalid: Int,
    ) : SortHostState

    /** 存在缺失 / 越界 / 非法条目；可排序部分照常给出名次。 */
    data class Degraded(
        val ordered: List<RankedSource>,
        val missing: Int,
        val clamped: Int,
        val invalid: Int,
    ) : SortHostState

    /** 过滤后无有效书源，数据链路正常。 */
    data class Empty(
        val ordered: List<RankedSource>,
        val missing: Int,
        val clamped: Int,
        val invalid: Int,
    ) : SortHostState

    /** 数据缺失：携带可读原因，终端态驳回后续事件。 */
    data class Failed(
        val reason: String,
    ) : SortHostState
}

/** 回执标记：OK 全合规；CLAMPED 有越界钳制；INVALID 终端态驳回或条目非法。 */
enum class SortMark {

    OK,
    CLAMPED,
    INVALID,
}

/** 排序状态机输入事件封闭集合。 */
sealed interface SortEvent {

    /** 数据就绪：替换内部全量书源列表。 */
    data class DataReady(
        val sources: List<SortableSource>,
    ) : SortEvent

    /** 数据缺失：进入 Failed 态。 */
    data class DataMissing(
        val reason: String,
    ) : SortEvent

    /** 调整三因子权重；权重单项为负按 0 计。 */
    data class SetWeights(
        val weights: SortWeights,
    ) : SortEvent

    /** 复位：权重回默认，列表清空。 */
    data object Reset : SortEvent
}
