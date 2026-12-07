package io.legado.app.core.host.meshweavestep

import kotlin.math.abs

/**
 * 编目分阶入参：目数为每英寸孔数，直径毫米仅作用工折算，不参与落阶。
 * 适用条件：竹筛编作五道工序注记；落阶只看目数，直径异常不改变工序归属。
 */
data class MeshWeaveInput(
    val meshPerInch: Double,
    val diameterMm: Double
) {
    /** 非数值判定：NaN 直接走错误码，不进入边界比较。 */
    fun hasNaN(): Boolean = meshPerInch.isNaN() || diameterMm.isNaN()

    /** 有限性判定：排除无穷值，避免边界比较出现 Inf 误落阶。 */
    fun isFinite(): Boolean = meshPerInch.isFinite() && diameterMm.isFinite()

    /** 入参等值：供幂等测试与边界归属断言复用。 */
    fun sameAs(other: MeshWeaveInput, tolerance: Double = 1e-9): Boolean =
        abs(meshPerInch - other.meshPerInch) <= tolerance &&
            abs(diameterMm - other.diameterMm) <= tolerance
}

/** 错误码：目数缺失、越界与直径非法分别落码，不抛异常。 */
enum class MeshWeaveErr(val code: Int, val reason: String) {
    OK(0, "目数在分阶区间内"),
    NAN_OR_INFINITE(1, "存在 NaN 或无穷值"),
    MESH_TOO_SMALL(2, "目数低于分阶下限 1"),
    MESH_TOO_LARGE(3, "目数超过分阶上限 240"),
    DIAMETER_INVALID(4, "直径非正或越界")
}

/** 分阶常量：四道边界切五道工序，边界值归属在 Host 内写死。 */
object MeshWeaveSpec {
    const val MESH_MIN = 1.0
    const val MESH_MAX = 240.0
    const val DIAMETER_MIN_MM = 60.0
    const val DIAMETER_MAX_MM = 1200.0
    const val BOUNDARY_1 = 10.0
    const val BOUNDARY_2 = 24.0
    const val BOUNDARY_3 = 60.0
    const val BOUNDARY_4 = 120.0
}

/**
 * 五道工序：破篾→起底→编目→上框→修边。
 * 边界归属写死：恰等于边界值的目数归低阶（前道）。
 * 理由：边界目数的篾料规格与低阶前道共用，归低阶可减少换料停顿，
 * 同一批料不必在边界处拆成两批流转。
 */
enum class MeshWeaveStage(
    val order: Int,
    val label: String,
    val lowerExclusive: Double,
    val upperInclusive: Double,
    val craftNote: String
) {
    POMA(1, "破篾", 0.0, MeshWeaveSpec.BOUNDARY_1, "劈篾成丝，定宽定厚"),
    QIDI(2, "起底", MeshWeaveSpec.BOUNDARY_1, MeshWeaveSpec.BOUNDARY_2, "经纬交叉起底，固定筛心"),
    BIANMU(3, "编目", MeshWeaveSpec.BOUNDARY_2, MeshWeaveSpec.BOUNDARY_3, "逐目编结，控制孔距"),
    SHANGKUANG(4, "上框", MeshWeaveSpec.BOUNDARY_3, MeshWeaveSpec.BOUNDARY_4, "套入筛框，绷平筛面"),
    XIUBIAN(5, "修边", MeshWeaveSpec.BOUNDARY_4, 1e9, "修齐毛边，收口定型");

    /** 落阶判定：首阶含下界，其余阶下界开、上界闭；边界值因此归低阶。 */
    fun contains(mesh: Double): Boolean =
        mesh > lowerExclusive && mesh <= upperInclusive

    /** 是否恰压边界：用于统计边界归属批次，复核写死口径。 */
    fun hitsBoundary(mesh: Double): Boolean =
        mesh == lowerExclusive || mesh == upperInclusive
}

/** 分阶结果：工序、错误码、边界标记与区间上下限并存。 */
data class MeshWeaveResult(
    val input: MeshWeaveInput,
    val err: MeshWeaveErr,
    val stage: MeshWeaveStage?,
    val lowerBound: Double,
    val upperBound: Double,
    val onBoundary: Boolean,
    val laborMinutes: Double
) {
    /** 有效标记：仅错误码 OK 且工序非空时可流转到下一道。 */
    val isValid: Boolean get() = err == MeshWeaveErr.OK && stage != null

    /** 工序顺序号：非法结果回落 0，便于排序与缺口检查。 */
    val stageOrder: Int get() = stage?.order ?: 0
}
