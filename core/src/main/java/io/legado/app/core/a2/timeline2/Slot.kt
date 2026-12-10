package io.legado.app.core.a2.timeline2

/** 时间轴条目类型：事件点 / 区间段 / 刻度标记；类型只做归类，不参与交叠判定。 */
enum class SlotType {
    EVENT,
    RANGE,
    MARK,
}

/**
 * 原始时间轴条目：外部给的起止时刻与类型，尚未做交叠归并。
 *
 * @param start 起始时刻（秒，相对轴原点）
 * @param end 结束时刻（秒）；小于 start 时由归并层交换归一
 * @param type 条目类型
 */
data class RawSlot(
    val start: Double,
    val end: Double,
    val type: SlotType,
)

/**
 * 归并后的时间轴条目。
 *
 * @param start 归一后的起始时刻
 * @param end 归一后的结束时刻
 * @param type 条目类型
 * @param overlap 与已保留条目交叠；交叠条目不进保留集，仍留在序列里留痕对账
 * @param zeroLen 起止时刻相等，零长度条目（点标记）
 * @param retained 是否进入保留集；交叠时保留先到者，后者 retained 为 false
 */
data class TimelineSlot(
    val start: Double,
    val end: Double,
    val type: SlotType,
    val overlap: Boolean,
    val zeroLen: Boolean,
    val retained: Boolean,
)

/**
 * 归并结果：全部条目（含被压下的交叠条目）与两类计数留痕。
 *
 * @param slots 按入参顺序排列的条目序列；被压条目仍可从 overlap 标记反查
 * @param overlapCount 交叠条目条数
 * @param zeroLenCount 零长度条目条数
 */
data class SlotPlan(
    val slots: List<TimelineSlot>,
    val overlapCount: Int,
    val zeroLenCount: Int,
)

/**
 * 时间轴归并器：按入参顺序逐条比对保留集，交叠标 overlap 并保留前者。
 *
 * 为什么保留前者而不是后到者：时间轴录入常按创作或史料先后排队，先到条目携带
 * 原始锚点；后到者多为补录或重复，压后者更利于回源对账。交叠判定用半开区间
 * [start, end)，首尾相接不算交叠，避免相邻段被误压。
 */
object TimelineSlots {

    /**
     * 归并一批条目。
     *
     * @param raw 原始条目序列；空序列产出空计划，不算非法输入
     */
    fun align(raw: List<RawSlot>): SlotPlan {
        val kept = mutableListOf<TimelineSlot>()
        val all = mutableListOf<TimelineSlot>()
        var overlapCount = 0
        var zeroLenCount = 0

        for (entry in raw) {
            val lo: Double
            val hi: Double
            if (entry.start <= entry.end) {
                lo = entry.start
                hi = entry.end
            } else {
                lo = entry.end
                hi = entry.start
            }
            val isZero = lo == hi
            val clashes = kept.any { it.start < hi && it.end > lo }

            val slot = if (clashes) {
                overlapCount += 1
                TimelineSlot(
                    start = lo,
                    end = hi,
                    type = entry.type,
                    overlap = true,
                    zeroLen = isZero,
                    retained = false,
                )
            } else {
                TimelineSlot(
                    start = lo,
                    end = hi,
                    type = entry.type,
                    overlap = false,
                    zeroLen = isZero,
                    retained = true,
                )
            }
            if (!clashes) kept.add(slot)
            all.add(slot)
            if (isZero) zeroLenCount += 1
        }

        return SlotPlan(slots = all, overlapCount = overlapCount, zeroLenCount = zeroLenCount)
    }
}
