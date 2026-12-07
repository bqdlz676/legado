package io.legado.app.core.host.inkarchil

/**
 * 绢帛纤维纹理伪随机取样模型：给定种子与坐标，返回可重复的纤维强度，同种子必同结果。
 * 纯 JVM，包间互不 import；不读系统时钟，随机仅来自包内自写线性同余。
 */

/**
 * 一次取样记录：seed / x / y 为入参，strength 为换算出的纤维强度（0–1）。
 */
data class FiberSample(
    val seed: Long,
    val x: Int,
    val y: Int,
    val strength: Float,
)

/**
 * 取样快照：samples 为当前保留的取样序列（超容量裁最旧），lastStrength 为最近一次强度。
 */
data class InkarchilState(
    val samples: List<FiberSample>,
    val lastStrength: Float,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface InkarchilEvent {
    /** 取样：传入种子与整数坐标，产出可重复强度。 */
    data class Sample(val seed: Long, val x: Int, val y: Int) : InkarchilEvent

    /** 复位：清空取样序列；累计统计不清零。 */
    data object Reset : InkarchilEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] 坐标越界被拒；[TRIMMED] 超容量丢最旧；[CLEARED] 复位清空。
 */
enum class InkarchilMark {
    PLAIN,
    REJECTED,
    TRIMMED,
    CLEARED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 曾有 rejected / trimmed；[Empty] 未取样；
 * [Failed] 保留位（本包当前无触发路径，供后续扩展）。
 */
enum class InkarchilStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
