package io.legado.app.core.host.skeinhankblank

import kotlin.math.PI

/**
 * 六种兜底模块（skeinhankblank）：空染缸 / 零液深 / 负布量 / 全 NaN / 极巨 / 极微。
 * 每种输入都返回确定对象：禁止 null、禁止抛异常；计量字段退化到 0 或边界值。
 */

/** 兜底类别：label 为台账展示名，kind 决定统计归桶 */
enum class BlankKind(val label: String) {
    /** 空染缸：缸径为零，没有液面 */
    EMPTY_VAT("空染缸"),

    /** 零液深：有缸体但液层为零，布浸不下去 */
    ZERO_DEPTH("零液深"),

    /** 负布量：记账方向反了，布量钳到零 */
    NEGATIVE_CLOTH("负布量"),

    /** 参数全 NaN：浮点脏值，全部计量退化 */
    ALL_NAN("参数全NaN"),

    /** 极巨：尺寸或布量超上限，钳到边界值 */
    EXTREME_HUGE("极巨超上限"),

    /** 极微：尺寸低于下限，按无有效缸体处理 */
    EXTREME_TINY("极微低于下限")
}

/** 兜底结果：字段恒有值；errorCode 对应类别，note 说明退化原因 */
data class BlankResult(
    val kind: BlankKind,
    val errorCode: Int,
    val surfaceArea: Double,
    val doDemandGrams: Double,
    val dyeableLength: Double,
    val clothAmount: Double,
    val note: String
)

/** 兜底错误码：10 起编，与其他模块码段错开便于排查 */
object BlankCode {
    /** 空染缸 */
    const val EMPTY_VAT = 10
    /** 零液深 */
    const val ZERO_DEPTH = 11
    /** 负布量 */
    const val NEGATIVE_CLOTH = 12
    /** 全 NaN 脏值 */
    const val ALL_NAN = 13
    /** 极巨超上限 */
    const val EXTREME_HUGE = 14
    /** 极微低于下限 */
    const val EXTREME_TINY = 15
}

/** 口径常量：与形制模块同口径，兜底钳边时按这套边界夹取 */
object BlankLimits {
    const val DIAMETER_MIN = 0.05
    const val DIAMETER_MAX = 4.0
    const val DEPTH_MIN = 0.01
    const val DEPTH_MAX = 1.5
    const val CLOTH_WIDTH = 0.45
    const val COVERAGE = 0.72
    const val DO_MG_PER_LITRE = 6.0
    const val LITRE_PER_M3 = 1000.0
    const val MG_PER_GRAM = 1000.0

    /** 参考直径（米）：零液深等无缸体入参时的几何参照，保证结果确定 */
    const val REFERENCE_DIAMETER = 1.0

    /** 液面面积纯几何：直径非正由调用方拦截，这里只算圆面积 */
    fun areaOf(diameter: Double): Double {
        val radius = diameter / 2.0
        return PI * radius * radius
    }
}

/** 兜底口径版本标记：台账标注本批兜底规则版本，便于回溯口径 */
const val BLANK_RULE_VERSION = "w1017"

/** 退化档案：类别、码、说明与是否全零，供汇总分桶与台账批注 */
data class BlankLedger(val kind: BlankKind, val code: Int, val note: String, val allZero: Boolean)

/** 兜底统一标注：所有退化结果在台账上带的共同前缀 */
const val BLANK_FALLBACK_TAG = "兜底"
