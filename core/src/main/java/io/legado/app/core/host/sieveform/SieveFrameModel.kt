package io.legado.app.core.host.sieveform

import kotlin.math.PI
import kotlin.math.abs

/**
 * 筛框形制入参：圆形竹筛，直径与深度单位毫米，目数为每英寸孔数。
 * 适用条件：手工竹筛编作工艺注记；不含金属筛网与方形筛参数。
 */
data class SieveFrameInput(
    val diameterMm: Double,
    val depthMm: Double,
    val meshPerInch: Double
) {
    /** 缺失/非数值判定：NaN 与无穷一律视为非法，交由 Host 走错误码分支。 */
    fun hasNaN(): Boolean =
        diameterMm.isNaN() || depthMm.isNaN() || meshPerInch.isNaN()

    /** 有限性判定：除 NaN 外再排无穷值，避免派生量溢出成 Inf。 */
    fun isFinite(): Boolean =
        diameterMm.isFinite() && depthMm.isFinite() && meshPerInch.isFinite()

    /** 三参全等比较：入参层面的等值判定，供幂等与边界归属测试复用。 */
    fun sameAs(other: SieveFrameInput, tolerance: Double = 1e-9): Boolean =
        abs(diameterMm - other.diameterMm) <= tolerance &&
            abs(depthMm - other.depthMm) <= tolerance &&
            abs(meshPerInch - other.meshPerInch) <= tolerance
}

/** 错误码枚举：越界与非法入参全部落码，禁止以异常中断调用方。 */
enum class SieveFrameErr(val code: Int, val reason: String) {
    OK(0, "参数在容许区间内"),
    NAN_OR_INFINITE(1, "存在 NaN 或无穷值"),
    DIAMETER_TOO_SMALL(2, "筛径低于工艺下限 60mm"),
    DIAMETER_TOO_LARGE(3, "筛径超过工艺上限 1200mm"),
    DEPTH_TOO_SMALL(4, "筛深低于工艺下限 15mm"),
    DEPTH_TOO_LARGE(5, "筛深超过工艺上限 160mm"),
    MESH_TOO_SMALL(6, "目数低于下限 4"),
    MESH_TOO_LARGE(7, "目数超过上限 200"),
    ZERO_AREA(8, "筛面面积为零，按禁除零分支返回")
}

/** 工艺常量：集中在模型层声明，Host 与 Stats 共用，避免散落魔法数。 */
object SieveFrameSpec {
    const val DIAMETER_MIN_MM = 60.0
    const val DIAMETER_MAX_MM = 1200.0
    const val DEPTH_MIN_MM = 15.0
    const val DEPTH_MAX_MM = 160.0
    const val MESH_MIN = 4.0
    const val MESH_MAX = 200.0
    const val BASE_STRIP_WIDTH_MM = 2.6
    const val STRIP_MIN_WIDTH_MM = 0.8
    const val STRIP_MAX_WIDTH_MM = 3.2
    const val STRIP_THICKNESS_MM = 0.6
    const val STRIP_DENSITY_G_PER_MM3 = 0.0009
    const val THROUGHPUT_BASE_G_PER_HOUR = 1800.0
    const val HOLE_PITCH_FACTOR = 25.4
}

/** 筛径分档：小筛用于细料分拣，中筛用于日常过筛，大筛用于批量粗筛。 */
enum class SieveSizeGrade(val label: String, val minMm: Double, val maxMm: Double) {
    SMALL("小筛", 60.0, 240.0),
    MEDIUM("中筛", 240.0, 600.0),
    LARGE("大筛", 600.0, 1200.0);

    /** 档位归属：直径恰等于档界时归高档，便于上料口径统一。 */
    fun matches(diameterMm: Double): Boolean =
        diameterMm >= minMm && diameterMm <= maxMm
}

/** 计算结果：原始入参、错误码与派生量并存；错误时派生量回落安全默认值。 */
data class SieveFrameResult(
    val input: SieveFrameInput,
    val err: SieveFrameErr,
    val areaMm2: Double,
    val stripLengthMm: Double,
    val stripCount: Double,
    val stripWeightG: Double,
    val throughputPerHour: Double
) {
    /** 有效标记：仅错误码为 OK 时派生量可信。 */
    val isValid: Boolean get() = err == SieveFrameErr.OK

    /** 半径派生：由直径反推，避免 Host 重复除法。 */
    val radiusMm: Double get() = input.diameterMm / 2.0

    /** 筛面周长：用于上框篾条与包边用料估算。 */
    val circumferenceMm: Double get() = PI * input.diameterMm

    /** 目数换算：每厘米孔数，供与公制筛目对照表衔接。 */
    val meshPerCm: Double get() = input.meshPerInch / 2.54

    /** 筛孔总数：按目数平方乘面积占比估算，目数为零时回落零值。 */
    val holeCount: Double
        get() {
            if (!isValid || areaMm2 <= 0.0) return 0.0
            val pitchMm = SieveFrameSpec.HOLE_PITCH_FACTOR / input.meshPerInch
            if (pitchMm <= 0.0) return 0.0
            return areaMm2 / (pitchMm * pitchMm)
        }

    /** 开孔率：孔眼总面积占筛面比例，粗筛开孔率高、细筛开孔率低。 */
    val openAreaRatio: Double
        get() {
            if (!isValid || areaMm2 <= 0.0) return 0.0
            val pitchMm = SieveFrameSpec.HOLE_PITCH_FACTOR / input.meshPerInch
            if (pitchMm <= 0.0) return 0.0
            val holeMm = pitchMm - SieveFrameSpec.STRIP_MIN_WIDTH_MM
            if (holeMm <= 0.0) return 0.0
            return (holeMm * holeMm) / (pitchMm * pitchMm)
        }
}
