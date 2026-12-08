package io.legado.app.core.metaclean.dedupe

import io.legado.app.core.metaclean.field.MetaField

/**
 * 同组冲突字段的合并策略。
 * PREFER_LONGER: 取值更长者；PREFER_NEWER: 取后到达者；PREFER_SOURCE: 取带来源标识者。
 */
enum class MergePolicy {
    PREFER_LONGER,
    PREFER_NEWER,
    PREFER_SOURCE
}

/**
 * 从候选中按策略挑一条。
 * 空表属于调用方编程错误，明确抛 IllegalArgumentException，不静默返回 null。
 * nowMs 为时间入参占位：当前 MetaField 未携带时间戳，后续扩展带时间字段时直接在此比较。
 */
object MetaMergePolicy {

    fun pick(candidates: List<MetaField>, policy: MergePolicy, nowMs: Long): MetaField {
        if (candidates.isEmpty()) {
            throw IllegalArgumentException("candidates must not be empty")
        }
        return when (policy) {
            // 更长的通常信息更完整；并列时保留列表先出现者，结果稳定可复现。
            MergePolicy.PREFER_LONGER -> candidates.maxByOrNull { it.rawValue.length } ?: candidates.first()
            // 输入序即到达序，后者视为更新；nowMs 入参保留给后续带时间戳的字段使用。
            MergePolicy.PREFER_NEWER -> candidates.last()
            // 有来源标识的字段可信度更高；全部无来源时退回先出现者。
            MergePolicy.PREFER_SOURCE -> candidates.firstOrNull { it.origin.isNotEmpty() } ?: candidates.first()
        }
    }
}
