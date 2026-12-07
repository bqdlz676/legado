package io.legado.app.core.host.tilebreakblank

import kotlin.math.cos
import kotlin.math.toRadians

/**
 * 六种兜底工况入口（Host 层）。
 *
 * 两条对外能力：classify 只归类，resolve 归类后钳制出量。
 * 任何入参组合都返回 TilebreakResult，字段不为 null、不抛异常；
 * 钳制动作与命中工况写进 message，便于事后复核兜底有没有被误用。
 */
class TilebreakHost {

    /** 只做工况归类，不改数值；供测试与面板做前置标注。 */
    fun classify(input: TilebreakInput): BlankCase = when {
        TilebreakGuard.allNaN(input) -> BlankCase.ALL_NAN
        TilebreakGuard.anyNaN(input) -> BlankCase.ALL_NAN
        TilebreakGuard.emptyRoof(input) -> BlankCase.EMPTY_ROOF
        TilebreakGuard.negativePitch(input) -> BlankCase.NEGATIVE_PITCH
        input.angleDeg == 0.0 -> BlankCase.ZERO_ANGLE
        TilebreakGuard.oversize(input) -> BlankCase.OVERSIZE
        TilebreakGuard.tiny(input) -> BlankCase.TINY
        else -> BlankCase.NORMAL
    }

    /**
     * 归类 + 钳制 + 出量。
     *
     * 归类顺序为什么这样排：先 NaN（公式最怕 NaN），再空屋面，再负垄距，
     * 然后零坡角、极巨、极微，最后才落正常。一条输入同时带多个缺陷时，
     * 按排在前面的工况出兜底，保证归类结果唯一、可复测。
     */
    fun resolve(input: TilebreakInput): TilebreakResult {
        return when (classify(input)) {
            BlankCase.ALL_NAN -> resolveAllNaN()
            BlankCase.EMPTY_ROOF -> resolveEmpty(input)
            BlankCase.NEGATIVE_PITCH -> resolveNegativePitch(input)
            BlankCase.ZERO_ANGLE -> resolveZeroAngle(input)
            BlankCase.OVERSIZE -> resolveOversize(input)
            BlankCase.TINY -> resolveTiny(input)
            BlankCase.NORMAL -> resolveNormal(input)
        }
    }

    /** 便捷重载。 */
    fun resolve(
        lengthM: Double,
        widthM: Double,
        angleDeg: Double,
        pitchM: Double
    ): TilebreakResult = resolve(TilebreakInput(lengthM, widthM, angleDeg, pitchM))

    /** 全 NaN：落一组空默认值，面积垄数归零，标记已恢复出量。 */
    private fun resolveAllNaN(): TilebreakResult = TilebreakResult(
        case = BlankCase.ALL_NAN,
        err = TilebreakErr.ERR_NAN,
        lengthM = TilebreakConst.FALLBACK_LENGTH,
        widthM = TilebreakConst.FALLBACK_WIDTH,
        angleDeg = TilebreakConst.FALLBACK_ANGLE,
        pitchM = TilebreakConst.MIN_PITCH_M,
        ridgeCount = 0,
        coverAreaM2 = 0.0,
        recovered = true,
        message = "参数全为 NaN，已按空屋面默认值兜底，待补录后重算"
    )

    /** 空屋面：长宽归零出空量，不做恢复，提示先补屋面尺寸。 */
    private fun resolveEmpty(input: TilebreakInput): TilebreakResult {
        val len = if (input.lengthM.isNaN()) 0.0 else input.lengthM.coerceAtLeast(0.0)
        val wid = if (input.widthM.isNaN()) 0.0 else input.widthM.coerceAtLeast(0.0)
        return TilebreakResult(
            case = BlankCase.EMPTY_ROOF,
            err = TilebreakErr.ERR_EMPTY,
            lengthM = len,
            widthM = wid,
            angleDeg = TilebreakGuard.clampAngle(input.angleDeg),
            pitchM = TilebreakGuard.clampPitch(input.pitchM),
            ridgeCount = 0,
            coverAreaM2 = 0.0,
            recovered = false,
            message = "屋面为空（长或宽非正），按零面积空态出量"
        )
    }

