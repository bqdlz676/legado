package io.legado.app.core.host.kilnform

/**
 * 火候曲线采样点：timeMs 为自定起点的毫秒刻度，temp 为摄氏温度。
 *
 * 为什么时间与温度成对存：升温速率要除以时间差，峰值偏移也要沿时间轴定位，
 * 单记温度既算不出快慢，也定位不到峰值时刻；适用条件为时间单调非降。
 */
data class KilnFormSample(
    val timeMs: Long,
    val temp: Double
)

/**
 * 火候曲线输入模型：采样序列加环境基准温。
 *
 * nowMs 由外层注入，本包不触碰系统时钟；适用条件为序列按时间升序送入，
 * 越界与非法值在 Host 侧以错误码收口，不抛异常。
 */
data class KilnFormModel(
    val samples: List<KilnFormSample>,
    val ambientTemp: Double
) {

    /** 序列条数：Host 各分支先读此数判空与单点，避免重复写 size 判断。 */
    fun size(): Int = samples.size

    /** 是否空序列：空态分支的唯一入口，语义比 `size() == 0` 直白。 */
    fun isEmpty(): Boolean = samples.isEmpty()
}

/**
 * 曲线走向分类：RISING 只升、FALLING 只降、FLAT 持平、MIXED 升降互见。
 *
 * 适用条件：分类只看相邻配对的斜率符号，不计时长；持平配对不改变走向归属。
 */
enum class KilnFormTrend {
    RISING,
    FALLING,
    FLAT,
    MIXED
}

/**
 * 火候四态：就绪 / 降级 / 空态 / 失败。
 *
 * 为什么用 sealed 而不是可空字段：上层取态后必须覆盖全部支路，
 * 避免空曲线被误读成「跑过一趟但结果为零」；失败态带错误码，不借异常传值。
 */
sealed class KilnFormState {

    /** 序列合法且点数足以计算全部指标，stats 字段齐备。 */
    data class Ready(val stats: KilnFormStats) : KilnFormState()

    /** 单点等可出部分指标的情形：速率与恒温段退化为零，仍返回确定对象。 */
    data class Degraded(val stats: KilnFormStats, val reason: String) : KilnFormState()

    /** 采样序列为空，温度参照系无法成立。 */
    data class Empty(val reason: String) : KilnFormState()

    /** 非法输入：错误码落在 stats.errorCode，分支可读码定位问题。 */
    data class Failed(val stats: KilnFormStats, val reason: String) : KilnFormState()
}
