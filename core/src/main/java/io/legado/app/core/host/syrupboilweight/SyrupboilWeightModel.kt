package io.legado.app.core.host.syrupboilweight

/**
 * 双权重排序模型：按出糖率与耗柴两套权重给熬煮批次排序。
 *
 * 为什么拆批次记录与排序结果两层：原始称量（出糖、耗柴）不改写，
 * 排序后的得分与贡献分解另存一层，便于同一批料切换权重方案重排。
 * 适用条件：只承载数据，归一化与打分在 Host 内完成。
 */

/** 权重方案：两套可切换，对应不同糖坊取舍。 */
enum class SyrupboilScheme(
    val label: String,
    val yieldWeight: Double,
    val firewoodWeight: Double
) {
    /** 均衡：出糖与省柴各占一半，日常排产用。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 出糖优先：出糖占八成、耗柴占两成，抢糖率时用。 */
    YIELD_FIRST("出糖优先", 0.8, 0.2);

    companion object {
        /** 按名取方案；查不到回退均衡，保证调用方永不拿空值。 */
        fun byName(name: String?): SyrupboilScheme =
            SyrupboilScheme.values().firstOrNull { it.label == name || it.name == name } ?: BALANCED
    }
}

/** 原始批次：一炉糖的出糖率与耗柴量。 */
data class SyrupboilWeightBatch(
    val batchId: String,
    val sugarYield: Double,
    val firewoodCost: Double
)

/** 排序结果：得分 + 两段贡献分解。 */
data class SyrupboilWeightRank(
    val batch: SyrupboilWeightBatch,
    val score: Double,
    val yieldShare: Double,
    val firewoodShare: Double,
    val scheme: SyrupboilScheme,
    val decomposed: Boolean
)

/** 排序总结果：全量名次 + TopK + 被剔除批次。 */
data class SyrupboilWeightResult(
    val ranks: List<SyrupboilWeightRank>,
    val topK: List<SyrupboilWeightRank>,
    val droppedIds: List<String>,
    val scheme: SyrupboilScheme
) {
    companion object {
        /** 空结果兜底：三张表均空，返回对象永不 null。 */
        fun empty(scheme: SyrupboilScheme): SyrupboilWeightResult =
            SyrupboilWeightResult(emptyList(), emptyList(), emptyList(), scheme)
    }
}
