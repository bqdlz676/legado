package io.legado.app.core.host.regexdebug

/**
 * 上下文映射只读累计统计：映射次数、被边界截断次数、非法区间次数、空样本次数。
 *
 * @property inspects 进入映射的次数。
 * @property clipped 任一侧窗口被文本边界截断的次数。
 * @property invalid 区间被判定非法的次数。
 * @property empty 样本为空的次数。
 */
data class RegexdebugStats(
    val inspects: Long,
    val clipped: Long,
    val invalid: Long,
    val empty: Long,
) {

    companion object {

        /** 空基线：四项计数全部归零。 */
        val Empty: RegexdebugStats = RegexdebugStats(0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "inspects" to inspects.toInt(),
        "clipped" to clipped.toInt(),
        "invalid" to invalid.toInt(),
        "empty" to empty.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class RegexdebugStatsRecorder {

    private var inspects = 0L
    private var clipped = 0L
    private var invalid = 0L
    private var empty = 0L

    /** 登记一次映射进入。 */
    fun recordInspect() {
        inspects++
    }

    /** 登记一次窗口截断。 */
    fun recordClipped() {
        clipped++
    }

    /** 登记一次非法区间。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次空样本。 */
    fun recordEmpty() {
        empty++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): RegexdebugStats = RegexdebugStats(inspects, clipped, invalid, empty)
}
