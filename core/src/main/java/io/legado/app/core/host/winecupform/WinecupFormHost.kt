package io.legado.app.core.host.winecupform

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 形制评估输出：容积 / 注口流速 / 倾倒角三项估算值，附错误码与一句话注记。
 * 非法输入时三项估算值回落为 0.0，由 [errorCode] 标明原因，绝不返回 null。
 */
data class WinecupFormOutput(
    /** 估算容积，单位毫升（cm³ 与 ml 等容）。 */
    val volumeMl: Double,

    /** 注口出流速率，单位毫升每秒；按满器液位的托里拆利流速估算上限。 */
    val flowMlPerSec: Double,

    /** 倾倒角，单位度（偏离竖直方向）；估算到液面刚抵注口沿的临界倾角。 */
    val pouringAngleDeg: Double,

    /** 器型归类：鼓腹敛口 / 直口；非法标本回落直口占位。 */
    val shape: WinecupFormShape,

    /** 校验错误码；OK 时三项数值方为有效估算。 */
    val errorCode: WinecupFormErrorCode,

    /** 人可读的形制注记，说明所用几何假设或越界原因。 */
    val note: String
)

/**
 * 形制 Host：负责校验入参、按圆台几何估算器身数据。
 * 为什么用圆台：鼓腹酒器可近似为口径面与腹径面之间的截锥，截锥公式
 * V = πh/3·(R² + Rr + r²) 只依赖三个直径量，与器物内壁细节无关，适合注记场景。
 * 适用条件：器型接近敛口鼓腹；敞口直壁器误差偏大，仅作量级参考。
 */
class WinecupFormHost {

    /**
     * 校验三件径高量，返回带错误码的 [WinecupFormModel]；任何越界都不抛异常。
     * 校验顺序：先非有限数，再逐项上下限，最后腹径与口径的相对关系；
     * 顺序写死是为了错误码稳定可复现，测试按同一顺序断言。
     */
    fun validate(heightCm: Double, mouthDiameterCm: Double, bellyDiameterCm: Double): WinecupFormModel {
        if (!isFinite(heightCm) || !isFinite(mouthDiameterCm) || !isFinite(bellyDiameterCm)) {
            return WinecupFormModel.invalid(heightCm, mouthDiameterCm, bellyDiameterCm, WinecupFormErrorCode.NOT_FINITE)
        }
        if (heightCm <= WinecupFormModel.HEIGHT_MIN || heightCm > WinecupFormModel.HEIGHT_MAX) {
            return WinecupFormModel.invalid(heightCm, mouthDiameterCm, bellyDiameterCm, WinecupFormErrorCode.INVALID_HEIGHT)
        }
        if (mouthDiameterCm <= WinecupFormModel.MOUTH_MIN || mouthDiameterCm > WinecupFormModel.MOUTH_MAX) {
            return WinecupFormModel.invalid(heightCm, mouthDiameterCm, bellyDiameterCm, WinecupFormErrorCode.INVALID_MOUTH)
        }
        if (bellyDiameterCm <= WinecupFormModel.BELLY_MIN || bellyDiameterCm > WinecupFormModel.BELLY_MAX) {
            return WinecupFormModel.invalid(heightCm, mouthDiameterCm, bellyDiameterCm, WinecupFormErrorCode.INVALID_BELLY)
        }
        if (bellyDiameterCm < mouthDiameterCm) {
            return WinecupFormModel.invalid(heightCm, mouthDiameterCm, bellyDiameterCm, WinecupFormErrorCode.BELLY_LT_MOUTH)
        }
        return WinecupFormModel.valid(heightCm, mouthDiameterCm, bellyDiameterCm)
    }

    /**
     * 对已校验模型做三项估算；模型非法时直接回落零值输出并透传错误码。
     * 幂等：同一模型重复评估得到同一输出，不引入随机量、不读写外部状态。
     */
    fun evaluate(model: WinecupFormModel): WinecupFormOutput {
        if (!model.isValid) {
            return WinecupFormOutput(
                volumeMl = 0.0,
                flowMlPerSec = 0.0,
                pouringAngleDeg = 0.0,
                shape = WinecupFormShape.STRAIGHT_MOUTH,
                errorCode = model.errorCode,
                note = invalidNote(model.errorCode)
            )
        }
        val bellyRadius = model.bellyDiameterCm / 2.0
        val mouthRadius = model.mouthDiameterCm / 2.0

        // 截锥容积：R 腹半径、r 口半径、h 器高；截面半径线性过渡时的标准公式。
        val volumeMl = PI * model.heightCm / 3.0 * (
            bellyRadius * bellyRadius + bellyRadius * mouthRadius + mouthRadius * mouthRadius
        )

        // 出流速率：口沿截面积 × 托里拆利流速 sqrt(2gh)；g 取 981 cm/s²，
        // 满器液位是最不利工况，所得为流速上限，实际半器时更低。
        val mouthArea = PI * mouthRadius * mouthRadius
        val outletVelocity = sqrt(2.0 * WinecupFormModel.GRAVITY_CM_S2 * model.heightCm)
        val flowMlPerSec = mouthArea * outletVelocity

        // 临界倾角：液面保持水平，倾斜后口沿一侧先出液；近似 tanθ = 口半径 / 器高。
        // 器身越高挑，允许倾角越小；倾角钳制在 0–85 度，避免极端矮器算出近 90 度的失真值。
        val rawAngle = Math.toDegrees(atan(mouthRadius / model.heightCm))
        val pouringAngleDeg = min(max(rawAngle, 0.0), 85.0)

        return WinecupFormOutput(
            volumeMl = volumeMl,
            flowMlPerSec = flowMlPerSec,
            pouringAngleDeg = pouringAngleDeg,
            shape = shapeOf(model),
            errorCode = WinecupFormErrorCode.OK,
            note = "按敛口鼓腹截锥估算；流速为满器上限，倾角为临界出液角"
        )
    }

