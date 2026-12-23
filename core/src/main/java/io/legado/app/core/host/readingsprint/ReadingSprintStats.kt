package io.legado.app.core.host.readingsprint

/**
 * 阅读冲刺状态机只读累计统计：事件总数、被拒数、忽略数、钳制数、阶段推进数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改判定规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（非正计时 / 阶段不符的 SkipBreak / 重复 Start）
 * @param noop 被忽略的事件数（IDLE / DONE 态的 Tick）
 * @param clamped 目标字段被钳制的次数
 * @param advanced 阶段推进次数（FOCUS→BREAK、BREAK→FOCUS、末轮→DONE）
 */
data class ReadingSprintStats(
    val events: Long,
    val rejected: Long,
    val noop: Long,
    val clamped: Long,
    val advanced: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: ReadingSprintStats = ReadingSprintStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "noop" to noop.toInt(),
        "clamped" to clamped.toInt(),
        "advanced" to advanced.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class ReadingSprintStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var noop = 0L
    private var clamped = 0L
    private var advanced = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次被忽略的事件。 */
    fun recordNoop() {
        noop++
    }

    /** 登记一次目标字段钳制。 */
    fun recordClamped() {
        clamped++
    }

    /** 累计一批阶段推进。 */
    fun addAdvanced(count: Long) {
        advanced += count
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ReadingSprintStats =
        ReadingSprintStats(events, rejected, noop, clamped, advanced)
}
