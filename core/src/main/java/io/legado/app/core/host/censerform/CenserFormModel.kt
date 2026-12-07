package io.legado.app.core.host.censerform

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 炉形口径的错误码。
 * 为什么用枚举而不是抛异常：炉形参数来自用户手填或旧档回读，越界是常态；
 * 调用方需要拿到确定对象并按码分支处理，抛异常会把兜底责任推回 UI 层。
 */
enum class CenserFormError {
    OK,             // 输入合法，三项指标均已算出
    ERR_VOLUME,     // 炉膛容积非正、为 NaN 或为无穷，几何基准不存在
    ERR_DIA,        // 开孔孔径非正或非法，单孔面积无意义
    ERR_HOLES,      // 孔数为负，计数不可信
    ERR_OVERFLOW    // 算出的几何量超出安全量级，结果不可直接采用
}

/**
 * 通风档位：按通风比相对基准的偏离程度分三档。
 * 为什么分档：连续比值不便于上层展示与规则匹配，三档把量级翻译成可解释的语义。
 */
enum class VentBand {
    WEAK,       // 通风偏弱，供氧不足
    MODERATE,   // 通风适中，贴近设计基准
    STRONG      // 通风偏强，供氧过足
}

/**
 * 燃速档位：按修正倍率偏离基准的程度分三档。
 * 档位与倍率区间一一对应，判定只依赖数值，不依赖历史调用。
 */
enum class BurnBand {
    SLOW,       // 燃速偏慢
    STEADY,     // 燃速平稳
    FAST        // 燃速偏快
}

/**
 * 炉形输入。
 * volume 为炉膛容积（立方厘米）；holeDiameter 为单孔直径（厘米）；holeCount 为炉盖孔数。
 * 为什么不在这里做校验：模型只承载数据，校验集中在 Host，便于统计错误码分布。
 */
data class CenserFormInput(
    val volume: Double,
    val holeDiameter: Double,
    val holeCount: Int
)

/**
 * 炉形输出。
 * ventilationRatio 通风比：开孔总面积相对炉膛等效截面的比值；
 * burnSpeedFactor 燃速修正：相对基准燃速的倍率，被夹在上下限之间；
 * spreadRadius 散香半径：香气在静态空气中可散布的等效半径（厘米）；
 * section 等效截面、holeArea 单孔面积、totalArea 开孔总面积为中间量，便于复核公式；
 * ventBand / burnBand 为语义档位；issues 记录命中的问题说明，正常时为空表。
 * errorCode 非 OK 时，数值列取安全缺省，调用方不应把缺省当实测值。
 */
data class CenserFormOutput(
    val ventilationRatio: Double,
    val burnSpeedFactor: Double,
    val spreadRadius: Double,
    val section: Double,
    val holeArea: Double,
    val totalArea: Double,
    val ventBand: VentBand,
    val burnBand: BurnBand,
    val issues: List<String>,
    val errorCode: CenserFormError
)

/** 常量集中在此，避免魔法数散落在 Host；每个阈值都注明用途与适用条件。 */
internal object CenserFormConst {
    /** 通风比基准：与设计等径的炉体取 1，便于把比值换算成偏离基准的程度。 */
    const val VENT_BASE = 1.0

    /** 燃速修正基准：供氧适中时不偏快也不偏慢，倍率取 1。 */
    const val BURN_BASE = 1.0

    /** 供氧不足时下压燃速的下限，防止通风比趋近零时把燃速算成零。 */
    const val BURN_MIN = 0.6

    /** 供氧过足时上抬燃速的上限，防止通风比过大把燃速拉成发散值。 */
    const val BURN_MAX = 1.8

    /** 通风比对燃速修正的灵敏度系数：比值每偏离基准一档，倍率随之线性调整；
     *  取 0.45 使通风比趋零时线性值跌破下限，真正触发夹断，而不是空设下限。 */
    const val VENT_SENS = 0.45

    /** 散香半径相对炉体等效线度的比例系数，静态散香只取炉体尺度的一部分。 */
    const val RADIUS_COEF = 0.55

    /** 非法容积回退到的安全缺省，只用于让输出对象保持非空，不代表真实炉体。 */
    const val VOLUME_SAFE = 1.0

    /** 非法孔径回退到的安全缺省。 */
    const val DIA_SAFE = 1.0

    /** 非法孔数回退到的安全缺省。 */
    const val HOLES_SAFE = 1