    /** 截面量复算：两径半径与截面积；非法模型返回零截面，不抛异常。 */
    fun sections(model: WinecupFormModel): WinecupFormSection {
        if (!model.isValid) return WinecupFormSection(0.0, 0.0, 0.0, 0.0)
        val mouthRadius = model.mouthDiameterCm / 2.0
        val bellyRadius = model.bellyDiameterCm / 2.0
        return WinecupFormSection(
            mouthRadiusCm = mouthRadius,
            bellyRadiusCm = bellyRadius,
            mouthAreaCm2 = PI * mouthRadius * mouthRadius,
            bellyAreaCm2 = PI * bellyRadius * bellyRadius
        )
    }

    /** 高口比：器高 / 口径；比值越大越挺拔，越小越扁阔。非法或口径为零时回落 0。 */
    fun aspectRatio(model: WinecupFormModel): Double {
        if (!model.isValid || model.mouthDiameterCm <= 0.0) return 0.0
        return model.heightCm / model.mouthDiameterCm
    }

    /**
     * 液位容积：满器容积乘液位比；液位比钳制在 [0,1]，非有限或越界回落就近边界。
     * 为什么按比例缩放：截锥各截面半径随高度线性过渡，液位不高时按满器容积折算
     * 是量级近似，适合注记，不做精确液位积分。
     */
    fun fillVolume(model: WinecupFormModel, fillRatio: Double): Double {
        if (!model.isValid) return 0.0
        val ratio = when {
            !fillRatio.isFinite() -> 0.0
            fillRatio < 0.0 -> 0.0
            fillRatio > 1.0 -> 1.0
            else -> fillRatio
        }
        return evaluate(model).volumeMl * ratio
    }

    /** 器型归类：腹径 / 口径 ≥ 阈值为鼓腹敛口，否则直口；非法返回直口占位。 */
    fun shapeOf(model: WinecupFormModel): WinecupFormShape {
        if (!model.isValid) return WinecupFormShape.STRAIGHT_MOUTH
        val ratio = model.bellyDiameterCm / model.mouthDiameterCm
        return if (ratio >= WinecupFormModel.BELLY_ROUND_RATIO) {
            WinecupFormShape.BELLY_ROUND
        } else {
            WinecupFormShape.STRAIGHT_MOUTH
        }
    }

    /** 一步到位：校验 + 估算，供调用方直接使用；非法入参走回落输出。 */
    fun assess(heightCm: Double, mouthDiameterCm: Double, bellyDiameterCm: Double): WinecupFormOutput {
        return evaluate(validate(heightCm, mouthDiameterCm, bellyDiameterCm))
    }

    /** 判断 Double 是否有限：kotlin 标准库 isFinite 在平台侧可用，这里显式委托避免 NaN 穿透几何公式。 */
    private fun isFinite(value: Double): Boolean = value.isFinite()

    /** 非法注记按错误码生成，注释与错误码一一对应，便于注记回源。 */
    private fun invalidNote(code: WinecupFormErrorCode): String = when (code) {
        WinecupFormErrorCode.NOT_FINITE -> "入参含 NaN 或无穷大，无法估算"
        WinecupFormErrorCode.INVALID_HEIGHT -> "器高不在 (0, 100] 厘米区间"
        WinecupFormErrorCode.INVALID_MOUTH -> "口径不在 (0, 50] 厘米区间"
        WinecupFormErrorCode.INVALID_BELLY -> "腹径不在 (0, 100] 厘米区间"
        WinecupFormErrorCode.BELLY_LT_MOUTH -> "腹径小于口径，鼓腹器型不成立"
        WinecupFormErrorCode.OK -> "形制有效"
    }
}
