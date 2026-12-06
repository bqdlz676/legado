package io.legado.app.core.stats.hourband.dist

import io.legado.app.core.stats.hourband.slot.HourOfMs
import io.legado.app.core.stats.hourband.slot.HourSlot

/**
 * 一天 24 格读数分布：一批「时刻 + 读数」按本地整点摊入对应格。
 *
 * 口径：同一格秒数累加、笔数 +1；负读数按 0 入格（不丢笔，笔数照记）；时刻毫秒可负、
 * 偏移非法由 [HourOfMs] 钳 0。输出恒为 24 格、按 0..23 顺序排列，缺时段补零格。
 *
 * 界外口径：本地小时校验不通过的记录不落格，计入 [discarded]；其余记录计入参与条数。
 *
 * @property buckets 24 格汇总，下标即小时
 * @property totalSeconds 全部入格读数秒数合计
 * @property totalEntries 参与摊入格内的记录条数
 * @property discarded 落在界外被丢弃的记录条数
 */
data class HourHistogram(
    val buckets: List<HourBucket>,
    val totalSeconds: Long,
    val totalEntries: Int,
    val discarded: Int,
) {

    /**
     * 一条待摊记录。
     *
     * @property ms UTC 毫秒时刻（可负）
     * @property seconds 读数秒数；负数汇总侧钳 0
     */
    data class Entry(
        val ms: Long,
        val seconds: Long,
    )

    companion object {

        /** 把一批记录摊成 24 格分布；空输入给出全零直方图，不抛异常。 */
        fun build(entries: List<Entry>, offsetSeconds: Int): HourHistogram {
            val secs = LongArray(HourSlot.SIZE)
            val counts = IntArray(HourSlot.SIZE)
            var discarded = 0
            var used = 0

            for (entry in entries) {
                val local = HourOfMs.at(entry.ms, offsetSeconds)
                if (!HourSlot.isValid(local.hour)) {
                    discarded++
                    continue
                }
                val clampedSeconds = if (entry.seconds < 0) 0L else entry.seconds
                secs[local.hour] += clampedSeconds
                counts[local.hour] += 1
                used++
            }

            val buckets = (0 until HourSlot.SIZE).map { hour ->
                HourBucket(hour, secs[hour], counts[hour])
            }
            return HourHistogram(
                buckets = buckets,
                totalSeconds = secs.sum(),
                totalEntries = used,
                discarded = discarded,
            )
        }
    }
}
