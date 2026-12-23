package io.legado.app.core.host.tourstep

/**
 * 步骤推进只读累计统计：事件总数、被拒数、非法数、钳制数、走完次数、回退次数、跳过次数。
 *
 * 为什么独立于推进口径：统计只做累计上报，不参与序号计算；两个口径分开，
 * 避免「为了统计好看」反过来改推进规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（未开始即操作、末步再前进、首步再回退）
 * @param invalid 非法输入（总步数非正）的事件数
 * @param clamped 总步数被钳到上界的次数
 * @param completed 正常走到末步给出完成标记的次数
 * @param backed 发生回退的次数
 * @param skipped 跳过整段引导的次数
 */
data class TourstepStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val clamped: Long,
    val completed: Long,
    val backed: Long,
    val skipped: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: TourstepStats = TourstepStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "invalid" to invalid.toInt(),
        "clamped" to clamped.toInt(),
        "completed" to completed.toInt(),
        "backed" to backed.toInt(),
        "skipped" to skipped.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class TourstepStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var completed = 0L
    private var backed = 0L
    private var skipped = 0L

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

    /** 登记一次总步数钳位。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次正常走完。 */
    fun recordCompleted() {
        completed++
    }

    /** 登记一次回退。 */
    fun recordBacked() {
        backed++
    }

    /** 登记一次跳过。 */
    fun recordSkipped() {
        skipped++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TourstepStats = TourstepStats(events, rejected, invalid, clamped, completed, backed, skipped)
}
