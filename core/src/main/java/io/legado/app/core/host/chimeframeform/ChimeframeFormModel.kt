package io.legado.app.core.host.chimeframeform

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 乐悬架形测算结果模型。
 * 口径：悬架—音列阶—编悬量，本层只做制度注记与簿记，不接真实翻页与渲染。
 * 为什么模型不可变：Host 每算一次产出一份快照，Stats 只读取快照做汇总，
 * 三者职责切开后，复算与回源对照都不会互相污染状态。
 */
data class ChimeframeFormModel(
    val frameLengthMm: Double,
    val frameHeightMm: Double,
    val bellCount: Int,
    val perBellSpacingMm: Double,
    val frameStiffness: Double,
    val hangerFaceUtilization: Double,
    val errorCode: Int,
    val errorMessage: String
) {
    /** 有效与否只看错误码；派生量在错误态一律归零，避免下游拿到半截数。 */
    val isValid: Boolean
        get() = errorCode == 0

    companion object {
        // 错误码字典：0 正常；1 架长非法；2 架高非法；3 枚数非法；4 非有限数；5 超量程。
        const val CODE_OK = 0
        const val CODE_LENGTH_INVALID = 1
        const val CODE_HEIGHT_INVALID = 2
        const val CODE_COUNT_INVALID = 3
        const val CODE_NON_FINITE = 4
        const val CODE_OUT_OF_RANGE = 5

        // 单枚悬挂占位宽（毫米）：按编钟注记常量取 120，枚与枚之间另留均距空隙。
        const val BELL_BODY_WIDTH_MM = 120.0

        // 量程上限：超过即视为极巨输入，直接走错误码 5，不参与刚度放大。
        const val MAX_DIMENSION_MM = 1.0e7
        const val MAX_BELL_COUNT = 4096

        /** 错误态快照：派生量全部归零，字段类型不出现可空值，下游无需判空。 */
        fun failure(
            lengthMm: Double,
            heightMm: Double,
            bellCount: Int,
            code: Int,
            message: String
        ): ChimeframeFormModel = ChimeframeFormModel(
            frameLengthMm = lengthMm,
            frameHeightMm = heightMm,
            bellCount = bellCount,
            perBellSpacingMm = 0.0,
            frameStiffness = 0.0,
            hangerFaceUtilization = 0.0,
            errorCode = code,
            errorMessage = message
        )
    }
}

/**
 * 架形派生量的纯函数计算器。
 * 为什么抽成顶层对象：公式可被 Host 与单测直接复算，不依赖对象状态，保证幂等。
 */
object ChimeframeFormMath {

    /** 单枚均距：架长在枚数上均分；枚数已由 Host 校验为正整数。 */
    fun spacing(lengthMm: Double, bellCount: Int): Double = lengthMm / bellCount

    /**
     * 架体刚度：借用简支梁的定性关系——截面惯性矩随架高三次方增长，
     * 跨度越大挠度越大，故以 (架高/架长) 的三次方为骨架；挂钟枚数越多，
     * 单点挂重被分散，刚度折减按 count/(count+4) 趋近 1。结果截断到 [0,1]。
     * 适用条件：架长、架高均为正有限数；只做注记估值，不做结构力学设计。
     */
    fun stiffness(lengthMm: Double, heightMm: Double, bellCount: Int): Double {
        val ratio = heightMm / lengthMm
        val dispersion = bellCount.toDouble() / (bellCount + 4.0)
        val raw = ratio.pow(3.0) * dispersion
        return min(1.0, max(0.0, raw))
    }

    /**
     * 悬挂面利用率：枚数×单枚占位宽，除以架长；截断到 [0,1]。
     * 为什么不按均距反推：均距含留隙，占位宽才是真正吃悬挂面的部分，
     * 两者口径分开，注记才不会把空隙也算成占用。
     */
    fun utilization(lengthMm: Double, bellCount: Int): Double {
        val occupied = bellCount * ChimeframeFormModel.BELL_BODY_WIDTH_MM
        val raw = occupied / lengthMm
        return min(1.0, max(0.0, raw))
    }

    /**
     * 均距留隙比：均距减去占位宽后的空隙占均距比例，供注记层判断排枚松紧。
     * 适用条件：枚数为正、架长为正；空隙为负说明占位已超架长，钳到 0。
     */
    fun clearanceRatio(lengthMm: Double, bellCount: Int): Double {
        val gap = spacing(lengthMm, bellCount) - ChimeframeFormModel.BELL_BODY_WIDTH_MM
        val raw = gap / spacing(lengthMm, bellCount)
        return min(1.0, max(0.0, raw))
    }

    /** 单枚空隙毫米数：均距扣掉占位宽；为负说明占位挤占留隙，记零备注。 */
    fun clearanceMm(lengthMm: Double, bellCount: Int): Double {
        val gap = spacing(lengthMm, bellCount) - ChimeframeFormModel.BELL_BODY_WIDTH_MM
        return max(0.0, gap)
    }

    /** 高跨比：架高除以架长，反映架体立面高挺程度；只做注记比值，不参与刚度公式。 */
    fun heightSpanRatio(lengthMm: Double, heightMm: Double): Double {
        if (lengthMm <= 0.0) {
            return 0.0
        }
        return (heightMm / lengthMm).coerceIn(0.0, 1.0)
    }
}

/**
 * 架形评级注记：在快照之上派生等级、比值与松紧评语。
 * 为什么单列：快照保留原始测算量，评级是二次解释，分开后复算评级不污染快照。
 */
data class ChimeframeAssess(
    val stiffnessGrade: Int,
    val heightSpanRatio: Double,
    val clearanceMm: Double,
    val clearanceRatio: Double,
    val comment: String
)

/** 评级纯函数：刚度三段定级，留隙两段评松紧。 */
object ChimeframeAssessMath {

    /** 刚度定级：1 偏柔、2 适中、3 偏刚；阈值写死，便于跨批次对照。 */
    fun gradeOf(stiffness: Double): Int = when {
        stiffness < 0.25 -> 1
        stiffness < 0.60 -> 2
        else -> 3
    }

    /** 留隙评语：空隙比低于两成偏密，高于六成偏疏，中间为适悬。 */
    fun commentOf(clearanceRatio: Double): String = when {
        clearanceRatio < 0.20 -> "留隙偏密，需防枚枚相摩"
        clearanceRatio > 0.60 -> "留隙偏疏，尚有排枚余地"
        else -> "留隙适中"
    }
}
