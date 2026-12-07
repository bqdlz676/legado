package io.legado.app.core.host.indigovatform

import kotlin.math.PI

/**
 * 靛染缸形制模块（indigovatform）——只做形制注记，不接织机。
 * 本文件承载入参、结果与口径常量；Host 负责计算，Stats 负责批量汇总。
 */

/** 缸径下限（米）：小于此值视为手钵，不按染缸形制折算，适用家用/作坊口径 */
const val VAT_DIAMETER_MIN = 0.05

/** 缸径上限（米）：超过此值作坊缸容不下，按越界处理而不是硬算 */
const val VAT_DIAMETER_MAX = 4.0

/** 液深下限（米）：布必须完全浸没，低于此深度挂缸不算浸染 */
const val BATH_DEPTH_MIN = 0.01

/** 液深上限（米）：民间靛缸极少超过 1.5 米，超上限按越界返回 */
const val BATH_DEPTH_MAX = 1.5

/** 布料有效幅宽（米）：按传统土布幅宽取定，用于把缸面折算成可染布长 */
const val CLOTH_WIDTH_METRE = 0.45

/** 缸面可铺布系数：布不能铺满缸面，四周留撩布余地，取七成二 */
const val BATH_COVERAGE = 0.72

/** 每升染液目标溶氧（毫克）：靛缸还原期需稳定溶氧，缺氧会回染发黑 */
const val DISSOLVED_O2_MG_PER_LITRE = 6.0

/** 立方米与升换算常量：1 立方米 = 1000 升，供溶氧需求换算用 */
const val LITRE_PER_CUBIC_METRE = 1000.0

/** 毫克与克换算常量：溶氧结果以克为单位记账 */
const val GRAM_PER_MILLIGRAM = 1000.0

/** 形制入参：缸径、液深、拟染布长（米）；布量为负由 Host 判越界，不在此抛异常 */
data class VatFormInput(
    val diameter: Double,
    val depth: Double,
    val clothAmount: Double
)

/**
 * 形制结果：所有字段恒有确定值，非法入参回错误码而不是 null。
 * errorCode 为 0 表示形制可用；非 0 时计算字段退化为 0，避免下游除零。
 */
data class VatFormResult(
    val ok: Boolean,
    val errorCode: Int,
    val surfaceArea: Double,
    val liquidVolume: Double,
    val doDemandGrams: Double,
    val dyeableLength: Double,
    val clothRemainder: Double,
    val note: String
)

/** 错误码集中登记：调用方按码分流，不靠字符串比对 */
object VatFormCode {
    /** 形制有效 */
    const val OK = 0
    /** 缸径非正：未给直径或给了零、负值 */
    const val BAD_DIAMETER = 1
    /** 液深非正：缸里没有有效液层 */
    const val BAD_DEPTH = 2
    /** 布量为负：记账方向反了 */
    const val BAD_CLOTH = 3
    /** 入参含 NaN 或无穷：浮点脏值不参与计算 */
    const val DIRTY_FLOAT = 4
    /** 尺寸超上下限：缸体超出作坊口径 */
    const val OUT_OF_RANGE = 5
    /** 布量超出单次可染长度：可以分缸染，单次容量记余数 */
    const val CLOTH_OVERFLOW = 6
}

/** 几何折算口径集中在此，Host 与 Stats 共用，避免两处公式漂移 */
object VatFormGeometry {

    /** 液面面积 = π·(直径/2)²；直径为非正时下界由 Host 拦截，此处只做纯几何 */
    fun surfaceAreaOf(diameter: Double): Double {
        val radius = diameter / 2.0
        return PI * radius * radius
    }

    /** 染液体积 = 液面面积 × 液深；深度非正已由 Host 判错，这里不重复兜底 */
    fun volumeOf(area: Double, depth: Double): Double {
        return area * depth
    }

    /** 溶氧需求（克）= 体积(升) × 每升目标溶氧(毫克) ÷ 毫克转克；体积为 0 时结果自然为 0 */
    fun oxygenDemandOf(volumeCubicMetre: Double): Double {
        val litres = volumeCubicMetre * LITRE_PER_CUBIC_METRE
        val mg = litres * DISSOLVED_O2_MG_PER_LITRE
        return mg / GRAM_PER_MILLIGRAM
    }

    /** 单次可染布长 = 缸面可铺面积 ÷ 布幅宽；幅宽常量恒正，不存在除零 */
    fun dyeableLengthOf(area: Double): Double {
        return area * BATH_COVERAGE / CLOTH_WIDTH_METRE
    }
}

/** 水的密度（千克/立方米）：染液重量按清水密度估算，带靛汁的偏差另记台账 */
const val WATER_DENSITY_KG_PER_M3 = 1000.0

/** 两次浸染之间的氧化停歇分钟数：靛蓝须出缸接触空气氧化显色后再入缸 */
const val OXIDATION_REST_MINUTES = 15.0

/** 铺布安全系数：缸面留一成余地给撩布与翻动，实际铺布按九成折算 */
const val SAFETY_FACTOR = 0.9

/** 单缸单次布量上限（米）：超过此长度即便容量允许也分缸，便于手工操作 */
const val CLOTH_LENGTH_MAX = 120.0

/** 完整形制档案：评估结果之外补记液重、铺布比率、停歇建议与安全容量 */
data class VatFormProfile(
    val result: VatFormResult,
    val liquidWeightKg: Double,
    val fitRatio: Double,
    val restMinutes: Double,
    val safeCapacity: Double
)

/** 派生指标纯函数集：Host 与 Stats 共用，口径只在此处维护，避免两处漂移 */
object VatFormMetrics {

    /** 染液重量（千克）= 体积 × 水密度；体积为 0 时重量自然为 0 */
    fun liquidWeightKg(volumeCubicMetre: Double): Double {
        return volumeCubicMetre * WATER_DENSITY_KG_PER_M3
    }

    /** 铺布比率 = 拟染布长 ÷ 可染布长；容量为 0 时回 0，避免除零 */
    fun fitRatio(cloth: Double, capacity: Double): Double {
        if (capacity <= 0.0) return 0.0
        return cloth / capacity
    }

    /** 氧化停歇建议 = 次数 × 单次停歇分钟；次数为负钳到 0，不停歇 */
    fun restMinutes(dips: Int): Double {
        return dips.coerceAtLeast(0) * OXIDATION_REST_MINUTES
    }

    /** 安全容量 = 理论可染布长 × 铺布安全系数；系数恒正，不会缩成负容量 */
    fun safeCapacity(capacity: Double): Double {
        return capacity * SAFETY_FACTOR
    }
}
