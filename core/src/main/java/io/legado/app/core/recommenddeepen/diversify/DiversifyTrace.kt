package io.legado.app.core.recommenddeepen.diversify

/**
 * 重排留痕原因枚举：记录每个候选落位时走的支路。纯标签枚举，不散字符串。
 *
 * 为什么留痕要细到单个候选：多样性问题回放时需要回答「这条为什么被往后放 /
 * 为什么最后放宽了」，只记汇总数无法回源到具体候选。
 */
enum class DiversifyReason {

    /** 严格档下按分数降序正常落位，未撞连续上限。 */
    KEPT,

    /** 撞同类连续上限，本轮让位；后续轮次或放宽档再落位。 */
    DEFERRED_CAP,

    /** 严格档选不满，放宽连续上限后落位；回执 [DiversifyResult.relaxed] 为真。 */
    RELAXED_PICK,

    /** 输入为空：无候选可排，留痕一条空输入说明。 */
    EMPTY_INPUT,
}

/**
 * 单条重排留痕。纯 JVM 只读数据。
 *
 * @param id 落位候选 id；空输入支路为占位键 `__empty__`
 * @param reason 落位支路，见 [DiversifyReason]
 * @param detail 口径说明（撞上限分类 / 放宽档位等），恒非空白
 */
data class DiversifyTraceEntry(
    val id: String,
    val reason: DiversifyReason,
    val detail: String,
) {
    init {
        require(detail.isNotBlank()) { "DiversifyTraceEntry.detail 禁空白" }
    }
}
