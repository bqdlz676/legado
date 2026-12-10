package io.legado.app.core.host.numborder

/**
 * 排序边界只读累计统计：落册次数、同键次序保持次数、倒挂重排次数、非法次数、最近时间戳。
 *
 * 为什么独立于判定：统计只做累计上报，不参与比较与插入位置计算；两个口径分开，
 * 避免「为了统计好看」反过来改排序判定。
 *
 * @property placed 落册次数。
 * @property tie 同键且次序保持的次数。
 * @property reorder 同键倒挂需重排的次数。
 * @property invalid 入参非法被拒收的次数。
 * @property lastStamp 最近一次落册注入的时间戳；从未落册时为 0。
 */
data class NumborderStats(
    val placed: Long,
    val tie: Long,
    val reorder: Long,
    val invalid: Long,
    val lastStamp: Long,
) {

    companion object {

        /** 空基线：计数全部归零，时间戳为 0。 */
        val Empty: NumborderStats = NumborderStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。计数为 Int，时间戳为 Long。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "placed" to placed.toInt(),
        "tie" to tie.toInt(),
        "reorder" to reorder.toInt(),
        "invalid" to invalid.toInt(),
        "lastStamp" to lastStamp,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class NumborderStatsRecorder {

    private var placed = 0L
    private var tie = 0L
    private var reorder = 0L
    private var invalid = 0L
    private var lastStamp = 0L

    /** 登记一次落册。 */
    fun recordPlace(nowMs: Long) {
        placed++
        lastStamp = nowMs
    }

    /** 登记一次同键次序保持。 */
    fun recordTie() {
        tie++
    }

    /** 登记一次倒挂重排。 */
    fun recordReorder() {
        reorder++
    }

    /** 登记一次入参非法。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): NumborderStats = NumborderStats(
        placed,
        tie,
        reorder,
        invalid,
        lastStamp,
    )
}
