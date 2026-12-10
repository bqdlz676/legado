package io.legado.app.core.host.millstoneform

import kotlin.math.PI

/**
 * 石磨凿制工艺注记：磨盘形制口径。
 *
 * 本包只做形制注记（盘面面积、齿沟容积、小时磨粉量的估算），不接 UI、不接数据库。
 * 所有入参先做有限值与边界校验，越界只返回错误码，绝不抛异常；
 * 所有除法的除数都在常量层保证为正，从根上杜绝除零。
 */

/** 错误码口径：0 为正常，其余按入参维度分别命名，便于上层定位是哪一项越界。 */
object FormError {
    const val OK = 0
    const val ERR_DIAMETER = 1
    const val ERR_DEPTH = 2
    const val ERR_RPM = 3
    const val ERR_NON_FINITE = 4
}

/** 形制常量：取值依据写在注释里，便于后续按实测石磨复校。 */
object FormConstants {
    /** 磨盘直径下限（cm）：小于此值已不构成可合盘的磨盘形制。 */
    const val DIAMETER_MIN_CM = 10.0

    /** 磨盘直径上限（cm）：超过此值民间人力/畜力石磨已无法校轴，估算不再外推。 */
    const val DIAMETER_MAX_CM = 500.0

    /** 磨齿深度下限（mm）：齿深低于此值无法形成稳定齿沟咬合。 */
    const val DEPTH_MIN_MM = 0.5

    /** 磨齿深度上限（mm）：齿过深易崩齿，且磨盘有效壁厚不允许。 */
    const val DEPTH_MAX_MM = 30.0

    /** 转速下限（转/分）：低于此值研磨基本不连续。 */
    const val RPM_MIN = 1.0

    /** 转速上限（转/分）：石磨接触承压受限，超出会显著发热打滑。 */
    const val RPM_MAX = 300.0

    /** 中心轴孔半径占盘半径比例：老式石磨轴孔约占直径一成以内，取 8% 留余量。 */
    const val HUB_RATIO = 0.08

    /** 放射沟槽条数按盘径折算：每 3 cm 盘径约一条沟槽。 */
    const val GROOVE_PER_CM = 1.0 / 3.0

    /** 沟槽条数兜底下限：小盘也至少保留此条数，保证齿沟分布均匀。 */
    const val GROOVE_MIN_COUNT = 8

    /** 单条沟宽与齿深的比值：齿沟截面近似矩形，宽深比取 1.2，防止沟窄积粉。 */
    const val GROOVE_WIDTH_RATIO = 1.2

    /** 每转料层厚度占齿深比例：齿深并非全部吃料，实际料层只占齿深约三成。 */
    const val LAYER_RATIO = 0.3

    /** 齿沟充填系数：料粒在沟内不可能填满，取 0.6 的经验充填率。 */
    const val PACK_FACTOR = 0.6

    /** 磨粉堆密度（g/cm³）：散粉堆积松散，取 0.7，用于把体积折算成质量。 */
    const val FLOUR_DENSITY_G_PER_CM3 = 0.7

    /** 毫米与厘米换算：齿深入参用 mm，盘面几何用 cm，统一在此换算。 */
    const val MM_PER_CM = 10.0
}

/** 磨盘尺寸档位：按盘径分小/中/大三档，供形制注记对照。 */
enum class FormSizeBand(
    val label: String,
    val minCm: Double,
    val maxCm: Double
) {
    /** 小盘：直径 0–40 cm，多为家用小磨。 */
    SMALL("小盘", 0.0, 40.0),

    /** 中盘：直径 40–80 cm，常用商用规格。 */
    MEDIUM("中盘", 40.0, 80.0),

    /** 大盘：直径 80 cm 及以上，畜力或水力大磨。 */
    LARGE("大盘", 80.0, Double.POSITIVE_INFINITY);

    /** 判断盘径是否落在本档；下界含、上界不含。 */
    fun contains(diameterCm: Double): Boolean {
        if (diameterCm < minCm) return false
        return maxCm.isInfinite() || diameterCm < maxCm
    }

    companion object {
        /** 按盘径取档位；越界值由 Host 先行拦截，此处只做分段。 */
        fun bandOf(diameterCm: Double): FormSizeBand? =
            entries.firstOrNull { it.contains(diameterCm) }
    }
}

