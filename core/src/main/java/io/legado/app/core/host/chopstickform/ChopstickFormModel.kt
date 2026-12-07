package io.legado.app.core.host.chopstickform

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 筷身形制注记模型。
 *
 * 口径：输入筷长、头径（粗端/握持端）、尾径（细端/夹取端），
 * 推算握持区长度、单双筷耗料、截面积递减率，并补充周长、锥度、净重等工艺派生量。
 * 适用条件：仅做筷作工艺注记，不接竹编、竹刻、斗笠、草编等其它工艺包。
 * 设计约束：任何越界入参都返回错误码，不抛异常；所有除法先判分母，禁除零。
 */

/** 形制校验结果码。用枚举而非异常，是为了让上层在空数据、坏数据下也能走确定分支。 */
enum class FormCode {
    /** 全部参数在工艺区间内，计算有效。 */
    OK,

    /** 筷长落在 [LENGTH_MIN, LENGTH_MAX] 之外。 */
    ERR_LENGTH,

    /** 头径落在 [HEAD_MIN, HEAD_MAX] 之外。 */
    ERR_HEAD,

    /** 尾径落在 [TAIL_MIN, HEAD] 之外（含尾径大于头径）。 */
    ERR_TAIL,

    /** 任一参数为 NaN，无法参与数值计算。 */
    ERR_NAN
}

/** 原始入参。数值单位均为毫米（体积为立方毫米，质量为克）。 */
data class ChopstickFormInput(
    val lengthMm: Double,
    val headMm: Double,
    val tailMm: Double
)

/** 计算结果。code 非 OK 时，派生量按零值落位，保证上层拿到的永远是确定对象。 */
data class ChopstickFormResult(
    val code: FormCode,
    val lengthMm: Double,
    val headMm: Double,
    val tailMm: Double,
    /** 握持区长度：筷首起算的发力段长度。 */
    val gripLengthMm: Double,
    /** 单根筷料体积（圆台体积）。 */
    val singleVolumeMm3: Double,
    /** 一双两根筷料体积。 */
    val pairVolumeMm3: Double,
    /** 截面积递减率：(头截面 - 尾截面) / 头截面，落在 [0,1]。 */
    val taperRate: Double,
    /** 头尾径差（mm）：粗端与细端的直径落差。 */
    val diameterDropMm: Double,
    /** 头端周长（mm）。 */
    val headCircumferenceMm: Double,
    /** 尾端周长（mm）。 */
    val tailCircumferenceMm: Double,
    /** 长径比：筷长与头径之比，反映筷身修长程度。 */
    val lengthToDiameterRatio: Double,
    /** 近似锥度角（度）：半锥角，按直径落差相对筷长的正切估算。 */
    val taperAngleDeg: Double,
    /** 单根净重估算（g），按竹材密度折算。 */
    val singleMassG: Double,
    /** 一双净重估算（g）。 */
    val pairMassG: Double,
    /** 人类可读的判定说明，便于注记落盘。 */
    val message: String
)

/** 形制常量。区间取自常见民用竹筷规格，注记口径内不再向外暴露可调参数。 */
object ChopstickFormSpec {
    /** 筷长下限（mm）：低于此值短于成人指掌，握持不成立。 */
    const val LENGTH_MIN = 180.0

    /** 筷长上限（mm）：高于此值属工艺摆件，不再按实用筷注记。 */
    const val LENGTH_MAX = 300.0

    /** 头径下限（mm）：粗端低于此值捏握打滑。 */
    const val HEAD_MIN = 3.0

    /** 头径上限（mm）：粗端高于此值过粗，不成筷形。 */
    const val HEAD_MAX = 8.0

    /** 尾径下限（mm）：细端低于此值易断，工艺上不予采用。 */
    const val TAIL_MIN = 1.0

    /** 握持区占筷长比例：成人持筷发力点约在粗端三成处，过长夹取不稳，过短捏握打滑。 */
    const val GRIP_RATIO = 0.30

    /** 竹材平均密度（g/cm³）：毛竹气干密度常见区间中值，用于净重估算而非称重依据。 */
    const val BAMBOO_DENSITY = 0.78

    /** 立方毫米转立方厘米的换算系数：1 cm³ = 1000 mm³。 */
    const val MM3_PER_CM3 = 1000.0

    /** 弧度转角度系数。 */
    const val DEG_PER_RAD = 180.0 / PI
}

/**
 * 纯计算与校验逻辑，不持有状态，便于单测逐函数对照。
 */
object ChopstickFormModel {

    /**
     * 校验入参是否落在工艺区间。
     * 顺序：先查 NaN（NaN 参与比较恒为 false，必须单独拦），再依次查长、头、尾。
     * 任一环节失败即返回对应错误码，不再继续派生计算。
     */
    fun validate(input: ChopstickFormInput): FormCode {
        if (input.lengthMm.isNaN() || input.headMm.isNaN() || input.tailMm.isNaN()) {
            return FormCode.ERR_NAN
        }
        if (input.lengthMm < ChopstickFormSpec.LENGTH_MIN ||
            input.lengthMm > ChopstickFormSpec.LENGTH_MAX
        ) {
            return FormCode.ERR_LENGTH
        }
        if (input.headMm < ChopstickFormSpec.HEAD_MIN ||
            input.headMm > ChopstickFormSpec.HEAD_MAX
        ) {
            return FormCode.ERR_HEAD
        }
        if (input.tailMm < ChopstickFormSpec.TAIL_MIN || input.tailMm > input.headMm) {
            return FormCode.ERR_TAIL
        }
        return FormCode.OK
    }

