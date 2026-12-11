package io.legado.app.core.heatcal.level

/**
 * 阅读次数分级：按门槛把次数落到五档 HeatLevel。
 */
object LevelClassifier {

    /**
     * count<0 一律按 0 处理（缺读 / 脏数据不得抬高档位）。
     * 门槛若非升序，每一档向下回退到前一档的有效门槛，避免出现跨档空档或倒挂。
     */
    fun of(count: Int, t: LevelThreshold): HeatLevel {
        // 负计数归零：脏数据不参与分档。
        val c = if (count < 0) 0 else count
        // 逐级兜底：后一档门槛不得低于前一档；乱序取值取前值，保证门槛链单调不降。
        val low = t.low
        val mid = if (t.mid < low) low else t.mid
        val high = if (t.high < mid) mid else t.high
        val max = if (t.max < high) high else t.max

        // 从最高档向下匹配，命中即返回；都不满足则为 NONE。
        return when {
            c >= max -> HeatLevel.MAX
            c >= high -> HeatLevel.HIGH
            c >= mid -> HeatLevel.MID
            c >= low -> HeatLevel.LOW
            else -> HeatLevel.NONE
        }
    }
}
