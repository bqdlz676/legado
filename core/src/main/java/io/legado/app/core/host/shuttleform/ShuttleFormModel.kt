package io.legado.app.core.host.shuttleform

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.toDegrees

/**
 * 梭身形制注记：输入梭长/梭宽/膛径，推算膛容积、可容纬纱长度与两端锥度。
 * 为什么单独成包：形制是梭子制作的第一道量度，与掏膛分阶、双权重排序、兜底解耦，包间互不 import。
 */

/** 形制参数的合法区间，取自传统木梭常见尺寸（毫米）；越界走错误码，不靠抛异常上报。 */
object ShuttleFormBounds {
    const val MIN_LENGTH_MM = 60.0
    const val MAX_LENGTH_MM = 220.0
    const val MIN_WIDTH_MM = 12.0
    const val MAX_WIDTH_MM = 40.0
    const val MIN_BORE_MM = 3.0
    const val MAX_BORE_MM = 22.0

    /** 默认纬纱直径（毫米）；容纬长度按纱线截面折算，缺省取细纬 0.5mm。 */
    const val DEFAULT_YARN_DIAMETER_MM = 0.5

    /** 两端锥区各占梭长的比例：锥区只做导向不存纬，不计入膛容，避免把端部尖细段误算成直膛。 */
    const val TAPER_ZONE_RATIO = 0.12

    /** 纱径下限：比膛径最小档还细，防止把纱径设成零或负数造成除零。 */
    const val MIN_YARN_DIAMETER_MM = 0.05
}

/** 错误码枚举：越界与非法入参一律走枚举码，调用方按码分支，禁止靠异常做控制流。 */
enum class FormErrorCode {
    OK,
    ERR_NAN,
    ERR_LENGTH,
    ERR_WIDTH,
    ERR_BORE,
    ERR_YARN,
    ERR_BORE_EXCEEDS_WIDTH
}

/** 形制输入：梭长、梭宽、膛径单位毫米；纱径可缺省走默认值。 */
data class ShuttleFormSpec(
    val lengthMm: Double,
    val widthMm: Double,
    val boreDiameterMm: Double,
    val yarnDiameterMm: Double = ShuttleFormBounds.DEFAULT_YARN_DIAMETER_MM
)

/** 形制推算结果：膛容积、可容纬纱长度、单端与两端锥度、直膛有效长度、锥角与换算量。 */
data class ShuttleFormResult(
    val cavityLengthMm: Double,
    val cavityVolumeMm3: Double,
    val cavityVolumeCm3: Double,
    val yarnLengthMm: Double,
    val yarnLengthM: Double,
    val taperPerEnd: Double,
    val taperTwoEnd: Double,
    val taperAngleDeg: Double,
    val yarnDiameterMm: Double
)

/** 逐项审计结果：每一维一个合法标记加问题清单，便于宿主分级提示而不是只给一个总码。 */
data class FormAudit(
    val lengthOk: Boolean,
    val widthOk: Boolean,
    val boreOk: Boolean,
    val yarnOk: Boolean,
    val boreWithinWidth: Boolean,
    val issues: List<String>
)

/** 边界四态：Ready 出结果，Degraded 可算但有保留，Empty 无输入，Failed 带错误码。 */
sealed interface ShuttleFormState {
    data class Ready(val spec: ShuttleFormSpec, val result: ShuttleFormResult) : ShuttleFormState
    data class Degraded(val spec: ShuttleFormSpec, val reason: String) : ShuttleFormState
    object Empty : ShuttleFormState
    data class Failed(val code: FormErrorCode, val reason: String) : ShuttleFormState
}

/** 纯计算层：只做量度与校验，不碰宿主状态，便于单测逐值对照。 */
object ShuttleFormMath {

    /** 长度校验：先有限性再区间；越界返回对应错误码，合法返回 OK。 */
    private fun checkLength(len: Double): FormErrorCode = when {
        !len.isFinite() -> FormErrorCode.ERR_NAN
        len < ShuttleFormBounds.MIN_LENGTH_MM || len > ShuttleFormBounds.MAX_LENGTH_MM -> FormErrorCode.ERR_LENGTH
        else -> FormErrorCode.OK
    }

