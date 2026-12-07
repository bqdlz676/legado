package io.legado.app.core.host.craneform

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 姿态采样点：一次翅/尾抓拍的左右翅尖与尾尖坐标。
 * 为什么用裸 Double 字段：本层只做几何统计，不绑平台类型，便于纯函数回放与单测。
 * 适用条件：坐标为同一坐标系下的像素或归一化量；time 仅作时序留痕，不参与几何计算。
 */
data class PoseSample(
    val time: Double,
    val leftX: Double,
    val leftY: Double,
    val rightX: Double,
    val rightY: Double,
    val tailX: Double,
    val tailY: Double
)

/** 错误码常量：0 正常；1 空采样；2 坐标含 NaN/Inf；3 几何量越出物理边界。 */
object FormCode {
    const val OK = 0
    const val EMPTY = 1
    const val NON_FINITE = 2
    const val OUT_OF_RANGE = 3
}

/** 单帧姿态报告：三个几何量全部给出，越界时靠 errorCode 标注而不是抛异常。 */
data class FormReport(
    val span: Double,
    val tiltDeg: Double,
    val symmetry: Double,
    val sampleCount: Int,
    val errorCode: Int,
    val message: String
)

/** 多帧汇总结果：空输入也返回零值对象，调用方无需判空。 */
data class FormStats(
    val validCount: Int,
    val invalidCount: Int,
    val meanSpan: Double,
    val meanTiltDeg: Double,
    val meanSymmetry: Double,
    val symmetrySpread: Double,
    val worstSymmetry: Double,
    val errorCode: Int
)

/** 几何边界常量：展幅上限、倾角上限（度）、对称度上下限，越界即打错误码。 */
object FormBound {
    const val MAX_SPAN = 10000.0
    const val MAX_TILT_DEG = 90.0
    const val MIN_SYMMETRY = 0.0
    const val MAX_SYMMETRY = 1.0
    const val DEG_PER_RAD = 180.0 / PI
}

/** 纯几何小工具：不持有状态，供 Host 与 Stats 共用，保证口径一致。 */
object FormMath {

    /** 判定单个坐标是否有限；NaN 与 Inf 都视为无效，避免污染后续均值。 */
    fun isFinite(value: Double): Boolean = value.isFinite()

    /** 判定整帧采样是否全部有限；任一翅/尾坐标越界即整帧作废。 */
    fun sampleFinite(s: PoseSample): Boolean =
        isFinite(s.time) && isFinite(s.leftX) && isFinite(s.leftY) &&
            isFinite(s.rightX) && isFinite(s.rightY) && isFinite(s.tailX) && isFinite(s.tailY)

    /** 两点欧氏距离；用于翅尖间距与翅尾臂长，坐标系不同不影响相对比例。 */
    fun distance(x1: Double, y1: Double, x2: Double, y2: Double): Double =
        hypot(x2 - x1, y2 - y1)

    /** 把数值夹到 [low, high]：对称度等比例量出界时先夹取，原始值另走错误码通道。 */
    fun clamp(value: Double, low: Double, high: Double): Double =
        when {
            value < low -> low
            value > high -> high
            else -> value
        }

    /** 对称度补值：两侧臂长相等时为 1，差得越多越接近 0；零臂长退化时按完全对称处理。 */
    fun symmetryFromArms(left: Double, right: Double): Double {
        val denom = left + right
        if (denom <= 0.0) {
            return 1.0
        }
        return 1.0 - abs(left - right) / denom
    }
}

/** 报告文案常量：错误码与展示文案一一对应，避免散落字符串造成口径不一致。 */
object FormMessage {
    const val OK = "正常"
    const val EMPTY = "采样为空"
    const val NON_FINITE = "坐标含非有限值"
    const val OUT_OF_RANGE = "几何量越界"
}

/** 几何量越界判定小工具：与 Host 主流程共用同一组边界，防止两处各写一套阈值。 */
object FormBoundCheck {
    /** 展幅越界：超过物理上限即视为异常抓拍。 */
    fun spanOutOfRange(span: Double): Boolean = span > FormBound.MAX_SPAN

    /** 倾角越界：绝对值超过 90 度说明翅面方向不可信。 */
    fun tiltOutOfRange(tilt: Double): Boolean = abs(tilt) > FormBound.MAX_TILT_DEG

    /** 对称度越界：落出 [0,1] 说明公式或输入被污染。 */
    fun symmetryOutOfRange(sym: Double): Boolean =
        sym < FormBound.MIN_SYMMETRY || sym > FormBound.MAX_SYMMETRY

    /** 三量任一越界即整报告越界；供预检与收敛判定共用。 */
    fun anyOutOfRange(report: FormReport): Boolean =
        spanOutOfRange(report.span) || tiltOutOfRange(report.tiltDeg) || symmetryOutOfRange(report.symmetry)
}
