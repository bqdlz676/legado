package io.legado.app.core.host.oiljarblank

/**
 * 六种兜底注记模型（作坊器物口径）。
 * 对空榨槽、零楔厚、负料层、全 NaN、极巨、极微六类坏输入，
 * 各自返回确定的恢复对象：不返回 null、不抛异常、不静默吞掉问题。
 */

/** 六类兜底情形。顺序即宿主内识别优先级，测试按枚举名断言。 */
enum class BlankCase {
    /** 空榨槽：槽长或槽宽非正，槽底无从成立。 */
    EMPTY_TROUGH,

    /** 零楔厚：楔厚为零，无法形成挤压行程。 */
    ZERO_WEDGE,

    /** 负料层：料层厚为负，物理上不成立。 */
    NEGATIVE_LAYER,

    /** 参数全 NaN：四项全部缺失，无法取数。 */
    ALL_NAN,

    /** 极巨：任一参数超出标定上限。 */
    OVERSIZED,

    /** 极微：任一参数为正但低于标定下限。 */
    TINY
}

/** 兜底标定：合法区间与恢复默认值。
 *  为什么默认值单独成字段：兜底恢复不是非法值原样回灌，
 *  而是回到作坊常用尺度，便于界面直接拿安全值继续注记。 */
data class BlankSpec(
    val minLengthMm: Double,
    val maxLengthMm: Double,
    val minWidthMm: Double,
    val maxWidthMm: Double,
    val minWedgeMm: Double,
    val maxWedgeMm: Double,
    val minLayerMm: Double,
    val maxLayerMm: Double,
    val defaultLengthMm: Double,
    val defaultWidthMm: Double,
    val defaultWedgeMm: Double,
    val defaultLayerMm: Double
) {
    companion object {
        /** 默认标定与 oilpressform 口径一致；恢复值取常用中段尺度。 */
        val DEFAULT: BlankSpec = BlankSpec(
            minLengthMm = 10.0,
            maxLengthMm = 2000.0,
            minWidthMm = 10.0,
            maxWidthMm = 2000.0,
            minWedgeMm = 1.0,
            maxWedgeMm = 120.0,
            minLayerMm = 1.0,
            maxLayerMm = 300.0,
            defaultLengthMm = 300.0,
            defaultWidthMm = 200.0,
            defaultWedgeMm = 40.0,
            defaultLayerMm = 80.0
        )
    }
}

/** 待兜底的原始入参：四项形制参数（毫米），允许携带 NaN / 负值进入识别。 */
data class BlankInput(
    val lengthMm: Double,
    val widthMm: Double,
    val wedgeMm: Double,
    val layerMm: Double
)

/** 兜底结果状态。case 为 null 表示正常输入；recovered 表示是否经过恢复处理。
 *  四个安全值均为有限非负双精度，调用方无需再判空。 */
data class BlankState(
    val case: BlankCase?,
    val recovered: Boolean,
    val safeLengthMm: Double,
    val safeWidthMm: Double,
    val safeWedgeMm: Double,
    val safeLayerMm: Double,
    val note: String,
    val snapshotAtMs: Long
) {
    companion object {
        /** 空态：尚未处理任何入参时使用，安全值回默认、情形为空。 */
        fun empty(nowMs: Long): BlankState = BlankState(
            case = null,
            recovered = false,
            safeLengthMm = 0.0,
            safeWidthMm = 0.0,
            safeWedgeMm = 0.0,
            safeLayerMm = 0.0,
            note = "未处理入参",
            snapshotAtMs = nowMs
        )
    }
}

/** 宿主接收的事件。兜底事件携带原始入参，便于回放核对识别分支。 */
sealed interface BlankEvent {
    /** 处理一条入参。 */
    data class Resolved(val input: BlankInput) : BlankEvent

    /** 复位到空态。 */
    data object Reset : BlankEvent
}

/** 判断双精度值是否为缺失（NaN 或无穷）。
 *  适用条件：识别全 NaN 情形前先逐值探测；有限负值走各自物理非法分支。 */
internal fun isMissing(value: Double): Boolean = value.isNaN() || value.isInfinite()

/** 把数值夹紧到 [lo, hi]；若值缺失则回默认值。
 *  适用条件：极巨 / 极微恢复时夹紧边界，缺失值不再参与比较直接回默认。 */
internal fun clampOrDefault(value: Double, lo: Double, hi: Double, default: Double): Double {
    if (isMissing(value)) return default
    if (value > hi) return hi
    if (value < lo) return lo
    return value
}
