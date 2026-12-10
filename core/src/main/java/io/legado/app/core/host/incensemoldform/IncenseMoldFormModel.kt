package io.legado.app.core.host.incensemoldform

import kotlin.math.ceil
import kotlin.math.max

/**
 * 香篆模形制注记：只描述单枚篆模的几何输入与工艺换算结果，
 * 不触碰炉体、烟气、香灰等其他香事模块，也不承接篆刻雕刻相关口径。
 */

/** 错误码常量集中在此，Host 与 Stats 共用同一套编号，避免散落魔法数。 */
object MoldFormError {
    const val OK = 0
    const val ERR_DIAMETER = 1
    const val ERR_LENGTH = 2
    const val ERR_WIDTH = 3
    const val ERR_NONFINITE = 4
}

/** 形制边界与工艺常量：取值来自香篆实操的常见量程，注释说明每条的适用条件。 */
object MoldFormConst {
    // 篆径下限：小于 10 mm 的盘面容不下一条完整回旋槽线，压粉时无处着力。
    const val DIAMETER_MIN = 10.0
    // 篆径上限：超过 120 mm 盘面过大，灰面不易整平，走火易跑偏。
    const val DIAMETER_MAX = 120.0
    // 纹路总长下限：槽线必须长于 1 mm 才构成可燃烧的粉柱，零长与负长归兜底包处理。
    const val LENGTH_MIN = 1.0
    // 纹路总长上限：单篆槽线超过 600 mm 时灰面负载过重，中途熄火概率上升。
    const val LENGTH_MAX = 600.0
    // 槽宽下限：窄于 0.5 mm 的槽线粉柱太细，起模即断。
    const val WIDTH_MIN = 0.5
    // 槽宽上限：宽于 6.0 mm 槽内粉层太厚，外层烧尽内里仍生。
    const val WIDTH_MAX = 6.0
    // 香粉松堆密度 g/mm³：约 0.82 g/cm³，对应压实前填入槽内的蓬松状态。
    const val POWDER_DENSITY = 0.00082
    // 槽深随槽宽按 0.6 倍系数取形：槽越宽粉层越深，但深槽压不实，故另设上下限幅。
    const val DEPTH_RATIO = 0.6
    const val DEPTH_MIN = 0.8
    const val DEPTH_MAX = 2.0
    // 走火速率 mm/min：香粉沿槽线阴燃的经验均速，用于把槽线长度换算成燃香时长。
    const val BURN_SPEED = 0.9
    // 每段压实对应的槽线长度 mm：超过此长度需分段补压，避免远端粉层不实。
    const val PRESS_SEGMENT = 25.0
    // 粉量低于该克重视为称量误差，记为零，避免报表出现毫厘级噪声。
    const val POWDER_EPS = 0.01
}

/** 篆模几何输入：三个量均为工艺实测值，单位 mm，调用方负责给出有限数值。 */
data class MoldFormInput(
    val diameterMm: Double,
    val lineLengthMm: Double,
    val grooveWidthMm: Double
)

/** 形制换算结果：越界时 ok=false 并带错误码，数值字段给安全零值，绝不抛异常。 */
data class MoldFormResult(
    val ok: Boolean,
    val errorCode: Int,
    val errorMessage: String,
    val diameterMm: Double,
    val lineLengthMm: Double,
    val grooveWidthMm: Double,
    val powderGrams: Double,
    val burnMinutes: Double,
    val pressTimes: Int
) {
    companion object {
        // 非法结果统一走这里构造，保证错误分支的数值字段都是确定零值而非 NaN。
        fun fail(code: Int, message: String, input: MoldFormInput): MoldFormResult =
            MoldFormResult(
                ok = false,
                errorCode = code,
                errorMessage = message,
                diameterMm = input.diameterMm,
                lineLengthMm = input.lineLengthMm,
                grooveWidthMm = input.grooveWidthMm,
                powderGrams = 0.0,
                burnMinutes = 0.0,
                pressTimes = 0
            )
    }
}

/** 形制换算的纯函数工具：不持有状态，便于单测逐案核对。 */
object MoldFormMath {

    // 槽深取形：0.6 倍槽宽后限幅在 0.8–2.0 mm；槽宽本身已由 Host 校验为正，这里不再除零。
    fun grooveDepthMm(grooveWidthMm: Double): Double {
        val raw = MoldFormConst.DEPTH_RATIO * grooveWidthMm
        return max(MoldFormConst.DEPTH_MIN, Math.min(MoldFormConst.DEPTH_MAX, raw))
    }

    // 单篆用粉量：槽线体积（长×宽×深）乘松堆密度；体积非正或密度非正时返回零，杜绝负粉量。
    fun powderGrams(lineLengthMm: Double, grooveWidthMm: Double, depthMm: Double): Double {
        val volume = lineLengthMm * grooveWidthMm * depthMm
        if (volume <= 0.0 || MoldFormConst.POWDER_DENSITY <= 0.0) return 0.0
        val grams = volume * MoldFormConst.POWDER_DENSITY
        return if (grams < MoldFormConst.POWDER_EPS) 0.0 else grams
    }

    // 燃香时长：槽线长度除走火速率；速率为工艺常量且已为正，长度在 Host 层校验为正，
    // 此处再判一次分母兜底，保证任何调用路径都不会出现除零。
    fun burnMinutes(lineLengthMm: Double): Double {
        if (lineLengthMm <= 0.0 || MoldFormConst.BURN_SPEED <= 0.0) return 0.0
        return lineLengthMm / MoldFormConst.BURN_SPEED
    }

    // 需压次数：每 25 mm 一段向上取整；长度为零或负时记零次，不产生空压段。
    fun pressTimes(lineLengthMm: Double): Int {
        if (lineLengthMm <= 0.0) return 0
        return ceil(lineLengthMm / MoldFormConst.PRESS_SEGMENT).toInt()
    }

    // 盘面可容槽线长：直径乘 π 再乘 1.5 圈裕量估算，回旋盘香通常绕一到两圈。
    fun diskCapacityMm(diameterMm: Double): Double = Math.PI * diameterMm * 1.5

    // 槽线是否容得下：长度不超盘面容量即视为适配；直径非正时返回 false。
    fun fitsDisk(lineLengthMm: Double, diameterMm: Double): Boolean {
        if (diameterMm <= 0.0) return false
        return lineLengthMm <= diskCapacityMm(diameterMm)
    }

    // 单毫米槽线耗粉克数：比较两枚篆模粉柱厚薄；长度非正返回零。
    fun powderPerMm(lineLengthMm: Double, grams: Double): Double {
        if (lineLengthMm <= 0.0) return 0.0
        return grams / lineLengthMm
    }

    // 槽线投影面积 mm²：长乘宽，供灰面负载参考；任一维非正返回零。
    fun grooveAreaMm2(lineLengthMm: Double, grooveWidthMm: Double): Double {
        if (lineLengthMm <= 0.0 || grooveWidthMm <= 0.0) return 0.0
        return lineLengthMm * grooveWidthMm
    }
}

/** 形制检视结果：盘面适配、槽线粗细、纹路密度三类提示，不阻断换算。 */
data class MoldFormInspection(
    val fitsDisk: Boolean,
    val thinGroove: Boolean,
    val denseLine: Boolean,
    val warnings: List<String>
)

/** 两枚篆模对照：粉量比与燃时比，比值小于 1 表示前者更省粉或燃时更短。 */
data class FormCompare(
    val powderRatio: Double,
    val minutesRatio: Double,
    val powderWinner: String,
    val minutesWinner: String,
    val note: String
)
