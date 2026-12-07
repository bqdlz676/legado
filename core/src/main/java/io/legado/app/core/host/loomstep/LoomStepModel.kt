package io.legado.app.core.host.loomstep

/**
 * 烧成分段输入模型：按采样先后送入的温度序列。
 *
 * 为什么只收温度：段边界是温度轴上的固定档，落段判定不需要时间戳；
 * 序列顺序仍保留，用来统计跨段跳变次数。nowMs 由外层注入，本包不读系统钟。
 */
data class LoomStepModel(
    val temperatures: List<Double>,
    val nowMs: Long
) {

    /** 序列条数：空态与单点分支先读此数，避免各处分写 size 判断。 */
    fun size(): Int = temperatures.size

    /** 是否空序列：空态分支唯一入口，语义比 `size() == 0` 直白。 */
    fun isEmpty(): Boolean = temperatures.isEmpty()

    /** 首温：游程与走向判定取序列头，空序列由 Host 先拦截，此处不兜底空值。 */
    fun first(): Double = temperatures.first()

    /** 末温：收尾游程与走向判定取序列尾，与首温成对使用。 */
    fun last(): Double = temperatures.last()

    /** 按下标取温：越界回退到最近端点，Host 内部抽查用，不抛出越界异常。 */
    fun at(index: Int): Double {
        if (temperatures.isEmpty()) return 0.0
        val safe = index.coerceIn(0, temperatures.size - 1)
        return temperatures[safe]
    }
}

/**
 * 烧成三态：就绪 / 空态 / 失败。
 *
 * 为什么不设降级态：五段边界固定可判，任何非空合法序列都能落段；
 * 失败态带错误码，不借异常传值，上层取态后必须覆盖全部支路。
 */
sealed class LoomStepState {

    /** 序列合法，五段计数与覆盖标志齐备。 */
    data class Ready(val stats: LoomStepStats) : LoomStepState()

    /** 温度序列为空，段边界无对象可落。 */
    data class Empty(val reason: String) : LoomStepState()

    /** 非法输入：错误码落在 stats.errorCode，分支可读码定位问题。 */
    data class Failed(val stats: LoomStepStats, val reason: String) : LoomStepState()
}
