package io.legado.app.core.heatcal.day

/**
 * 日序列表生成：按日序切出最近 N 天（含今天）。
 */
object DayRange {

    /**
     * 返回从今天起的 n 个连续日序，升序排列、今天居首；n<=0 回空表。
     * 调用方拿到的是连续日序，网格对齐与连续天数判定都依赖这一前提。
     */
    fun lastNDays(nowMs: Long, n: Int): List<Long> {
        // 非正长度直接空表，避免出现负数容量或反向区间。
        if (n <= 0) return emptyList()
        val today = DayIndex.of(nowMs)
        val out = ArrayList<Long>(n)
        // 从今天向后排 n 天，保证结果严格升序且包含今天。
        for (i in 0 until n) {
            out.add(today + i)
        }
        return out
    }
}
