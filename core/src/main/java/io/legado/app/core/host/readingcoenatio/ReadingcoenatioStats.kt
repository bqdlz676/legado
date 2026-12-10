package io.legado.app.core.host.readingcoenatio

/**
 * 共读厅只读累计统计：事件总数、钳制次数、抢读次数、幂等重复次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改判定规则。
 *
 * @param events 进入状态机的事件总数
 * @param clamped 席数或节拍被钳制的次数（一次成功路径至多记一次）
 * @param jostling 节拍事件判定抢读的次数；席数事件只回读标记不重复累计
 * @param idempotent 重复提交同一配置的次数
 */
data class ReadingcoenatioStats(
    val events: Long = 0L,
    val clamped: Long = 0L,
    val jostling: Long = 0L,
    val idempotent: Long = 0L,
) {

    companion object {

        /** 空基线：四项计数全部归零。 */
        val Empty: ReadingcoenatioStats = ReadingcoenatioStats()
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "clamped" to clamped.toInt(),
        "jostling" to jostling.toInt(),
        "idempotent" to idempotent.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ReadingcoenatioStatsRecorder {

    private var events = 0L
    private var clamped = 0L
    private var jostling = 0L
    private var idempotent = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次钳制。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次抢读判定。 */
    fun recordJostling() {
        jostling++
    }

    /** 登记一次幂等重复。 */
    fun recordIdempotent() {
        idempotent++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ReadingcoenatioStats = ReadingcoenatioStats(events, clamped, jostling, idempotent)
}
