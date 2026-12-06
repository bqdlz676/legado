package io.legado.app.core.stats.hourband.dist

import io.legado.app.core.stats.hourband.slot.HourSlot

/**
 * 一个小时格的汇总：小时 + 读数秒数 + 笔数。
 *
 * 读数单位为**秒**，对齐 heat.grid.HeatCell.seconds；格内只做累加，不做换算。
 * 秒数与笔数在入格前已由汇总侧钳为非负，构造再校验一次挡住脏值。
 *
 * @property hour 整点 0..23
 * @property seconds 该格累计读数秒数；缺省 0
 * @property count 该格读数笔数（一条时刻记录算一笔）；缺省 0
 */
data class HourBucket(
    val hour: Int,
    val seconds: Long,
    val count: Int,
) {

    init {
        require(HourSlot.isValid(hour)) { "小时越界：$hour（应为 0..23）" }
        require(seconds >= 0) { "读数秒数为负：$seconds" }
        require(count >= 0) { "笔数为负：$count" }
    }

    /** 同格合并：秒数与笔数分别累加；异小时格拒绝相加。 */
    fun plus(other: HourBucket): HourBucket {
        require(hour == other.hour) { "异小时格不可合并：$hour 与 ${other.hour}" }
        return HourBucket(hour, seconds + other.seconds, count + other.count)
    }

    companion object {

        /** 零值格：用于 24 格平铺补零，缺时段也出格。 */
        fun zero(hour: Int): HourBucket = HourBucket(hour, 0L, 0)
    }
}
