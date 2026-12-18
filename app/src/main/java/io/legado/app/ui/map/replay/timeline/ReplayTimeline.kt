package io.legado.app.ui.map.replay.timeline

/**
 * 构造 / 解析结果收口：Ready 携带产物；Unavailable 带可读原因，入口判定与 kill switch 据此置灰。
 *
 * 为什么用密封接口而非抛异常：回放数据缺失 / 解析失败是常态边界（断网、包损坏、年份缺失），
 * 状态机与入口层必须拿到显式结果分支，不允许靠 try/catch 在 UI 侧兜底。
 */
sealed interface ReplayResult<out T> {

    /** 装配成功，[value] 可播。 */
    data class Ready<out T>(val value: T) : ReplayResult<T>

    /** 装配失败，[reason] 为可读原因，入口置灰、不得起播。 */
    data class Unavailable(val reason: String) : ReplayResult<Nothing>
}

/**
 * 给定时间点 t 的时间轴视图。
 *
 * @param events 截至 t 已触发的事件（按时间升序，保持时间轴内顺序）
 * @param currentIndex 当前事件在 [ReplayTimeline.events] 中的下标；-1 表示尚无事件触发
 */
data class TimelineView(
    val events: List<ReplayEvent>,
    val currentIndex: Int,
)

/**
 * 演义时间轴（纯 JVM，确定性）。
 *
 * 由有序事件列表构成；构造期完成排序 / 校验，运行期只做只读查询，不持有可变状态。
 * 边界口径：
 * - 空列表 → Unavailable，不产出空时间轴。
 * - 非严格模式：乱序输入按 [ReplayEvent.timeMs] 稳定排序（同刻事件保持输入顺序）。
 * - 严格模式：出现逆序即拒绝装配并显式告知原因。
 * - 归属边界：t == timeMs 的事件计入已触发（闭区间归属当前时刻）。
 */
class ReplayTimeline private constructor(
    val events: List<ReplayEvent>,
) {

    /** 总时长毫秒数：最后一条事件的时刻；事件非空由工厂保证。 */
    val durationMs: Long get() = events.last().timeMs

    /**
     * 查询 t 时刻已触发的事件集合与当前事件索引。
     *
     * @param timeMs 查询时刻，毫秒
     * @return 截至 t 的视图；t 早于首事件时 [TimelineView.currentIndex] 为 -1
     */
    fun viewAt(timeMs: Long): TimelineView {
        var index = -1
        for (i in events.indices) {
            if (events[i].timeMs <= timeMs) {
                index = i
            } else {
                break
            }
        }
        val triggered = if (index < 0) emptyList() else events.subList(0, index + 1)
        return TimelineView(triggered, index)
    }

    companion object {

        /**
         * 装配时间轴。
         *
         * @param events 原始事件列表，可为乱序
         * @param strictOrder true 时逆序即拒绝；false 时按时间稳定排序
         * @return Ready 携带时间轴，或 Unavailable 带原因
         */
        fun from(
            events: List<ReplayEvent>,
            strictOrder: Boolean = false,
        ): ReplayResult<ReplayTimeline> {
            if (events.isEmpty()) {
                return ReplayResult.Unavailable("回放时间轴为空，无可播事件")
            }
            if (strictOrder) {
                val reversed = events.zipWithNext().any { a, b -> b.timeMs < a.timeMs }
                if (reversed) {
                    return ReplayResult.Unavailable("事件时间乱序，严格模式拒绝装配")
                }
                return ReplayResult.Ready(ReplayTimeline(events.toList()))
            }
            // sortedBy 为稳定排序：同刻事件保留原始相对顺序，保证确定性可复现。
            val sorted = events.sortedBy { it.timeMs }
            return ReplayResult.Ready(ReplayTimeline(sorted))
        }
    }
}
