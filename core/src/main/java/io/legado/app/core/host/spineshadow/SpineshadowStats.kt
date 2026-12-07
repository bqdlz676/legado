package io.legado.app.core.host.spineshadow

/**
 * 投影只读累计统计：事件总数、非法数、截断次数、完成投影次数、落位影子数。
 *
 * 为什么独立于投影口径：统计只做累计上报，不参与偏移与长度计算；两个口径分开，
 * 避免「为了统计好看」反过来改投影规则。
 *
 * @param events 进入宿主的事件总数
 * @param invalid 非法输入（矩形宽高非正、屏界非正）的事件数
 * @param clipped 投影被屏界截断的次数
 * @param casts 成功完成投影的次数
 * @param shadowsCast 累计落位的影子条数
 */
data class SpineshadowStats(
    val events: Long,
    val invalid: Long,
    val clipped: Long,
    val casts: Long,
    val shadowsCast: Long,
) {

    companion object {

        /** 空基线：五项计数全部归零。 */
        val Empty: SpineshadowStats = SpineshadowStats(0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，呈现层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "invalid" to invalid.toInt(),
        "clipped" to clipped.toInt(),
        "casts" to casts.toInt(),
        "shadowsCast" to shadowsCast.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SpineshadowStatsRecorder {

    private var events = 0L
    private var invalid = 0L
    private var clipped = 0L
    private var casts = 0L
    private var shadowsCast = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次非法输入。 */
    fun recordInvalid() {
        invalid++
    }

    /** 登记一次投影截断。 */
    fun recordClipped() {
        clipped++
    }

    /** 登记一次成功投影。 */
    fun recordCast(wasClipped: Boolean) {
        casts++
        shadowsCast++
        if (wasClipped) {
            recordClipped()
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SpineshadowStats = SpineshadowStats(events, invalid, clipped, casts, shadowsCast)
}