    /** 散香半径下限：通风极弱时半径也不归零，保留可感知的最小散香范围。 */
    const val RADIUS_FLOOR = 0.05

    /** 几何量安全量级：通风比或半径超过该量级判为 ERR_OVERFLOW。 */
    const val HUGE = 1.0e15

    /** 通风偏弱上界：低于该比值判 WEAK。 */
    const val VENT_WEAK_MAX = 0.7

    /** 通风偏强下界：高于该比值判 STRONG，中段为 MODERATE。 */
    const val VENT_STRONG_MIN = 1.3

    /** 燃速偏慢上界：倍率低于该值判 SLOW。 */
    const val BURN_SLOW_MAX = 0.85

    /** 燃速偏快下界：倍率高于该值判 FAST，中段为 STEADY。 */
    const val BURN_FAST_MIN = 1.15
}

/** 纯几何计算集中在此对象内，Host 只负责校验、调用与统计，便于单测逐段核对。 */
internal object CenserFormMath {

    /** 有限且为正才视为合法度量；NaN、无穷、零与负数一律不进几何公式。 */
    fun isValidMeasure(x: Double): Boolean = x.isFinite() && x > 0.0

    /**
     * 炉膛等效截面：把容积按等径球折算成 V^(2/3)。
     * 为什么不用圆面积公式：炉形轮廓未知，等径折算只取线度量级，作为通风比的分母足够稳。
     */
    fun effectiveSection(volume: Double): Double = volume.pow(2.0 / 3.0)

    /** 单孔面积：圆面积 π(d/2)²；孔径已由 Host 校验为正有限。 */
    fun singleHoleArea(diameter: Double): Double = PI * (diameter / 2.0).pow(2.0)

    /** 通风比：开孔总面积除以等效截面；截面为正有限时比值才有可比性。 */
    fun ventilationRatio(totalArea: Double, section: Double): Double = totalArea / section

    /**
     * 燃速修正倍率：以基准倍率为中轴，按通风比偏离基准的程度线性外推，再夹回上下限。
     * 为什么要夹断：通风比极端时线性外推会发散，夹断保证倍率始终落在可解释区间。
     */
    fun burnSpeedFactor(ratio: Double): Double {
        val raw = CenserFormConst.BURN_BASE + CenserFormConst.VENT_SENS * (ratio - CenserFormConst.VENT_BASE)
        return raw.coerceIn(CenserFormConst.BURN_MIN, CenserFormConst.BURN_MAX)
    }

    /**
     * 散香半径：炉体等效线度乘比例系数，再随燃速修正开方放大；下限兜底不归零。
     * 为什么用平方根而非线性放大：燃速对扩散的影响随时间累积，开方体现边际递减。
     */
    fun spreadRadius(volume: Double, factor: Double, ratio: Double): Double {
        val line = volume.pow(1.0 / 3.0)
        val shaped = CenserFormConst.RADIUS_COEF * line * sqrt(factor.coerceAtLeast(0.0))
        val vented = shaped * (1.0 + ratio.coerceAtLeast(0.0))
        return vented.coerceAtLeast(CenserFormConst.RADIUS_FLOOR)
    }

    /** 通风档位判定：阈值区间写死，边界值归入中段，避免弱强两档在边界争抢。 */
    fun classifyVent(ratio: Double): VentBand = when {
        ratio < CenserFormConst.VENT_WEAK_MAX -> VentBand.WEAK
        ratio > CenserFormConst.VENT_STRONG_MIN -> VentBand.STRONG
        else -> VentBand.MODERATE
    }

    /** 燃速档位判定：倍率中段为平稳，两侧分别偏慢与偏快。 */
    fun classifyBurn(factor: Double): BurnBand = when {
        factor < CenserFormConst.BURN_SLOW_MAX -> BurnBand.SLOW
        factor > CenserFormConst.BURN_FAST_MIN -> BurnBand.FAST
        else -> BurnBand.STEADY
    }

    /** 把错误码翻译成可读问题说明；正常码返回空表，由 Host 汇总进 issues。 */
    fun describe(code: CenserFormError): String = when (code) {
        CenserFormError.OK -> ""
        CenserFormError.ERR_VOLUME -> "炉膛容积非正或非法，几何基准不存在"
        CenserFormError.ERR_DIA -> "开孔孔径非正或非法，单孔面积无意义"
        CenserFormError.ERR_HOLES -> "孔数为负，计数不可信"
        CenserFormError.ERR_OVERFLOW -> "几何量超出安全量级，结果不可直接采用"
    }
}