    /**
     * 握持区长度 = 筷长 × 握持比例。
     * 适用条件：仅在 validate 通过后调用；比例为工艺经验值，不随头尾径微调。
     */
    fun gripLength(lengthMm: Double): Double {
        return lengthMm * ChopstickFormSpec.GRIP_RATIO
    }

    /**
     * 单根圆台体积：V = πh/12 × (D² + Dd + d²)。
     * 为什么用圆台公式：筷身沿长轴直径线性收窄，横截面近似圆台而非圆柱；
     * 圆柱估料会在细端方向系统性偏大。
     * 防除零/防非正：高与头径非正直接返回 0，避免 NaN 与负体积流入汇总。
     */
    fun singleVolume(lengthMm: Double, headMm: Double, tailMm: Double): Double {
        if (lengthMm <= 0.0 || headMm <= 0.0) {
            return 0.0
        }
        val d = tailMm.coerceAtLeast(0.0)
        val headSq = headMm.pow(2)
        val cross = headMm * d
        val tailSq = d.pow(2)
        return PI * lengthMm / 12.0 * (headSq + cross + tailSq)
    }

    /** 一双体积即两根等长圆台之和；单根为零时双根亦为零，保持口径一致。 */
    fun pairVolume(singleMm3: Double): Double {
        return singleMm3 * 2.0
    }

    /**
     * 截面积递减率 = 1 - (尾径/头径)²。
     * 截面积与直径平方成正比，故递减率按直径平方比推算，而非直径线性比。
     * 防除零：头径非正返回 0；结果钳回 [0,1]，防止尾径略大时出现负值。
     */
    fun taperRate(headMm: Double, tailMm: Double): Double {
        if (headMm <= 0.0) {
            return 0.0
        }
        val ratio = tailMm / headMm
        val raw = 1.0 - ratio.pow(2)
        return raw.coerceIn(0.0, 1.0)
    }

    /** 头尾径差：粗端减细端；校验通过后非负。 */
    fun diameterDrop(headMm: Double, tailMm: Double): Double {
        return (headMm - tailMm).coerceAtLeast(0.0)
    }

    /** 圆周长 = π × 直径；直径非正返回 0，避免负周长。 */
    fun circumference(diameterMm: Double): Double {
        if (diameterMm <= 0.0) {
            return 0.0
        }
        return PI * diameterMm
    }

    /**
     * 长径比 = 筷长 / 头径。
     * 防除零：头径非正返回 0；比值越大筷身越修长。
     */
    fun lengthToDiameterRatio(lengthMm: Double, headMm: Double): Double {
        if (headMm <= 0.0) {
            return 0.0
        }
        return lengthMm / headMm
    }

    /**
     * 近似半锥角：tan θ = (头径 - 尾径) / 2 / 筷长。
     * 为什么取半径差：锥度相对轴线对称收窄，单边收窄量是直径落差的一半；
     * 角度仅作工艺注记，不替代专业锥度仪测量。
     * 防除零：筷长非正返回 0。
     */
    fun taperAngleDeg(lengthMm: Double, headMm: Double, tailMm: Double): Double {
        if (lengthMm <= 0.0 || headMm <= 0.0) {
            return 0.0
        }
        val halfDrop = (headMm - tailMm).coerceAtLeast(0.0) / 2.0
        val rad = atan(halfDrop / lengthMm)
        return rad * ChopstickFormSpec.DEG_PER_RAD
    }

    /**
     * 单根净重：体积 mm³ 先折成 cm³，再乘竹材密度。
     * 为什么单独估算：耗料按体积算，净重按质量算，采购与手感口径不同。
     */
    fun singleMass(singleVolumeMm3: Double): Double {
        val cm3 = singleVolumeMm3 / ChopstickFormSpec.MM3_PER_CM3
        return cm3 * ChopstickFormSpec.BAMBOO_DENSITY
    }

    /** 一双净重为两根之和。 */
    fun pairMass(singleMassG: Double): Double {
        return singleMassG * 2.0
    }

    /** 估算值取整到 0.1 g，便于注记展示；不参与后续累加运算。 */
    fun roundMass(massG: Double): Double {
        return (massG * 10.0).roundToInt() / 10.0
    }

    /** 错误码对应的注记说明，集中在此避免上层散落文案。 */
    fun messageFor(code: FormCode): String {
        return when (code) {
            FormCode.OK -> "形制在工艺区间内"
            FormCode.ERR_LENGTH -> "筷长越界"
            FormCode.ERR_HEAD -> "头径越界"
            FormCode.ERR_TAIL -> "尾径越界或粗细节序颠倒"
            FormCode.ERR_NAN -> "参数含非数值"
        }
    }
}