    /** 宽度校验：宽度决定梭身握持与装筘位置，区间单独成档，不与长度共用阈值。 */
    private fun checkWidth(wid: Double): FormErrorCode = when {
        !wid.isFinite() -> FormErrorCode.ERR_NAN
        wid < ShuttleFormBounds.MIN_WIDTH_MM || wid > ShuttleFormBounds.MAX_WIDTH_MM -> FormErrorCode.ERR_WIDTH
        else -> FormErrorCode.OK
    }

    /** 膛径校验：膛径是掏膛目标尺寸，独立下限防止零膛径进入容积公式。 */
    private fun checkBore(bore: Double): FormErrorCode = when {
        !bore.isFinite() -> FormErrorCode.ERR_NAN
        bore < ShuttleFormBounds.MIN_BORE_MM || bore > ShuttleFormBounds.MAX_BORE_MM -> FormErrorCode.ERR_BORE
        else -> FormErrorCode.OK
    }

    /** 纱径校验：必须为正且细于膛径；除零保护在这里把住，后续截面除法拿到的一定是正数。 */
    private fun checkYarn(yarn: Double): FormErrorCode = when {
        !yarn.isFinite() -> FormErrorCode.ERR_NAN
        yarn < ShuttleFormBounds.MIN_YARN_DIAMETER_MM || yarn > ShuttleFormBounds.MAX_BORE_MM -> FormErrorCode.ERR_YARN
        else -> FormErrorCode.OK
    }

    /**
     * 校验入参并推算形制。
     * 适用条件：三个外形量都为有限数且落在区间内；膛径不得大于梭宽（膛在梭身之内）。
     * 返回错误码与结果对：成功时结果非空，失败时结果为 null，由宿主包成 Failed 态。
     */
    fun evaluate(spec: ShuttleFormSpec): Pair<FormErrorCode, ShuttleFormResult?> {
        val lenCode = checkLength(spec.lengthMm)
        if (lenCode != FormErrorCode.OK) return lenCode to null
        val widCode = checkWidth(spec.widthMm)
        if (widCode != FormErrorCode.OK) return widCode to null
        val boreCode = checkBore(spec.boreDiameterMm)
        if (boreCode != FormErrorCode.OK) return boreCode to null
        val yarnCode = checkYarn(spec.yarnDiameterMm)
        if (yarnCode != FormErrorCode.OK) return yarnCode to null
        if (spec.boreDiameterMm > spec.widthMm) {
            return FormErrorCode.ERR_BORE_EXCEEDS_WIDTH to null
        }
        return FormErrorCode.OK to compute(spec)
    }

    /** 已过校验后的纯量度：全部输入保证为正，公式内不再重复防御。 */
    private fun compute(spec: ShuttleFormSpec): ShuttleFormResult {
        // 直膛长度 = 梭长扣去两端锥区；锥区只做导向不存纬，故不计入容积。
        val cavityLength = spec.lengthMm * (1.0 - 2.0 * ShuttleFormBounds.TAPER_ZONE_RATIO)
        // 膛按直圆柱近似：容积 = π·(膛径/2)²·直膛长；端部弧面余量在工艺注记里忽略。
        val boreRadius = spec.boreDiameterMm / 2.0
        val volume = PI * boreRadius * boreRadius * cavityLength
        // 容纬长度 = 膛容积 ÷ 纱线截面；纱径已在上方钳为正数，此处不存在除零。
        val yarnRadius = spec.yarnDiameterMm / 2.0
        val yarnSection = PI * yarnRadius * yarnRadius
        val yarnLengthMm = volume / yarnSection
        // 单端锥度 = (梭宽 - 膛径)/梭宽：膛越细端部收分越陡；两端对称故乘二。
        val taperPerEnd = (spec.widthMm - spec.boreDiameterMm) / spec.widthMm
        val taperTwoEnd = taperPerEnd * 2.0
        // 锥角按端部直角三角形估算：径向收分 ÷ 单端锥区长度，再换算成角度；
        // 锥区长度为正才求反正切，避免退化到零长度时除零。
        val taperZoneLength = spec.lengthMm * ShuttleFormBounds.TAPER_ZONE_RATIO
        val radialDrop = (spec.widthMm - spec.boreDiameterMm) / 2.0
        val taperAngleDeg = if (taperZoneLength > 0.0) {
            toDegrees(atan(radialDrop / taperZoneLength))
        } else {
            0.0
        }
        return ShuttleFormResult(
            cavityLengthMm = cavityLength,
            cavityVolumeMm3 = volume,
            cavityVolumeCm3 = volume / 1000.0,
            yarnLengthMm = yarnLengthMm,
            yarnLengthM = yarnLengthMm / 1000.0,
            taperPerEnd = taperPerEnd,
            taperTwoEnd = taperTwoEnd,
            taperAngleDeg = taperAngleDeg,
            yarnDiameterMm = spec.yarnDiameterMm
        )
    }

