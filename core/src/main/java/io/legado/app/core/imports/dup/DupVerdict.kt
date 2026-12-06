package io.legado.app.core.imports.dup

/**
 * 判重三态。
 * 为什么三态而不是两态：同名异书与同书异版之间存在灰区，疑似态留给人工复核，避免误合并。
 */
enum class DupState {
    /** 重复：三元组（或降级指纹）全部命中，可合并。 */
    DUPLICATE,

    /** 疑似：部分字段相符，需人工复核。 */
    SUSPECT,

    /** 新增：视为不同书。 */
    NEW,
}

/**
 * 判重结论：state 为三态之一；score 为综合相似度（0~1）；
 * basis 给人话依据（走了三元组还是降级路径）；notes 记录命中/缺失的字段痕。
 */
data class Verdict(
    val state: DupState,
    val score: Double,
    val basis: String,
    val notes: List<String>,
)
