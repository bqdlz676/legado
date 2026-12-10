package io.legado.app.core.host.dryrack

/**
 * 双权重批次排序模型（纯 JVM 注记，不读系统钟、不做 IO、不碰平台类型）。
 *
 * 工艺口径：按成品率与耗糖双权重给果脯批次排序，输出 TopK 与逐条贡献分解。
 * 本包只做晾晒架上的批次优先级注记，绕开制糖四包与饼饵四包，不反向引用其状态。
 */

/** 权重方案：BALANCED 均衡（出成、耗糖各半）；YIELD_FIRST 出成优先（出成权重更高）。 */
enum class RankScheme(
    val weightYield: Double,
    val weightSugar: Double,
) {
    /** 均衡方案：成品率 0.5，耗糖 0.5。 */
    BALANCED(weightYield = 0.50, weightSugar = 0.50),

    /** 出成优先方案：成品率 0.7，耗糖 0.3，优先保住出成率。 */
    YIELD_FIRST(weightYield = 0.70, weightSugar = 0.30),
    ;

    /** 方案中文注记，供壳层随排序结论直接展示。 */
    val label: String
        get() = when (this) {
            BALANCED -> "均衡方案"
            YIELD_FIRST -> "出成优先"
        }
}

/** 排序归因：RANKED 排序完成；EMPTY 批次为空；INVALID 全批非法；SCHEME_UNKNOWN 方案缺失（防御）。 */
enum class RankReason {
    RANKED,
    EMPTY,
    INVALID,
    SCHEME_UNKNOWN,
}

/**
 * 待排批次记录。
 *
 * @property batchId 批次标识（非空串，非法记录由 Host 剔除并计数）。
 * @property yieldRate 成品率（0..1，越高越好）。
 * @property sugarCost 耗糖量（克，越低越好）。
 */
data class BatchRecord(
    val batchId: String,
    val yieldRate: Double,
    val sugarCost: Double,
)

/**
 * 单条排序结果（含贡献分解，字段全部非空）。
 *
 * @property batchId 批次标识。
 * @property rank 名次（1 起）。
 * @property score 综合得分（0..1 归一化加权和）。
 * @property yieldContrib 成品段贡献 = 权重 × 归一化成品率。
 * @property sugarContrib 耗糖段贡献 = 权重 × 归一化耗糖优劣。
 * @property yieldShare 成品段占比 = 成品段贡献 / 总分。
 * @property sugarShare 耗糖段占比 = 耗糖段贡献 / 总分。
 */
data class RankEntry(
    val batchId: String,
    val rank: Int,
    val score: Double,
    val yieldContrib: Double,
    val sugarContrib: Double,
    val yieldShare: Double,
    val sugarShare: Double,
)

/**
 * 排序结论（字段全部非空；空批或全非法也返回确定对象，禁 null 逃逸）。
 *
 * @property reason 排序归因。
 * @property messageKey 文案键。
 * @property scheme 使用的权重方案。
 * @property k 申请取前 K；≤0 视为不取 TopK。
 * @property totalBatches 入参批次总数。
 * @property rankedCount 实际参与排序的合法批次数。
 * @property entries 全量排序结果。
 * @property topK 前 K 条结果。
 * @property resolved 是否产出可用排序。
 * @property avgScore 全量合法批次的平均得分；无批次为 0。
 * @property bestBatchId 头名批次标识；无批次为空串。
 * @property worstBatchId 末位批次标识；无批次为空串。
 * @property schemeLabel 方案中文注记，供壳层直接展示。
 */
data class RankResolution(
    val reason: RankReason,
    val messageKey: String,
    val scheme: RankScheme,
    val k: Int,
    val totalBatches: Int,
    val rankedCount: Int,
    val entries: List<RankEntry>,
    val topK: List<RankEntry>,
    val resolved: Boolean,
    val avgScore: Double,
    val bestBatchId: String,
    val worstBatchId: String,
    val schemeLabel: String,
)

/** 事件封闭集合：壳层发动作，排序规则收口在 [DryRackHost]。 */
sealed interface RankEvent {

    /** 按方案对批次排序；空批返确定空结论，非法记录剔除并计数。 */
    data class Rank(
        val records: List<BatchRecord>,
        val k: Int,
        val scheme: RankScheme,
        val nowMs: Long,
    ) : RankEvent

    /** 复位：清空排序结论（累计统计不清零）。 */
    data object Reset : RankEvent
}

/** 收口标记：RANKED 正常；EMPTY 空批；INVALID 全批非法。 */
enum class RankMark {
    RANKED,
    EMPTY,
    INVALID,
}