    /** 负垄距：垄距钳到下限，其余尺寸按防御性钳制后照常出量。 */
    private fun resolveNegativePitch(input: TilebreakInput): TilebreakResult {
        val pitch = TilebreakGuard.clampPitch(input.pitchM)
        val len = TilebreakGuard.clampDim(input.lengthM)
        val wid = TilebreakGuard.clampDim(input.widthM)
        val angle = TilebreakGuard.clampAngle(input.angleDeg)
        return TilebreakResult(
            case = BlankCase.NEGATIVE_PITCH,
            err = TilebreakErr.ERR_NEGATIVE_PITCH,
            lengthM = len,
            widthM = wid,
            angleDeg = angle,
            pitchM = pitch,
            ridgeCount = TilebreakGuard.ridgeCount(wid, pitch),
            coverAreaM2 = areaOf(len, wid, angle),
            recovered = true,
            message = "瓦垄距为负，已钳制到最小垄距 $pitch 米后出量"
        )
    }

    /** 零坡角：平屋面斜长等于水平宽，按投影面积出量，不做钳制恢复。 */
    private fun resolveZeroAngle(input: TilebreakInput): TilebreakResult {
        val len = TilebreakGuard.clampDim(input.lengthM)
        val wid = TilebreakGuard.clampDim(input.widthM)
        val pitch = TilebreakGuard.clampPitch(input.pitchM)
        return TilebreakResult(
            case = BlankCase.ZERO_ANGLE,
            err = TilebreakErr.ERR_ZERO_ANGLE,
            lengthM = len,
            widthM = wid,
            angleDeg = 0.0,
            pitchM = pitch,
            ridgeCount = TilebreakGuard.ridgeCount(wid, pitch),
            coverAreaM2 = len * wid,
            recovered = false,
            message = "零坡角按平屋面处理，覆瓦面积等于水平投影面积"
        )
    }

    /** 极巨：超上限的量钳到上限，再按钳制值出量。 */
    private fun resolveOversize(input: TilebreakInput): TilebreakResult {
        val len = input.lengthM.coerceAtMost(TilebreakConst.MAX_DIM_M)
        val wid = input.widthM.coerceAtMost(TilebreakConst.MAX_DIM_M)
        val angle = TilebreakGuard.clampAngle(input.angleDeg)
        val pitch = TilebreakGuard.clampPitch(input.pitchM)
        return TilebreakResult(
            case = BlankCase.OVERSIZE,
            err = TilebreakErr.ERR_OVERSIZE,
            lengthM = len,
            widthM = wid,
            angleDeg = angle,
            pitchM = pitch,
            ridgeCount = TilebreakGuard.ridgeCount(wid, pitch),
            coverAreaM2 = areaOf(len, wid, angle),
            recovered = true,
            message = "尺寸或坡角超上限，已钳制到工程上限后出量"
        )
    }

    /** 极微：低于下限的正数钳到下限，避免垄距过密算出离谱垄数。 */
    private fun resolveTiny(input: TilebreakInput): TilebreakResult {
        val len = TilebreakGuard.clampDim(input.lengthM)
        val wid = TilebreakGuard.clampDim(input.widthM)
        val angle = TilebreakGuard.clampAngle(input.angleDeg)
        val pitch = TilebreakGuard.clampPitch(input.pitchM)
        return TilebreakResult(
            case = BlankCase.TINY,
            err = TilebreakErr.ERR_TINY,
            lengthM = len,
            widthM = wid,
            angleDeg = angle,
            pitchM = pitch,
            ridgeCount = TilebreakGuard.ridgeCount(wid, pitch),
            coverAreaM2 = areaOf(len, wid, angle),
            recovered = true,
            message = "输入低于工程下限，已钳制到最小可用值后出量"
        )
    }

    /** 正常输入：按坡面展开面积出量，钳制仅作防御。 */
    private fun resolveNormal(input: TilebreakInput): TilebreakResult {
        val len = TilebreakGuard.clampDim(input.lengthM)
        val wid = TilebreakGuard.clampDim(input.widthM)
        val angle = TilebreakGuard.clampAngle(input.angleDeg)
        val pitch = TilebreakGuard.clampPitch(input.pitchM)
        return TilebreakResult(
            case = BlankCase.NORMAL,
            err = TilebreakErr.OK,
            lengthM = len,
            widthM = wid,
            angleDeg = angle,
            pitchM = pitch,
            ridgeCount = TilebreakGuard.ridgeCount(wid, pitch),
            coverAreaM2 = areaOf(len, wid, angle),
            recovered = false,
            message = "输入正常，按坡面展开面积出量"
        )
    }

    /** 坡面展开面积：水平宽除以坡角余弦得斜长，再乘长；角度已钳制，不会除零。 */
    private fun areaOf(lengthM: Double, widthM: Double, angleDeg: Double): Double {
        val rad = angleDeg.toRadians()
        val slope = widthM / cos(rad)
        return lengthM * slope
    }
}
