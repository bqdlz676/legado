package io.legado.app.core.host.tourmask

/**
 * 遮罩挖孔只读累计统计：事件总数、被拒数、非法数、钳制数、非空遮罩带数、出圆角次数。
 *
 * 为什么独立于分带口径：统计只做累计上报，不参与几何裁剪；两个口径分开，
 * 避免「为了统计好看」反过来改遮罩规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数
 * @param invalid 非法输入（负坐标 / 负尺寸 / 屏尺寸非正）的事件数
 * @param clamped 目标被屏边界钳位的帧数
 * @param bands 当前帧非空遮罩带数（0–4）
 * @param rounded 挖孔带圆角（半径大于 0）的帧数
 */
data class TourmaskStats(
    val events: Long,
    val rejected: Long,
    val invalid: Long,
    val clamped: Long,
    val bands: Long,
    val rounded: Long,
) {

    companion object {

        /** 空基线：六项计数全部归零。 */
        val Empty: TourmaskStats = TourmaskStats(0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "invalid" to invalid.toInt(),
        "clamped" to clamped.toInt(),
        "bands" to bands.toInt(),
        "rounded" to rounded.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class TourmaskStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var invalid = 0L
    private var clamped = 0L
    private var bands = 0L
    private var rounded = 0L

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

    /** 登记一次目标钳位。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次非空遮罩带数（按帧覆盖）。 */
    fun recordBands(count: Int) {
        bands = count.toLong()
    }

    /** 登记一次挖孔带圆角。 */
    fun recordRounded() {
        rounded++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TourmaskStats = TourmaskStats(events, rejected, invalid, clamped, bands, rounded)
}
