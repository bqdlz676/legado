package io.legado.app.core.host.maproute

/**
 * 地图路线状态机只读累计统计：事件总数、被拒数、越界坐标数、重复 id 数、
 * 缩放钳制数、游标忽略数、不足两点成线次数。
 *
 * 为什么独立于判定：统计只做累计上报，不参与状态迁移；两个口径分开，
 * 避免「为了统计好看」反过来改判定规则。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（非有限缩放值）
 * @param dropped 坐标越界被丢弃的航点数
 * @param deduped 同 id 重复被去重的航点数
 * @param clamped 缩放级别被钳制的次数
 * @param noop 游标已在末尾、前进被忽略的次数
 * @param tooFew 有效航点不足两点、无法成线的次数
 */
data class MapRouteStats(
    val events: Long,
    val rejected: Long,
    val dropped: Long,
    val deduped: Long,
    val clamped: Long,
    val noop: Long,
    val tooFew: Long,
) {

    companion object {

        /** 空基线：七项计数全部归零。 */
        val Empty: MapRouteStats = MapRouteStats(0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "dropped" to dropped.toInt(),
        "deduped" to deduped.toInt(),
        "clamped" to clamped.toInt(),
        "noop" to noop.toInt(),
        "tooFew" to tooFew.toInt(),
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class MapRouteStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var dropped = 0L
    private var deduped = 0L
    private var clamped = 0L
    private var noop = 0L
    private var tooFew = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 累计一批越界坐标。 */
    fun addDropped(count: Long) {
        dropped += count
    }

    /** 累计一批重复 id。 */
    fun addDeduped(count: Long) {
        deduped += count
    }

    /** 登记一次缩放钳制。 */
    fun recordClamped() {
        clamped++
    }

    /** 登记一次游标忽略。 */
    fun recordNoop() {
        noop++
    }

    /** 登记一次不足两点成线。 */
    fun recordTooFew() {
        tooFew++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): MapRouteStats =
        MapRouteStats(events, rejected, dropped, deduped, clamped, noop, tooFew)
}