/** 形制入参：直径 cm、齿深 mm、转速 转/分；字段均为非空 Double，非法值由 Host 判错。 */
data class FormInput(
    val diameterCm: Double,
    val toothDepthMm: Double,
    val rpm: Double
)

/**
 * 形制估算结果：面积、容积、小时磨粉量及关键中间几何量。
 * 中间量一并保留，便于注记复核每一步口径，不必反推 Host 内部计算。
 */
data class FormMeasure(
    val turnAreaCm2: Double,
    val grooveVolumeCm3: Double,
    val powderKgPerHour: Double,
    val hubRadiusCm: Double,
    val grooveCount: Int,
    val grooveWidthCm: Double,
    val layerThicknessCm: Double
)

/**
 * 形制判定结果。
 *
 * code 为 0 时 measure 非空；code 非 0 时 measure 恒为 null，message 写明越界维度，
 * 上层不得对 measure 做非空断言以外的解包，也不允许捕获 Host 抛出的异常。
 */
data class FormResult(
    val code: Int,
    val message: String,
    val input: FormInput,
    val measure: FormMeasure?
)

/** 几何与工艺换算的纯函数集中处：只做算术，不做边界判定，便于单测逐项核对。 */
object FormGeometry {

    /** 盘半径（cm）。 */
    fun radius(diameterCm: Double): Double = diameterCm / 2.0

    /** 中心轴孔半径（cm）：按盘半径的固定比例折算。 */
    fun hubRadius(diameterCm: Double): Double =
        radius(diameterCm) * FormConstants.HUB_RATIO

    /** 齿区环带宽度（cm）：盘半径减去轴孔半径。 */
    fun ringWidth(diameterCm: Double): Double =
        radius(diameterCm) - hubRadius(diameterCm)

    /** 盘面有效研磨面积：扣除中心轴孔后的环形齿区面积，单位 cm²。 */
    fun turnArea(diameterCm: Double): Double {
        val r = radius(diameterCm)
        val hub = hubRadius(diameterCm)
        return PI * (r * r - hub * hub)
    }

    /** 放射沟槽条数：盘径折算后兜底到最小条数，保证小盘沟槽不稀疏。 */
    fun grooveCount(diameterCm: Double): Int {
        val scaled = (diameterCm * FormConstants.GROOVE_PER_CM).toInt()
        return maxOf(FormConstants.GROOVE_MIN_COUNT, scaled)
    }

    /** 单条沟宽（cm）：按齿深与宽深比折算。 */
    fun grooveWidth(toothDepthMm: Double): Double {
        val depthCm = toothDepthMm / FormConstants.MM_PER_CM
        return depthCm * FormConstants.GROOVE_WIDTH_RATIO
    }

    /** 每转料层厚度（cm）：齿深乘以料层占比。 */
    fun layerThickness(toothDepthMm: Double): Double {
        val depthCm = toothDepthMm / FormConstants.MM_PER_CM
        return depthCm * FormConstants.LAYER_RATIO
    }

    /** 齿沟总容积：条数 × 单条沟截面（宽×深）× 沟槽径向长度，单位 cm³。 */
    fun grooveVolume(diameterCm: Double, toothDepthMm: Double): Double {
        val grooveLength = ringWidth(diameterCm)
        val depthCm = toothDepthMm / FormConstants.MM_PER_CM
        val grooveWidth = grooveWidth(toothDepthMm)
        val count = grooveCount(diameterCm)
        return count * grooveWidth * depthCm * grooveLength
    }

    /**
     * 每小时磨粉量：单转体积（面积×料层厚×充填系数）× 每小时转数 × 堆密度。
     * 除数只来自常量密度，已保证为正；转速为正由 Host 边界校验先行拦截。
     */
    fun powderKgPerHour(
        diameterCm: Double,
        toothDepthMm: Double,
        rpm: Double
    ): Double {
        val area = turnArea(diameterCm)
        val layerCm = layerThickness(toothDepthMm)
        val perTurnCm3 = area * layerCm * FormConstants.PACK_FACTOR
        val perHourCm3 = perTurnCm3 * rpm * 60.0
        val density = FormConstants.FLOUR_DENSITY_G_PER_CM3
        return perHourCm3 * density / 1000.0
    }
}
