package io.legado.app.ui2.importpage.state

/**
 * 导入进度模型：步进计数、归一百分比与剩余时长估算，纯数值可单测。
 * 不持有条目列表、不做 IO；计数非法值（负条数 / 零总量）一律夹取兜底，不抛异常。
 *
 * @property current 已完成条数；初始 0。
 * @property total 总条数；初始 0。
 */
class ImportProgressModel(
    private var current: Int = 0,
    private var total: Int = 0,
) {

    /** 步进：记录当前已完成条数与总条数，负值夹到 0。 */
    fun step(current: Int, total: Int) {
        this.current = current.coerceAtLeast(0)
        this.total = total.coerceAtLeast(0)
    }

    /** 已完成条数（只读快照）。 */
    val done: Int get() = current

    /** 总条数（只读快照）。 */
    val totalCount: Int get() = total

    /**
     * 归一进度 0f..1f：总量 ≤0 时返 0f；比值越界（超做 / 欠做）夹到 0..1。
     */
    fun percent(): Float {
        if (total <= 0) return 0f
        val ratio = current.toFloat() / total.toFloat()
        return ratio.coerceIn(0f, 1f)
    }

    /**
     * 剩余秒数估算：剩余条数 × 单条平均毫秒 / 1000。
     * 平均耗时 ≤0、剩余条数 ≤0 均返 0；估算结果为负（异常输入）归 0，不出现负倒计时。
     */
    fun etaSeconds(avgMsPerItem: Long): Int {
        if (avgMsPerItem <= 0L) return 0
        val remaining = (total - current).coerceAtLeast(0)
        if (remaining == 0) return 0
        val seconds = remaining * avgMsPerItem / 1000L
        return seconds.coerceAtLeast(0L).toInt()
    }
}
