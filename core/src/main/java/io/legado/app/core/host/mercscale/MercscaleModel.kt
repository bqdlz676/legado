package io.legado.app.core.host.mercscale

/**
 * 缩放与比例尺纯数据模型（纯 JVM，整数口径）。
 *
 * 为什么要有这一层：地面分辨率、视口跨度与比例尺整刻度必须收口在不可变值对象里，
 * 壳层只按结果渲染；输入、结果、状态枚举各自独立声明，不引用其他 host 包。
 * 适用条件：缩放档 0..20，dpi 与可视宽为正整数；不读系统时钟，时间戳入参带入。
 */

/**
 * 比例尺输入。
 *
 * @param zoom 缩放档，合法域 [0, 20]
 * @param dpi 屏幕每英寸点数；必须 >0，作为地面分辨率的密度基准换算
 * @param viewWidth 可视宽度 px；必须 >0
 * @param nowMs 调用方传入的毫秒时间戳，宿主不取系统时钟，便于离线复算
 */
data class MercscaleInput(
    val zoom: Int,
    val dpi: Int,
    val viewWidth: Int,
    val nowMs: Long,
)

/**
 * 比例尺结果四态，禁 null 兜底。
 * Ready 携带每像素米数、比例尺档位长度、比例尺像素长与可视跨度米数；
 * Degraded 跨度偏小建议放大；Empty 未载入视口；Failed 携带错误码与文案键。
 */
sealed class MercscaleResult {

    /** 换算成功。 */
    data class Ready(
        val metersPerPixel: Long,
        val barMeters: Int,
        val barPx: Long,
        val viewSpanMeters: Long,
        val nowMs: Long,
    ) : MercscaleResult()

    /** 可视跨度偏小（不足 100 米），比例尺可读性差，建议放大档位。 */
    data class Degraded(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MercscaleResult()

    /** 视口尚未载入；本包不主动产生，保留给壳层空帧对齐四态契约。 */
    data class Empty(
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MercscaleResult()

    /** 非法输入：缩放档越界 / dpi 非正 / 可视宽非正，落 Failed 不夹紧。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
        val suggestionKey: String,
        val nowMs: Long,
    ) : MercscaleResult()
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class MercscaleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 处置标记：PLAIN 常规通过；NARROW 跨度偏窄；INVALID 非法输入；EMPTY 未载入。 */
enum class MercscaleMark {
    PLAIN,
    NARROW,
    INVALID,
    EMPTY,
}
