package io.legado.app.core.host.bronzemirrorform

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

/**
 * 镜形评估错误码。
 * 为什么用枚举编码而不是抛异常：执行层要求越界与非法一律返回确定对象，
 * 调用方只判 errorCode 分流；每个枚举带可读原因，便于落表与统计聚合。
 * 适用条件：本包所有入参校验失败都归到这里，不向外抛 IllegalArgumentException。
 */
enum class FormCode(val code: Int, val reason: String) {
    OK(0, "输入在可用域内"),
    NAN_INPUT(1, "存在 NaN，无法参与几何运算"),
    EMPTY_DIMENSION(2, "直径等价于空，未给有效镜面"),
    NONPOSITIVE_DIAMETER(3, "直径必须为正"),
    NONPOSITIVE_RADIUS(4, "曲率半径必须为正"),
    NONPOSITIVE_THICKNESS(5, "厚度必须为正"),
    OUT_OF_RANGE(6, "数值超出镜样工程边界");

    /** 是否属于可落表的有效样：只有 OK 才进入批次均值与排名。 */
    fun isAcceptable(): Boolean = this == OK
}

/** 镜形风险等级：由形变率与面形完好率联合判定，给上层一个可直接展示的结论。 */
enum class FormVerdict(val level: Int, val label: String) {
    EXCELLENT(0, "形稳可用"),
    USABLE(1, "略软仍可用"),
    CAUTION(2, "面形警戒"),
    REJECT(3, "形变报废");

    companion object {
        /** 按形变率与完好率反查等级；非法样不经过此映射，直接给 REJECT 兜底。 */
        fun of(deformation: Double, integrity: Double): FormVerdict {
            // 完好率低于 0.5 直接报废：面形缺损过半，焦比与面积结论不再有参考价值。
            if (integrity < 0.5) return REJECT
            if (deformation < 0.15 && integrity >= 0.8) return EXCELLENT
            if (deformation < 0.35) return USABLE
            if (deformation < 0.6) return CAUTION
            return REJECT
        }
    }
}

/** 镜形原始入参：直径、曲率半径、厚度均以毫米计；单位写死在模型里，避免上游再换算。 */
data class MirrorFormInput(
    val diameterMm: Double,
    val curvatureRadiusMm: Double,
    val thicknessMm: Double
)

/**
 * 镜形评估结果模型。
 * 为什么把几何结果、折损、风险等级与错误码放进同一对象：Host 层不抛异常，
 * 非法字段保留原始输入并把计算字段置零，调用方读同一结构即可。
 * 适用条件：球面反射镜的静态几何估算，不覆盖装配应力、温度场与镀膜损耗。
 */
data class MirrorFormModel(
    val diameterMm: Double,
    val curvatureRadiusMm: Double,
    val thicknessMm: Double,
    val focalLengthMm: Double,
    val fNumber: Double,
    val geometricAreaMm2: Double,
    val effectiveAreaMm2: Double,
    val faceIntegrity: Double,
    val areaLossRatio: Double,
    val thicknessDiameterRatio: Double,
    val radiusDiameterRatio: Double,
    val deformationRate: Double,
    val verdict: FormVerdict,
    val note: String,
    val errorCode: FormCode
) {
    /** 有效样判据：错误码为 OK 才算可进入批次统计。 */
    val isValid: Boolean
        get() = errorCode.isAcceptable()

    /** 口径直径比：厚度相对口径的薄厚程度，越薄越易塌，供上层展示与排序。 */
    val slenderness: Double
        get() = thicknessDiameterRatio
}

/** 工程边界常量：集中在此处，Host 与测试共用，避免阈值散落两处改漏。 */
object MirrorFormBounds {
    /** 直径下限（毫米）：小于此值视为工艺上无法成镜。 */
    const val MIN_DIAMETER_MM: Double = 0.5
    /** 直径上限（毫米）：超出视为极巨样，走越界错误码而非硬算。 */
    const val MAX_DIAMETER_MM: Double = 5000.0
    /** 曲率半径下限（毫米）：半径过小等于镜面近平面，几何关系失真。 */
    const val MIN_RADIUS_MM: Double = 1.0
    /** 曲率半径上限（毫米）：超出视为极微曲率，不在本包估算域内。 */
    const val MAX_RADIUS_MM: Double = 10000.0
    /** 厚度下限（毫米）：薄于此值视为坯料不足。 */
    const val MIN_THICKNESS_MM: Double = 0.1
    /** 厚度上限（毫米）：超出视为配重异常。 */
    const val MAX_THICKNESS_MM: Double = 200.0
    /** 厚度直径比参考：达到该比例视为面形完好，越薄折损越多。 */
    const val THICKNESS_DIAMETER_REF: Double = 0.02
    /** 形变率标定常数：把 D²/(R·t) 的无量纲比值归到 0..1 区间。 */
    const val DEFORM_CALIBRATION: Double = 40.0
    /** 面形完好率下限：防止有效面积被折损抹零，保留可追溯的残余口径。 */
    const val MIN_INTEGRITY: Double = 0.2
}

/** 模型工厂：非法样统一从这里构造，保证置零口径与错误码一致。 */
object MirrorFormFactory {
    /** 构造非法模型：原始三数保留，其余计算字段置零，等级给 REJECT 兜底。 */
    fun invalid(d: Double, r: Double, t: Double, code: FormCode): MirrorFormModel {
        return MirrorFormModel(
            diameterMm = d,
            curvatureRadiusMm = r,
            thicknessMm = t,
            focalLengthMm = 0.0,
            fNumber = 0.0,
            geometricAreaMm2 = 0.0,
            effectiveAreaMm2 = 0.0,
            faceIntegrity = 0.0,
            areaLossRatio = 1.0,
            thicknessDiameterRatio = 0.0,
            radiusDiameterRatio = 0.0,
            deformationRate = 0.0,
            verdict = FormVerdict.REJECT,
            note = code.reason,
            errorCode = code
        )
    }

    /** 把比值钳到 [0,1]：面积折损、完好率、形变率都用同一钳制口径，避免出现越界比例。 */
    fun clampUnit(value: Double): Double = max(0.0, min(1.0, value))

    /** 圆面积：π(D/2)²，抽成公共方法便于 Host 与测试对齐同一公式。 */
    fun circleArea(diameter: Double): Double = PI * (diameter / 2.0) * (diameter / 2.0)
}
