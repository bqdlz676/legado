package io.legado.app.core.host.kiteframeform

import kotlin.math.PI
import kotlin.math.sin

/**
 * 骨架形制推算的执行层。
 *
 * 计算口径（纸鸢扎制·受风量注记）：
 * 1. 名义翼面面积按翼展 × 平均弦长估算；平均弦长按骨数在翼展方向上分摊。
 * 2. 受风面积 = 名义面积 × sin(迎风角)，sin 项是风在翼面法向上的垂直分量。
 * 3. 需纸面积 = 名义面积 × 折边余量系数；提线长度按翼展倍数并随迎风角微调。
 *
 * 为什么把校验放在计算之前：任何一步除零或 NaN 都会让下游面积失去物理意义，
 * 所以先把入参逐道拦下，失败路径恒返回 0 值结果，不抛异常。
 */
class FormHost {

    /** 平均弦长占翼展的基准比例：传统沙燕类风筝平均弦长约为翼展 0.3–0.6，取中值 0.55。 */
    private val chordRatio = 0.55

    /** 糊面用纸余量系数：周边折边、裱糊搭口约占 8%，故用纸面积为翼面的 1.08 倍。 */
    private val paperMargin = 1.08

    /** 提线长度基准倍数：上身提线通常为翼展的 1.35 倍左右，保证提点在翼面重心前上方。 */
    private val lineBase = 1.35

    /** 迎风角对提线长度的加成：角越大受风越足，提线相应放长以稳住姿态，上限加成 0.25 倍。 */
    private val lineAngleBonus = 0.25

    /**
     * 单条形制推算。
     * 校验顺序刻意固定：先查 NaN（NaN 与任何数比较都为 false，排在最前才不会漏），
     * 再查翼展、骨数、迎风角；骨数校验放在一切除法之前，杜绝除零。
     */
    fun assess(params: FormParams): FormResult {
        if (params.wingspanM.isNaN() || params.angleDeg.isNaN()) {
            return FormResult.fail(FORM_CODE_NAN, "翼展或迎风角为 NaN，无法推算", params)
        }
        if (params.wingspanM < FORM_WINGSPAN_MIN || params.wingspanM > FORM_WINGSPAN_MAX) {
            return FormResult.fail(FORM_CODE_WINGSPAN, "翼展超出 ${FORM_WINGSPAN_MIN}–${FORM_WINGSPAN_MAX} 米区间", params)
        }
        if (params.ribCount <= 0) {
            return FormResult.fail(FORM_CODE_RIB, "骨数必须为正整数，当前为 ${params.ribCount}", params)
        }
        if (params.angleDeg < FORM_ANGLE_MIN || params.angleDeg > FORM_ANGLE_MAX) {
            return FormResult.fail(FORM_CODE_ANGLE, "迎风角须在 ${FORM_ANGLE_MIN}–${FORM_ANGLE_MAX} 度之间", params)
        }

        val chord = chordLength(params.wingspanM, params.ribCount)
        val nominalArea = nominalArea(params.wingspanM, chord)
        val windFactor = sin(rad(params.angleDeg))
        val windArea = nominalArea * windFactor
        val paperArea = nominalArea * paperMargin
        val lineLength = params.wingspanM * (lineBase + lineAngleBonus * windFactor)
        return FormResult.success(params, windArea, paperArea, lineLength)
    }

    /**
     * 批量推算。逐条独立结算，单条非法不影响其他条；
     * 为什么不中途短路：工艺注记需要看到整批里哪些骨架不合格，逐条留痕比整体失败更有用。
     */
    fun assessAll(paramsList: List<FormParams>): List<FormResult> {
        val out = ArrayList<FormResult>(paramsList.size)
        for (p in paramsList) {
            out.add(assess(p))
        }
        return out
    }

    /**
     * 平均弦长：翼展 × 基准比例 / 骨数。
     * 骨数越多，单档翼面越窄，弦长随之下降；调用前已保证骨数为正，此处安全。
     */
    private fun chordLength(wingspanM: Double, ribCount: Int): Double {
        return wingspanM * chordRatio / ribCount
    }

