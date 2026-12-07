package io.legado.app.core.host.readingchartarium

/**
 * 典籍厅只读累计统计：事件总数、钳制次数、堆压次数、幂等重复次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改判定规则。
 *
 * @param events 进入状态机的事件总数
 * @param clamped 架列或阅案位被钳制的次数（一次成功路径至多记一次）
 * @param piled 判定堆压的次数
 * @param idempotent 重复提交同一规格的次数
 */
data class ReadingchartariumStats(
    val events: Long = 0L,
    val clamped: Long = 0L,
    val piled: Long = 0L,
    val idempotent: Long = 0L,
) {

    companion object {

        /** 空基线：四项计数全部归零。 */
        val Empty: ReadingchartariumStats = ReadingchartariumStats()
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "clamped" to clamped.toInt(),
        "piled" to piled.toInt(),
        "idempotent" to idempotent.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ReadingchartariumStatsRecorder {

    private var events = 0L
    private var clamped = 0L
    private var piled = 0L
    private var idempotent = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次钳制。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次堆压判定。 */
    fun recordPiled() {
        piled++
    }

    /** 登记一次幂等重复。 */
    fun recordIdempotent() {
        idempotent++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ReadingchartariumStats = ReadingchartariumStats(events, clamped, piled, idempotent)
}
