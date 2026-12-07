package io.legado.app.core.host.jumpmark

/**
 * 书签只读累计统计：生成次数、钳位次数、非法次数、最近一次时间戳。
 *
 * 为什么独立于判定：统计只做累计上报，不参与书签规则；两个口径分开，
 * 避免「为了统计好看」反过来改生成判定。
 *
 * @property generated 生成书签次数。
 * @property clamped 百分比越界被钳位的次数。
 * @property invalid 章节号被判定非法的次数。
 * @property lastStamp 最近一次生成注入的时间戳；从未生成时为 0。
 */
data class JumpmarkStats(
    val generated: Long,
    val clamped: Long,
    val invalid: Long,
    val lastStamp: Long,
) {

    companion object {

        /** 空基线：计数全部归零，时间戳为 0。 */
        val Empty: JumpmarkStats = JumpmarkStats(0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "generated" to generated,
        "clamped" to clamped,
        "invalid" to invalid,
        "lastStamp" to lastStamp,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class JumpmarkStatsRecorder {

    private var generated = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var lastStamp = 0L

    /** 登记一次生成。 */
    fun recordGenerated(nowMs: Long) {
        generated++
        lastStamp = nowMs
    }

    /** 登记一次百分比钳位。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次非法章节号。 */
    fun recordInvalid() {
        invalid++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): JumpmarkStats = JumpmarkStats(
        generated,
        clamped,
        invalid,
        lastStamp,
    )
}
