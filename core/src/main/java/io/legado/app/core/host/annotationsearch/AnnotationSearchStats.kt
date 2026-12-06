package io.legado.app.core.host.annotationsearch

/**
 * 批注检索状态机只读累计统计：事件总数、被拒数、非法数、钳制数、归一化数、重排数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改判定规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数
 * @param invalid 非法输入的事件数
 * @param clamped 字段被钳制的次数（本包恒为 0，预留同口径字段）
 * @param normalized 关键词归一化后为空、退化为全量回显的次数
 * @param ordered 命中结果按 TEXT 优先重排的次数
 */
data class AnnotationSearchStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val clamped: Long,
    val normalized: Long,
    val ordered: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: AnnotationSearchStats = AnnotationSearchStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "invalid" to invalid.toInt(),
        "clamped" to clamped.toInt(),
        "normalized" to normalized.toInt(),
        "ordered" to ordered.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class AnnotationSearchStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var normalized = 0L
    private var ordered = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次字段钳制（本包预留，当前不调用）。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次关键词归一化为空。 */
    fun recordNormalized() {
        normalized++
    }

    /** 登记一次命中结果按 TEXT 优先重排。 */
    fun recordOrdered() {
        ordered++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): AnnotationSearchStats = AnnotationSearchStats(
        events,
        rejected,
        invalid,
        clamped,
        normalized,
        ordered,
    )
}
