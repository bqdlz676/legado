package io.legado.app.core.recommenddeepen.coldstart

/**
 * 冷启动留痕原因枚举：记录每个候选进兜底队列时的口径支路。纯标签枚举。
 *
 * 为什么把中性支路单列：热度 / 时间缺失是常态，回放时需要统计兜底依赖中性分的
 * 占比，混在混合分支里无法拆分。
 */
enum class ColdReason {

    /** 热度与新鲜度均按实算混合落位。 */
    BLENDED,

    /** 热度缺失，评分落中性分后混合。 */
    HEAT_NEUTRAL,

    /** 时间戳缺失或不可信，新鲜度落中性分后混合。 */
    FRESH_NEUTRAL,

    /** 同 id 重复候选被去重丢弃，保留首条。 */
    DEDUPED,

    /** 输入为空：无候选可兜底，留痕一条空输入说明。 */
    EMPTY_INPUT,
}

/**
 * 单条冷启动留痕。纯 JVM 只读数据。
 *
 * @param id 候选 id；空输入支路为占位键 `__empty__`
 * @param reason 口径支路，见 [ColdReason]
 * @param detail 说明文字，恒非空白
 */
data class ColdTraceEntry(
    val id: String,
    val reason: ColdReason,
    val detail: String,
) {
    init {
        require(detail.isNotBlank()) { "ColdTraceEntry.detail 禁空白" }
    }
}

/**
 * 落位候选：原候选 + 混合分。纯 JVM 只读数据。
 *
 * @param item 原候选画像
 * @param score 混合分，恒落 [0,1]
 */
data class ColdScored(
    val item: ColdItem,
    val score: Double,
) {
    init {
        require(score in 0.0..1.0) { "ColdScored.score 越界: $score" }
    }
}
