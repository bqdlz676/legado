package io.legado.app.core.bookidentity.merge

/**
 * 合并方案：keepIndex 为保留项，dropIndexes 为并入项，reason 记录归组依据便于审计。
 */
data class MergePlan(
    val keepIndex: Int,
    val dropIndexes: List<Int>,
    val reason: String
)
