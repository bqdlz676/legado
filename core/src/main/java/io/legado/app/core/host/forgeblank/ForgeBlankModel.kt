package io.legado.app.core.host.forgeblank

/**
 * 兜底曲线采样点：timeMs 为自定起点毫秒刻度，temp 为摄氏温度。
 *
 * 本包面向空态与异常输入：temp 允许携带 NaN，Host 逐点判有限，不在入口拦掉，
 * 以便区分「全 NaN」与「掺有限点」两类兜底支路。
 */
data class ForgeBlankSample(
    val timeMs: Long,
    val temp: Double
)

/**
 * 兜底输入模型：采样序列加环境基准温。
 *
 * 适用条件：序列不保证单调、不保证有限、不保证非空；Host 对每种形态都回一个
 * 确定对象，不返回 null，也不抛出异常。nowMs 由外层注入，本包不读系统钟。
 */
data class ForgeBlankModel(
    val samples: List<ForgeBlankSample>,
    val ambientTemp: Double
) {

    /** 序列条数：六类形态分流先读此数，避免各处分写 size 判断。 */
    fun size(): Int = samples.size

    /** 是否空序列：空曲线支路唯一入口，语义比 `size() == 0` 直白。 */
    fun isEmpty(): Boolean = samples.isEmpty()

    /** 按下标取采样点：越界回退到最近端点，Host 内部抽查用，不抛出越界异常。 */
    fun at(index: Int): ForgeBlankSample {
        val safe = index.coerceIn(0, samples.size - 1)
        return samples[safe]
    }
}

/**
 * 兜底两态：结果对象 / 非法时间。
 *
 * 为什么失败态也带 stats：即使时间戳非法，温度侧能取的指标仍回确定对象，
 * 上层不能靠判空分支接住；errorCode 标明问题支路，stats 字段全非空。
 */
sealed class ForgeBlankState {

    /** 六种已知形态或混合形态，stats 字段齐备且非空。 */
    data class Result(val stats: ForgeBlankStats) : ForgeBlankState()

    /** 时间戳非法：stats 仍为确定对象，reason 说明具体支路。 */
    data class Invalid(val stats: ForgeBlankStats, val reason: String) : ForgeBlankState()
}
