package io.legado.app.core.paginate.pager

/**
 * 翻页状态机契约（sealed）：正常态给出新页号与是否落在首 / 末端点；三类边界态带非空
 * [reason]，当前页越界、总页为空、跳转目标非法均显式分流，不造越界页号。
 *
 * 为什么归 core：翻页迁移是给定总页数与当前页后的确定性状态转移；不读系统钟、不触 IO、
 * 不持视图状态，时间戳由 [atMs] 入参传入。
 */
sealed class PagerResult {

    /**
     * 迁移成功：[page] 为新页号（0 起始），[atFirst]/[atLast] 标记是否落在首 / 末页，
     * [totalPages] 为总页数，[atMs] 为上层传入的操作时刻。
     */
    data class Moved(
        val page: Int,
        val atFirst: Boolean,
        val atLast: Boolean,
        val totalPages: Int,
        val atMs: Long,
    ) : PagerResult()

    /** 当前页越界：页号小于 0 或不小于总页数，[reason] 带当前页号与总页数口径。 */
    data class OutOfRange(val reason: String) : PagerResult()

    /** 总页为空：总页数非正，回环开启也无页可绕，[reason] 带传入总页数。 */
    data class EmptyTotal(val reason: String) : PagerResult()

    /** 跳转目标非法：目标页号小于 0 或不小于总页数，[reason] 带目标页号与总页数口径。 */
    data class JumpInvalid(val reason: String) : PagerResult()
}
