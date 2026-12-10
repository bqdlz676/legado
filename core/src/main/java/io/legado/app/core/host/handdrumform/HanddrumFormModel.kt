package io.legado.app.core.host.handdrumform

import kotlin.math.PI
import kotlin.math.sqrt

/**
 * 腰鼓形制注记模型：把鼓腰径、鼓面径、鼓长与设计绷力收口成不可变数据。
 * 为什么用纯 data class：形制计算只依赖入参，不持有外部状态，便于幂等重算与逐值断言。
 * 适用条件：纯 JVM 单线程调用，同一规格反复计算得到同一结果。
 */

/** 几何量合法性错误码：越界与非法值在此收口为码值，绝不抛异常给宿主层。 */
enum class FormErrorCode {
    OK,             // 入参全部落在允许区间内
    EMPTY_INPUT,    // 规格为空，四个量都缺
    NOT_FINITE,     // 出现 NaN 或 ±Infinity，浮点比较与开方会失真，必须先拦
    NON_POSITIVE,   // 直径或长度小于等于 0，圆台体积与面积公式无定义
    OVER_LIMIT,     // 几何量超出工艺可加工上限，防止面积容积爆成天文数
    BAD_RATIO       // 鼓腰径不小于鼓面径：鼓身不成腰鼓形，只能判存疑
}

/** 鼓形比例观感：由腰径与面径之比导出，只作注记，不参与合法性判定。 */
enum class FormRatioLabel(val label: String) {
    SLENDER("收腰细鼓"),   // 腰收得细，典型腰鼓
    NORMAL("比例常规"),    // 比例常规
    STOUT("腰偏粗"),      // 腰偏粗
    DEGRADED("比例存疑")  // 比例存疑，近直筒
}

/** 常备尺寸档：工艺注记里常用的三型，出厂规格可直接引用，避免各处手抄数值。 */
enum class FormPreset(val waistMm: Double, val faceMm: Double, val lengthMm: Double, val forceN: Double) {
    LARGE(240.0, 300.0, 480.0, 2200.0),
    MEDIUM(180.0, 240.0, 360.0, 1800.0),
    SMALL(120.0, 160.0, 260.0, 1200.0)
}

/** 形制规格：长度单位毫米；设计绷力单位牛，用于摊到单侧鼓面算单位张力。 */
data class HanddrumFormSpec(
    val waistDiameterMm: Double,  // 鼓腰最细处直径
    val faceDiameterMm: Double,  // 两端鼓面直径
    val lengthMm: Double,         // 鼓身通长
    val designBraceForceN: Double // 蒙皮设计总绷力
) {
    companion object {
        const val MIN_MM = 1.0             // 几何下限 1 毫米，低于此视为无意义微值
        const val MAX_MM = 10000.0        // 单件腰鼓几何上限 10 米，超此视为越界
        const val MAX_FORCE_N = 100000.0  // 绷力上限 100 kN，防单位张力溢出
        const val RATIO_TOLERANCE = 0.9   // 腰径达到面径九成即近直筒，记 Degraded
        const val RATIO_STOUT = 0.75      // 腰径面径比超过此值记偏粗
        const val RATIO_SLENDER = 0.55    // 低于此值记收腰细鼓
        val EMPTY = HanddrumFormSpec(Double.NaN, Double.NaN, Double.NaN, Double.NaN)

        /** 按常备尺寸档造规格；预设值都在合法区间内，供宿主与测试复用。 */
        fun of(preset: FormPreset): HanddrumFormSpec = HanddrumFormSpec(
            preset.waistMm, preset.faceMm, preset.lengthMm, preset.forceN
        )
    }
}

/** 形制计算结果：面积、容积、单位张力与分段拆解均为确定双精度值。 */
data class HanddrumFormResult(
    val skinAreaMm2: Double,             // 蒙皮面积：两张鼓面圆 + 鼓身两侧曲面
    val cavityVolumeMm3: Double,          // 鼓腔容积：两段圆台台体之和
    val faceUnitTensionNPerMm2: Double,  // 单侧鼓面单位张力：总绷力 ÷ 单侧鼓面面积
    val waistRadiusMm: Double,
    val faceRadiusMm: Double,
    val twoFaceAreaMm2: Double,          // 两张鼓面圆面积之和，便于核对蒙皮拆解
    val bodySideMm2: Double,              // 鼓身两侧曲面面积
    val slantHalfMm: Double,              // 半段母线斜长
    val halfLengthMm: Double,             // 半段鼓长
    val waistFaceRatio: Double,           // 腰径面径比，比例观感的依据
    val ratioLabel: FormRatioLabel        // 比例观感注记
)

