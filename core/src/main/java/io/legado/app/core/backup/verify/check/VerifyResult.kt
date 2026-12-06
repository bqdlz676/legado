package io.legado.app.core.backup.verify.check

/**
 * 整批校验结论四态。
 */
enum class BatchState {
    /** 清单为空：没有可校验条目。 */
    EMPTY,

    /** 全部条目通过。 */
    ALL_PASS,

    /** 全部条目不通过。 */
    ALL_FAIL,

    /** 有通过也有不通过。 */
    PARTIAL_FAIL,
}

/**
 * 整批校验结果：结论 + 失败项列表。
 *
 * @param items 逐条结果；顺序保留校验执行顺序，统计方法内部归组。
 */
data class VerifyResult(val items: List<VerifyItem>) {

    /** 整批结论；空清单落 [BatchState.EMPTY]。 */
    fun state(): BatchState {
        if (items.isEmpty()) return BatchState.EMPTY
        val okCount = items.count { it.isOk() }
        return when {
            okCount == items.size -> BatchState.ALL_PASS
            okCount == 0 -> BatchState.ALL_FAIL
            else -> BatchState.PARTIAL_FAIL
        }
    }

    /** 不通过条目（MISMATCH / MISSING / UNCHECKED 全部计入失败）。 */
    fun failures(): List<VerifyItem> = items.filterNot { it.isOk() }

    /** 通过条数。 */
    fun passedCount(): Int = items.count { it.isOk() }

    /** 不通过条数。 */
    fun failedCount(): Int = items.size - passedCount()

    companion object {
        /** 空清单结果常量。 */
        val EMPTY: VerifyResult = VerifyResult(emptyList())
    }
}
