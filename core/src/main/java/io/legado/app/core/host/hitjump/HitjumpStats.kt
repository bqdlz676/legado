package io.legado.app.core.host.hitjump

/**
 * 命中跳转只读累计统计：事件总数、被拒数、步进次数、回绕次数、直跳次数、到达回执次数。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（空清单步进、越界直跳）
 * @param stepped Next / Prev 被接受的步进次数
 * @param wrapped 步进发生头尾回绕的次数
 * @param jumped JumpTo 被接受的直跳次数
 * @param arrived Arrived 回执次数
 */
data class HitjumpStats(
    val events: Long,
    val rejected: Long,
    val stepped: Long,
    val wrapped: Long,
    val jumped: Long,
    val arrived: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: HitjumpStats = HitjumpStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "stepped" to stepped.toInt(),
        "wrapped" to wrapped.toInt(),
        "jumped" to jumped.toInt(),
        "arrived" to arrived.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class HitjumpStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var stepped = 0L
    private var wrapped = 0L
    private var jumped = 0L
    private var arrived = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次被接受的步进。 */
    fun recordStepped() {
        stepped++
    }

    /** 登记一次回绕。 */
    fun recordWrapped() {
        wrapped++
    }

    /** 登记一次被接受的直跳。 */
    fun recordJumped() {
        jumped++
    }

    /** 登记一次到达回执。 */
    fun recordArrived() {
        arrived++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): HitjumpStats =
        HitjumpStats(events, rejected, stepped, wrapped, jumped, arrived)
}