/** 宿主状态四态收口：Ready 出结果，Degraded 形存疑可参考，Empty 无输入，Failed 带错误码。 */
sealed class HanddrumFormState {
    object Empty : HanddrumFormState()
    data class Ready(val spec: HanddrumFormSpec, val result: HanddrumFormResult) : HanddrumFormState()
    data class Degraded(val spec: HanddrumFormSpec, val result: HanddrumFormResult, val note: String) : HanddrumFormState()
    data class Failed(val code: FormErrorCode, val reason: String) : HanddrumFormState()
}

/** 宿主事件：落阶留痕，不触发任何副作用。 */
sealed class HanddrumFormEvent {
    object Submitted : HanddrumFormEvent()
    data class Accepted(val areaMm2: Double) : HanddrumFormEvent()
    data class DegradedNote(val note: String) : HanddrumFormEvent()
    data class Rejected(val code: FormErrorCode) : HanddrumFormEvent()
}

/** 几何常量与公式集中在模型层，宿主与统计件只引用，避免散落魔法数。 */
internal object FormGeometry {

    /** 单侧鼓面圆面积；调用方须保证半径为正，本函数不做二次校验。 */
    fun faceArea(faceRadius: Double): Double = PI * faceRadius * faceRadius

    /**
     * 鼓身按双截纺锤近似：上下两半各为一段圆台，斜长由半长与半径差勾股求得。
     * 为什么用勾股而不直接取直边：腰鼓中段内收，母线是斜线，直边会高估侧面积。
     */
    fun slantHalf(halfLengthMm: Double, faceRadius: Double, waistRadius: Double): Double {
        val radial = faceRadius - waistRadius
        return sqrt(halfLengthMm * halfLengthMm + radial * radial)
    }

    /** 单段圆台侧面积：π·(R+r)·斜长；鼓身两侧由两段相同台体拼成。 */
    fun sideSurfaceHalf(faceRadius: Double, waistRadius: Double, slant: Double): Double =
        PI * (faceRadius + waistRadius) * slant

    /** 单段圆台台体体积：πh/3·(R²+R·r+r²)；上下两半对称。 */
    fun halfCavityVolume(halfLengthMm: Double, faceRadius: Double, waistRadius: Double): Double {
        val r2 = waistRadius * waistRadius
        val f2 = faceRadius * faceRadius
        val fr = faceRadius * waistRadius
        return PI * halfLengthMm / 3.0 * (f2 + fr + r2)
    }

    /** 腰径面径比；面径为正的前提下才调用，避免误传零值进来。 */
    fun waistFaceRatio(waistDiameterMm: Double, faceDiameterMm: Double): Double =
        waistDiameterMm / faceDiameterMm

    /** 圆周长：半径乘 2π，供鼓面与鼓腰轮廓注记取用。 */
    fun circumference(radius: Double): Double = 2.0 * PI * radius

    /** 半径还原直径；直径为入参口径，半径为计算口径，两处互转走本函数。 */
    fun diameter(radius: Double): Double = 2.0 * radius
}

/** 计量单位注记：面积、容积、张力各自的单位标签，供界面与报告取用。 */
enum class FormUnit(val label: String) {
    AREA_MM2("平方毫米"),
    VOLUME_MM3("立方毫米"),
    TENSION_N_PER_MM2("牛每平方毫米")
}

/** 蒙皮面积拆解核对项：两张鼓面与鼓身曲面之和应等于蒙皮总面积。 */
data class FormBreakdown(
    val twoFaceAreaMm2: Double,
    val bodySideMm2: Double,
    val skinAreaMm2: Double,
    val balanced: Boolean
) {
    companion object {
        /** 由计算结果反推拆解项；平衡判定容差取总面积百分之一。 */
        fun fromResult(result: HanddrumFormResult): FormBreakdown {
            val sum = result.twoFaceAreaMm2 + result.bodySideMm2
            val tolerance = 1e-2 * result.skinAreaMm2
            val balanced = kotlin.math.abs(sum - result.skinAreaMm2) <= tolerance
            return FormBreakdown(result.twoFaceAreaMm2, result.bodySideMm2, result.skinAreaMm2, balanced)
        }
    }
}

/** 常备尺寸档目录：按大号到小号排列，宿主造预设规格时统一从此取用。 */
object FormPresetCatalog {
    /** 全部常备档，顺序固定为大、中、小，便于面板逐档展示。 */
    fun all(): List<FormPreset> = listOf(FormPreset.LARGE, FormPreset.MEDIUM, FormPreset.SMALL)

    /** 档位中文名注记；文案只作展示，不参与判定。 */
    fun labelOf(preset: FormPreset): String = when (preset) {
        FormPreset.LARGE -> "大号腰鼓"
        FormPreset.MEDIUM -> "中号腰鼓"
        FormPreset.SMALL -> "小号腰鼓"
    }
}
