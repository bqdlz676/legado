package io.legado.app.core.host.jumplist

/**
 * 历史栈只读累计统计：入栈次数、后退次数、前进次数、淘汰次数、非法次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与栈序规则；两个口径分开，
 * 避免「为了统计好看」反过来改淘汰判定。
 *
 * @property pushed 新跳转入栈次数。
 * @property back 后退步数。
 * @property forward 前进步数。
 * @property evicted 容量淘汰的旧条目数。
 * @property invalid 非法条目被拒收的次数。
 */
data class JumplistStats(
    val pushed: Long,
    val back: Long,
    val forward: Long,
    val evicted: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: JumplistStats = JumplistStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "pushed" to pushed,
        "back" to back,
        "forward" to forward,
        "evicted" to evicted,
        "invalid" to invalid,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class JumplistStatsRecorder {

    private var pushed = 0L
    private var back = 0L
    private var forward = 0L
    private var evicted = 0L
    private var invalid = 0L

    /** 登记一次入栈。 */
    fun recordPushed() {
        pushed++
    }

    /** 登记一次后退。 */
    fun recordBack() {
        back++
    }

    /** 登记一次前进。 */
    fun recordForward() {
        forward++
    }

    /** 登记一次淘汰。 */
    fun recordEvicted() {
        evicted++
    }

    /** 登记一次非法条目。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): JumplistStats = JumplistStats(
        pushed,
        back,
        forward,
        evicted,
        invalid,
    )
}