    /** 名义翼面面积：翼展 × 平均弦长，近似矩形翼面，作为受风与用纸的共同基数。 */
    private fun nominalArea(wingspanM: Double, chord: Double): Double {
        return wingspanM * chord
    }

    /** 角度转弧度：三角函数只吃弧度，集中转换避免各处重复写 PI/180。 */
    private fun rad(angleDeg: Double): Double {
        return angleDeg * PI / 180.0
    }

    /**
     * 仅校验不推算，供上层做入参预检。
     * 返回错误码；[FORM_CODE_OK] 表示通过。纯函数，重复调用结果一致。
     */
    fun validate(params: FormParams): Int {
        return assess(params).code
    }

    /** 把迎风角换算成垂直受风系数（0–1），单独暴露便于工艺对照查值。 */
    fun windFactorOf(angleDeg: Double): Double {
        if (angleDeg.isNaN()) return 0.0
        return sin(rad(angleDeg.coerceIn(FORM_ANGLE_MIN, FORM_ANGLE_MAX)))
    }

    /**
     * 用纸量复核：给定名义翼面面积，反算糊面用纸面积。
     * 单独抽出是为了在改纸样余量系数时，只动一处口径。
     */
    fun paperAreaOf(nominalArea: Double): Double {
        if (nominalArea <= 0.0 || nominalArea.isNaN()) return 0.0
        return nominalArea * paperMargin
    }

    /** 提线长度复核：给定翼展与迎风角，返回提线参考长度。 */
    fun lineLengthOf(wingspanM: Double, angleDeg: Double): Double {
        if (wingspanM <= 0.0 || wingspanM.isNaN()) return 0.0
        val factor = windFactorOf(angleDeg)
        return wingspanM * (lineBase + lineAngleBonus * factor)
    }

    /** 合法翼展区间判断，供界面层预检复用；NaN 一律视为不合法。 */
    fun isWingspanInRange(wingspanM: Double): Boolean {
        if (wingspanM.isNaN()) return false
        return wingspanM >= FORM_WINGSPAN_MIN && wingspanM <= FORM_WINGSPAN_MAX
    }

    /** 合法迎风角判断；NaN 视为不合法。 */
    fun isAngleInRange(angleDeg: Double): Boolean {
        if (angleDeg.isNaN()) return false
        return angleDeg >= FORM_ANGLE_MIN && angleDeg <= FORM_ANGLE_MAX
    }

    /** 合法骨数判断：骨数必须是正整数，0 与负数都不能分摊弦长。 */
    fun isRibValid(ribCount: Int): Boolean {
        return ribCount > 0
    }

    /**
     * 单片用纸张数估算：需纸面积 / 单张纸面积。
     * 传统糊面常用约 0.16 平方米的熟宣单张；向上取整供备料，零输入回 0。
     */
    fun paperSheetsNeeded(paperArea: Double): Int {
        if (paperArea <= 0.0 || paperArea.isNaN()) return 0
        val sheet = 0.16
        return kotlin.math.ceil(paperArea / sheet).toInt()
    }

    /**
     * 双线提线总长：左右两根上身提线各取单次提线长度，合计为两倍。
     * 为什么单独算：备绳料时按双线总长下料，只算单根会少备一半。
     */
    fun twinLineLength(wingspanM: Double, angleDeg: Double): Double {
        return lineLengthOf(wingspanM, angleDeg) * 2.0
    }

    /** 骨数密度评级：每根竹骨承担的翼展宽度，越密骨架越稳；供工艺卡对照。 */
    fun ribDensity(wingspanM: Double, ribCount: Int): Double {
        if (!isRibValid(ribCount) || wingspanM <= 0.0) return 0.0
        return wingspanM / ribCount
    }

    /** 形制一句话描述：把关键数值拼成中文注记，不改计算口径。 */
    fun describe(params: FormParams): String {
        val r = assess(params)
        return "翼展${r.wingspanM}米 / 骨数${r.ribCount} / 迎风角${r.angleDeg}度，受风${"%.2f".format(r.windArea)}平方米"
    }
}
