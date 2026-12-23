package io.legado.app.core.recoreason.explain

/**
 * 挑拣口径标记：标识落位候选的理由支路。纯标签枚举，不散字符串。
 *
 * 为什么兜底支路单列：界面上需要区分「理由来自候选真实因子」与「暂无理由、
 * 通用兜底句占位」，回放统计兜底依赖占比时不能混在实挑理由里。
 */
enum class ExplainMark {

    /** 候选自带理由，按分量挑拣后落位。 */
    PICKED,

    /** 候选无可用理由，已挂通用兜底句占位；回执计入 fallbackCount。 */
    FALLBACK,

    /** 输入为空：无候选可挑，留痕一条空输入说明。 */
    EMPTY_INPUT,
}

/**
 * 单条挑拣留痕。纯 JVM 只读数据。
 *
 * @param candidateId 落位候选 id；空输入支路为占位键 `__empty__`
 * @param mark 落位支路，见 [ExplainMark]
 * @param detail 口径说明（因子序位次 / 兜底原因等），恒非空白
 */
data class ExplainTraceEntry(
    val candidateId: String,
    val mark: ExplainMark,
    val detail: String,
) {
    init {
        require(detail.isNotBlank()) { "ExplainTraceEntry.detail 禁空白" }
    }
}

/**
 * 落位候选：原候选标识 + 分 + 挑定理由清单。纯 JVM 只读数据。
 *
 * @param candidateId 候选 id；与入参 [ExplainCandidate.id] 一一对应
 * @param score 候选推荐分，透传入参，不重算
 * @param reasons 挑定理由；兜底支路含一条通用兜底句
 * @param mark 理由支路，见 [ExplainMark]
 */
data class ExplainedItem(
    val candidateId: String,
    val score: Double,
    val reasons: List<ExplainReason>,
    val mark: ExplainMark,
)

/**
 * 挑拣结果回执。纯 JVM 只读数据。
 *
 * @param items 落位队列；按分数降序、同分按因子序、再同分按 id 升序
 * @param fallbackCount 挂通用兜底句的候选数；与留痕中 FALLBACK 条数一致
 * @param trace 逐候选口径留痕；空输入时含一条 [ExplainMark.EMPTY_INPUT]
 */
data class ExplainResult(
    val items: List<ExplainedItem>,
    val fallbackCount: Int,
    val trace: List<ExplainTraceEntry>,
)
