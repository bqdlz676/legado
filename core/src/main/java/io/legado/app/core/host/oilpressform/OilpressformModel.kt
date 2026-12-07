package io.legado.app.core.host.oilpressform

import kotlin.math.max
import kotlin.math.min

/**
 * 榨具形制注记模型（作坊器物口径，不作真实工艺承诺）。
 * 本包只做形制参数到压榨量、压强量级、出油率估算的纯函数推算，
 * 不触网络、不触系统钟、不触平台 API；时间一律由 nowMs 入参带入。
 */

/** 合法区间标定：长 / 宽 / 楔厚 / 料层厚，单位均为毫米。
 *  为什么用区间而不是硬编码：不同榨槽形制差异大，标定随 Spec 注入，
 *  宿主测试可替换窄区间验证越界分支；默认值取木榨作坊常见尺度。 */
data class FormSpec(
    val minLengthMm: Double,
    val maxLengthMm: Double,
    val minWidthMm: Double,
    val maxWidthMm: Double,
    val minWedgeMm: Double,
    val maxWedgeMm: Double,
    val minLayerMm: Double,
    val maxLayerMm: Double
) {
    companion object {
        /** 作坊默认标定：槽长槽宽 10–2000mm，楔厚 1–120mm，料层 1–300mm。
         *  适用条件：仅用于器物注记演示；真实尺寸以实物丈量为准。 */
        val DEFAULT: FormSpec = FormSpec(
            minLengthMm = 10.0,
            maxLengthMm = 2000.0,
            minWidthMm = 10.0,
            maxWidthMm = 2000.0,
            minWedgeMm = 1.0,
            maxWedgeMm = 120.0,
            minLayerMm = 1.0,
            maxLayerMm = 300.0
        )

        /** 散料密度（克/毫升）：坯料压实前的经验量级，注记用。 */
        const val BULK_DENSITY_G_PER_ML: Double = 0.85

        /** 标定楔厚（毫米）：楔厚效率因子以此为基准比值，便于把楔厚折算成压紧程度。 */
        const val STANDARD_WEDGE_MM: Double = 40.0

        /** 基准施力（牛）：取作坊木榨常见区间中段，仅作压强量级估算，不代表实测。 */
        const val BASE_FORCE_N: Double = 12000.0

        /** 油料基准含油率：菜籽 / 芝麻量级，出油率估算的上限底数。 */
        const val BASE_OIL_CONTENT: Double = 0.32

        /** 压强量级分界（千帕）：低于此线记低压，介于两线之间记中压，之上记高压。
         *  为什么分三档：作坊巡槽只需要量级判断，精确数值由 pressureKpa 字段另给。 */
        const val BAND_LOW_MAX_KPA: Double = 100.0
        const val BAND_MID_MAX_KPA: Double = 300.0
    }
}

/** 压强量级注记档：低压贴合、中压走油、高压收槽，仅作界面分组标签。 */
enum class PressureBand {
    /** 低压：初压贴合阶段量级。 */
    LOW,

    /** 中压：紧楔与重压主体量级。 */
    MID,

    /** 高压：滴尽收尾量级。 */
    HIGH
}

/** 形制校验错误码。为什么用 sealed 而不是抛异常：
 *  作坊注记允许坏参数进入，宿主要拿到确定对象并在界面上标注，
 *  抛异常会打断调用链； sealed 错误码可穷举、可断言、可统计。 */
sealed interface FormError {
    /** 榨槽长度缺失（NaN）或越出标定区间。 */
    data object LengthInvalid : FormError

    /** 榨槽宽度缺失（NaN）或越出标定区间。 */
    data object WidthInvalid : FormError

    /** 楔厚缺失（NaN）或越出标定区间。 */
    data object WedgeInvalid : FormError

    /** 料层厚缺失（NaN）或越出标定区间。 */
    data object LayerInvalid : FormError

    /** 槽底面积折算为零：兜底除零保护，理论上被区间校验拦截。 */
    data object ZeroArea : FormError

    /** 料坯体积折算为零：兜底除零保护，理论上被区间校验拦截。 */
    data object ZeroVolume : FormError
}

/** 一次形制推算的结果状态。错误状态下所有数值字段取 0.0、量级为 null，
 *  保证调用方拿到非空确定对象。派生字段含义：
 *  areaCm2 槽底面积；efficiency 压紧效率；oilMassKg 估算出油质量；band 压强量级。 */
data class FormState(
    val valid: Boolean,
    val error: FormError?,
    val batchVolumeMl: Double,
    val batchKg: Double,
    val areaCm2: Double,
    val efficiency: Double,
    val pressureKpa: Double,
    val yieldRate: Double,
    val oilMassKg: Double,
    val band: PressureBand?,
    val snapshotAtMs: Long
) {
    companion object {
        /** 空态：宿主复位或尚未收到任何入参时使用，数值全零、量级为空。 */
        fun empty(nowMs: Long): FormState = FormState(
            valid = false,
            error = null,
            batchVolumeMl = 0.0,
            batchKg = 0.0,
            areaCm2 = 0.0,
            efficiency = 0.0,
            pressureKpa = 0.0,
            yieldRate = 0.0,
            oilMassKg = 0.0,
            band = null,
            snapshotAtMs = nowMs
        )
    }
}

/** 宿主接收的事件。事件只携带原始入参，推算在宿主内完成，便于回放与幂等核对。 */
sealed interface FormEvent {
    /** 提交一组形制参数：槽长、槽宽、楔厚、料层厚（毫米）。 */
    data class Submitted(
        val lengthMm: Double,
        val widthMm: Double,
        val wedgeThicknessMm: Double,
        val layerThicknessMm: Double
    ) : FormEvent

    /** 复位到空态。 */
    data object Reset : FormEvent
}

/** 数值夹紧工具：把估算结果压到 [lo, hi]，防止中间比值外推出不合理的出油率或压强。 */
internal fun clampDouble(value: Double, lo: Double, hi: Double): Double {
    return min(max(value, lo), hi)
}

/** 判断一个双精度值是否落在闭区间内；NaN 视为不合法，避免 NaN 比较静默通过。 */
internal fun inRange(value: Double, lo: Double, hi: Double): Boolean {
    if (value.isNaN() || value.isInfinite()) return false
    return value >= lo && value <= hi
}

/** 压强量级归档：按 Spec 两条分界切三档；非法压强不进入本函数。 */
internal fun bandOf(pressureKpa: Double): PressureBand {
    return when {
        pressureKpa < FormSpec.BAND_LOW_MAX_KPA -> PressureBand.LOW
        pressureKpa < FormSpec.BAND_MID_MAX_KPA -> PressureBand.MID
        else -> PressureBand.HIGH
    }
}

/** 量级中文标签：供界面直接展示，与枚举一一对应，不做模糊描述。 */
internal fun bandLabel(band: PressureBand): String = when (band) {
    PressureBand.LOW -> "低压贴合"
    PressureBand.MID -> "中压走油"
    PressureBand.HIGH -> "高压收槽"
}
