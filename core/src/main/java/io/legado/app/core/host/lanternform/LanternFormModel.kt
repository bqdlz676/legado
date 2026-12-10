package io.legado.app.core.host.lanternform

import kotlin.math.PI
import kotlin.math.sin

/**
 * 灯筐形制注记（lanternform）：只做灯笼扎糊工艺里的形制推算，
 * 绕开灯烛、油纸伞、风筝、绢花等相邻工艺包，不引用它们的口径。
 *
 * 几何口径：把灯筐近似为一个 n 面棱柱——
 * 侧面由 n 块矩形灯面围合，上下口为 n 边形收口；
 * 这样既保留竹篾扎架的肋/箍结构，又能糊纸面积与透光通量闭式估算。
 */

/** 骨架径下限（cm）：低于此值视为极微，竹篾无法成筐。 */
const val FORM_MIN_DIAMETER = 1.0

/** 骨架径上限（cm）：超过此值视为极巨，超出本包工艺标定范围。 */
const val FORM_MAX_DIAMETER = 200.0

/** 灯高下限（cm）：灯高与骨架径同量级标定，避免细高不成筐。 */
const val FORM_MIN_HEIGHT = 1.0

/** 灯高上限（cm）：与骨架径上限对称取三百，便于兜底判定。 */
const val FORM_MAX_HEIGHT = 300.0

/** 灯面数下限：三面才能围成稳定多面体，两面只是一片平面。 */
const val FORM_MIN_FACES = 3

/** 灯面数上限：面数过多则单瓣过窄，糊纸易破，工艺上不再细分。 */
const val FORM_MAX_FACES = 24

/** 腰箍道数：上、中、下三道箍把竖肋稳住，扎架惯例取三。 */
const val FORM_HOOP_COUNT = 3

/** 纸面基准透光率：糊纸按半透棉纸标定，通量估计只作相对量级。 */
const val FORM_PAPER_TRANSMITTANCE = 0.62

/** 错误码：入参合法。 */
const val FORM_CODE_OK = 0

/** 错误码：骨架径越界（含零、负、极巨、极微）。 */
const val FORM_CODE_DIAMETER = 1

/** 错误码：灯高越界（含负、极巨、极微）。 */
const val FORM_CODE_HEIGHT = 2

/** 错误码：灯面数越界（不足三面或超出二十四面）。 */
const val FORM_CODE_FACES = 3

/** 错误码：出现 NaN / 无穷大等非有限值，无法参与几何推算。 */
const val FORM_CODE_NON_FINITE = 4

/**
 * 形制输入：骨架径 diameter（cm）、灯高 height（cm）、灯面数 faces。
 * 数值一律用 Double 承载，面数用 Int；合法性由 Host 层判定，模型不抛异常。
 */
data class LanternFormInput(
    val diameter: Double,
    val height: Double,
    val faces: Int
)

/**
 * 形制推算结果：所有派生量都在 Host 层闭式算好，Stats 层只做汇总。
 *
 * @param ok 是否通过校验；false 时派生量回落为 0，errorCode 标明首条越界原因。
 * @param errorCode 取 FORM_CODE_* 常量，0 为合法。
 * @param bambooLength 竹篾总长（cm）：竖肋 + 腰箍 + 上下口弦长之和。
 * @param paperArea 糊纸面积（cm²）：侧面积 + 上下收口多边形面积。
 * @param fluxEstimate 透光通量估计（相对单位）：糊纸面积乘基准透光率。
 * @param chord 上口单根弦长（cm），留作复核竹篾与收口面积的中间量。
 * @param input 原样回带入参，便于追溯是哪一组参数算出的结果。
 */
data class LanternFormResult(
    val ok: Boolean,
    val errorCode: Int,
    val bambooLength: Double,
    val paperArea: Double,
    val fluxEstimate: Double,
    val chord: Double,
    val input: LanternFormInput
) {
    companion object {
        /** 非法入参统一回落对象：派生量全零，不抛异常、不返回 null。 */
        fun invalid(input: LanternFormInput, errorCode: Int): LanternFormResult {
            return LanternFormResult(
                ok = false,
                errorCode = errorCode,
                bambooLength = 0.0,
                paperArea = 0.0,
                fluxEstimate = 0.0,
                chord = 0.0,
                input = input
            )
        }
    }
}

/**
 * 单瓣弦长：正 n 边形边长 = 直径 × sin(π / n)。
 * 单独抽出是因为竹篾收口与收口面积两处都要用，口径必须一致。
 * 前提：faces 已通过合法性校验（≥3），π/faces 不会除零。
 */
fun chordOf(diameter: Double, faces: Int): Double {
    return diameter * sin(PI / faces)
}

/** 小型灯筐高径比上限：高不足径的 1.2 倍视为矮筐。 */
const val GRADE_SLENDER_SMALL = 1.2

/** 大型灯筐高径比下限：高超过径的 2.5 倍视为高挑筐。 */
const val GRADE_SLENDER_LARGE = 2.5

/**
 * 形制体量分级：按高径比划分，只作工艺选型参考，不参与用料计算。
 * SMALL 矮筐稳当，MEDIUM 常规，LARGE 高挑易晃。
 */
enum class FormGrade(val label: String) {
    SMALL("矮筐"),
    MEDIUM("常规筐"),
    LARGE("高挑筐");

    companion object {
        /** 按高径比反查分级；比值先判负，负高在 Host 层已拦下，这里兜底 SMALL。 */
        fun ofSlenderness(ratio: Double): FormGrade = when {
            ratio < GRADE_SLENDER_SMALL -> SMALL
            ratio > GRADE_SLENDER_LARGE -> LARGE
            else -> MEDIUM
        }
    }
}

/**
 * 单瓣几何量：把整筐尺寸拆到一块灯面上，便于下料与糊纸排版。
 *
 * @param faceWidth 单瓣面宽（cm）：中径周长除以面数。
 * @param faceArea 单瓣糊纸面积（cm²）：侧面积除以面数。
 * @param rimPerimeter 上口收口周长（cm）：面数 × 弦长。
 * @param slenderness 高径比：灯高 / 骨架径，衡量筐体修长程度。
 * @param grade 体量分级。
 */
data class FormGeometry(
    val faceWidth: Double,
    val faceArea: Double,
    val rimPerimeter: Double,
    val slenderness: Double,
    val grade: FormGrade
)

/**
 * 竹篾下料清单：按肋、箍、收口三类分列根数与长度。
 * 根数用于备料点清，长度用于篾条裁切，两类口径不混。
 */
data class FormRecipe(
    val ribCount: Int,
    val hoopCount: Int,
    val rimCount: Int,
    val ribLength: Double,
    val hoopLength: Double,
    val rimLength: Double
) {
    /** 篾条总根数：肋 + 箍 + 收口，备料时点这个数。 */
    fun stripCount(): Int = ribCount + hoopCount + rimCount
}

/** 错误码到说明文案的对照，对外报障时直接取用，不在调用方拼字符串。 */
val FORM_ERROR_MESSAGES: Map<Int, String> = mapOf(
    FORM_CODE_OK to "形制合法",
    FORM_CODE_DIAMETER to "骨架径越界",
    FORM_CODE_HEIGHT to "灯高越界",
    FORM_CODE_FACES to "灯面数越界",
    FORM_CODE_NON_FINITE to "存在非有限数值"
)
