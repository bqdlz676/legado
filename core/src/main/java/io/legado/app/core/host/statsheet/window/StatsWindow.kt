package io.legado.app.core.host.statsheet.window

/**
 * 一个半开统计窗口 `[startMs, endMs)`。
 *
 * 为什么半开：相邻窗口首尾相接、互不重叠，折叠去重按起点即可唯一归桶；终点排他，
 * 避免 23:59:59.999 与次日 00:00:00.000 之间漏计毫秒，周窗同理覆盖到周日末刻。
 *
 * @param type 窗口口径；决定标签与补窗步长。
 * @param startMs 窗首时刻（epoch 毫秒，入参注入，本件不读系统钟）。
 * @param endMs 窗末排他时刻；必须严格大于 [startMs]。
 * @throws IllegalArgumentException 当 `endMs <= startMs`（左闭右开必须为正长度）。
 */
data class StatsWindow(
    val type: Type,
    val startMs: Long,
    val endMs: Long,
) {

    /** 统计窗口口径封闭集合：日 / 周 / 月；编译期封死，上层拼不出第四个标签。 */
    enum class Type { DAY, WEEK, MONTH }

    init {
        require(endMs > startMs) {
            "窗口终点必须严格大于起点: startMs=$startMs, endMs=$endMs"
        }
    }

    /** 时刻落在半开区间内；等于终点的时刻不算命中（终点排他）。 */
    fun contains(epochMs: Long): Boolean = epochMs >= startMs && epochMs < endMs
}
