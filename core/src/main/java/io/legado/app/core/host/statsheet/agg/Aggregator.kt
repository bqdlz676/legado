package io.legado.app.core.host.statsheet.agg

import io.legado.app.core.host.statsheet.window.StatsWindow
import io.legado.app.core.host.statsheet.window.WindowSplitter

/**
 * 阅读增量折叠器：事件流按窗口归桶累加，快照按窗首时刻升序吐出。
 *
 * 折叠口径：每笔事件先经注入的 [WindowSplitter] 归到所属窗口，同窗增量叠加；
 * 桶内越窗校验由 [DeltaBucket.record] 兜底，本件不重复判边界。
 *
 * 纯度约束：全类不读任何系统钟（含挂钟毫秒取时），时刻一律由 [record]
 * 入参携带；不碰 IO、不引随机、不开线程；同一串事件反复折叠结论恒定，可离线回放。
 *
 * @param splitter 时区注入的窗口切分器。
 * @param type 本聚合器固定的窗口口径；混入别的口径由切分器与桶校验拦截。
 */
class Aggregator(
    private val splitter: WindowSplitter,
    private val type: StatsWindow.Type,
) {
    /** 桶按窗首时刻归档；出口排序不依赖插入顺序。 */
    private val buckets = LinkedHashMap<Long, DeltaBucket>()

    /**
     * 折叠一笔阅读增量。
     *
     * @param atMs 事件时刻（epoch 毫秒，入参注入）。
     * @param chars 本笔前进字数。
     * @param durationMs 本笔净时长（毫秒）。
     * @param pageTurns 本笔翻页次数。
     */
    fun record(atMs: Long, chars: Int, durationMs: Long, pageTurns: Int) {
        val window = splitter.containing(atMs, type)
        // 脏数据先钳后算：负数增量会把统计拖成负数、让守恒校验误报，入口一律抬到 0。
        val increment = ReadingDelta(
            chars = chars.coerceAtLeast(0),
            durationMs = durationMs.coerceAtLeast(0L),
            pageTurns = pageTurns.coerceAtLeast(0),
        )
        val current = buckets[window.startMs] ?: DeltaBucket(window, ReadingDelta.zero())
        buckets[window.startMs] = current.record(atMs, increment)
    }

    /**
     * 取当前快照：桶按窗首时刻升序；无记录返空列表，不返 null。
     */
    fun snapshot(): List<DeltaBucket> = buckets.values.sortedBy { it.window.startMs }
}
