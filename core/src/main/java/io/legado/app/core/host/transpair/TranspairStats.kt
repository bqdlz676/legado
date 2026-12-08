package io.legado.app.core.host.transpair

/**
 * 句对对齐只读累计统计：对齐次数、就绪次数、降级次数、配对句数、两侧不等次数、
 * 空对齐次数、非法次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与切句与配对判定；两个口径分开，
 * 避免「为了统计好看」反过来改对齐规则。
 *
 * @property aligns 发起的对齐次数（复位不计）。
 * @property ready 两侧句数一致且非空的次数。
 * @property degraded 两侧句数不等的次数。
 * @property paired 累计成功配对的句数。
 * @property unequal 两侧句数不等的对齐次数。
 * @property empty 两侧均无句子的次数。
 * @property invalid 输入被判定非法的次数。
 */
data class TranspairStats(
    val aligns: Long,
    val ready: Long,
    val degraded: Long,
    val paired: Long,
    val unequal: Long,
    val empty: Long,
    val invalid: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: TranspairStats = TranspairStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "aligns" to aligns,
        "ready" to ready,
        "degraded" to degraded,
        "paired" to paired,
        "unequal" to unequal,
        "empty" to empty,
        "invalid" to invalid,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class TranspairStatsRecorder {

    private var aligns = 0L
    private var ready = 0L
    private var degraded = 0L
    private var paired = 0L
    private var unequal = 0L
    private var empty = 0L
    private var invalid = 0L

    /** 登记一次对齐请求。 */
    fun recordAlign() {
        aligns++
    }

    /** 登记一次就绪对齐。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次降级对齐。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一个成功配对的句子。 */
    fun recordPaired() {
        paired++
    }

    /** 登记一次两侧句数不等。 */
    fun recordUnequal() {
        unequal++
    }

    /** 登记一次空对齐。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TranspairStats = TranspairStats(
        aligns,
        ready,
        degraded,
        paired,
        unequal,
        empty,
        invalid,
    )
}