    /**
     * 逐项审计：把四维校验与膛宽相容关系展开成布尔标记和问题清单。
     * 为什么不只返回总码：工艺记录需要知道是哪一维越界，总码要靠反查文案补，审计清单直接可用。
     */
    fun audit(spec: ShuttleFormSpec): FormAudit {
        val lengthOk = checkLength(spec.lengthMm) == FormErrorCode.OK
        val widthOk = checkWidth(spec.widthMm) == FormErrorCode.OK
        val boreOk = checkBore(spec.boreDiameterMm) == FormErrorCode.OK
        val yarnOk = checkYarn(spec.yarnDiameterMm) == FormErrorCode.OK
        val withinWidth = spec.boreDiameterMm <= spec.widthMm
        val issues = mutableListOf<String>()
        if (!lengthOk) issues.add(describeFailure(FormErrorCode.ERR_LENGTH))
        if (!widthOk) issues.add(describeFailure(FormErrorCode.ERR_WIDTH))
        if (!boreOk) issues.add(describeFailure(FormErrorCode.ERR_BORE))
        if (!yarnOk) issues.add(describeFailure(FormErrorCode.ERR_YARN))
        if (!withinWidth) issues.add(describeFailure(FormErrorCode.ERR_BORE_EXCEEDS_WIDTH))
        return FormAudit(lengthOk, widthOk, boreOk, yarnOk, withinWidth, issues)
    }

    /** 结果文案：把关键量度拼成可读条目，供工艺注记落盘时直接引用。 */
    fun describe(result: ShuttleFormResult): List<String> = listOf(
        String.format("直膛长 %.1f mm", result.cavityLengthMm),
        String.format("膛容积 %.1f mm³（%.2f cm³）", result.cavityVolumeMm3, result.cavityVolumeCm3),
        String.format("可容纬纱 %.1f mm（%.2f m）", result.yarnLengthMm, result.yarnLengthM),
        String.format("单端锥度 %.2f，两端合计 %.2f", result.taperPerEnd, result.taperTwoEnd),
        String.format("端部锥角 %.1f°", result.taperAngleDeg)
    )

    /** 默认形制：缺省入口取一组居中尺寸，便于空态展示与测试基线对照。 */
    fun defaultSpec(): ShuttleFormSpec = ShuttleFormSpec(
        lengthMm = 120.0,
        widthMm = 22.0,
        boreDiameterMm = 10.0
    )

    /** 区间文案：给工艺记录展示合法范围，避免调用方手抄常量导致口径漂移。 */
    fun boundsSummary(): List<String> = listOf(
        String.format("梭长 %.0f–%.0f mm", ShuttleFormBounds.MIN_LENGTH_MM, ShuttleFormBounds.MAX_LENGTH_MM),
        String.format("梭宽 %.0f–%.0f mm", ShuttleFormBounds.MIN_WIDTH_MM, ShuttleFormBounds.MAX_WIDTH_MM),
        String.format("膛径 %.0f–%.0f mm", ShuttleFormBounds.MIN_BORE_MM, ShuttleFormBounds.MAX_BORE_MM),
        String.format("默认纱径 %.2f mm", ShuttleFormBounds.DEFAULT_YARN_DIAMETER_MM)
    )

    /** 给出校验失败原因文案：宿主 Failed 态附此文案，便于工艺记录回溯是哪一维越界。 */
    fun describeFailure(code: FormErrorCode): String = when (code) {
        FormErrorCode.OK -> "参数合法"
        FormErrorCode.ERR_NAN -> "入参含非有限值（NaN 或无穷）"
        FormErrorCode.ERR_LENGTH -> "梭长落在合法区间之外"
        FormErrorCode.ERR_WIDTH -> "梭宽落在合法区间之外"
        FormErrorCode.ERR_BORE -> "膛径落在合法区间之外"
        FormErrorCode.ERR_YARN -> "纱径非法：为零、为负或粗于膛径"
        FormErrorCode.ERR_BORE_EXCEEDS_WIDTH -> "膛径大于梭宽，膛不能越出梭身"
    }
}
