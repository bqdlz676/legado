package io.legado.app.core.host.ashpitblank

// 本包只做石灰窑参数的六种兜底注记：空窑体、零窑径、负窑高、全 NaN、
// 极巨、极微六类输入各自返回确定对象；禁止 null、禁止抛异常。
// 纯 JVM 口径：无平台依赖、无随机、无系统钟。

/** 兜底类别：六类异常输入加一类正常态，逐一对账。 */
enum class BlankKind(val label: String) {
    /** 正常入参：三项均在量程内。 */
    VALID("正常"),

    /** 空窑体：三项全为零，等于没有窑也没有料。 */
    EMPTY_BODY("空窑体"),

    /** 零窑径：口径缺失，窑体不成形。 */
    ZERO_DIAMETER("零窑径"),

    /** 负窑高：竖向尺度为负，几何上不成立。 */
    NEGATIVE_HEIGHT("负窑高"),

    /** 参数全 NaN：三项度量全部缺失。 */
    ALL_NAN("全 NaN"),

    /** 极巨：任一项超上限，超出经验量程。 */
    OVERSIZED("极巨"),

    /** 极微：任一项低于下限（含负值装料），不构成有效窑次。 */
    UNDERSIZED("极微")
}

/** 严重度：按异常对窑次的影响程度分级，便于上层决定提示还是拦截。 */
enum class Severity(val label: String) {
    /** 正常：无修复动作。 */
    NORMAL("正常"),

    /** 提示：单项偏离量程，兜底后可继续参考。 */
    NOTICE("提示"),

    /** 告警：几何口径不成立，需人工复核。 */
    WARNING("告警"),

    /** 严重：整窑参数缺失或为空，不能直接投产。 */
    SEVERE("严重")
}

/** 单字段修复记录：原值、兜底值与是否被替换，逐字段留痕。 */
data class FieldRepair(
    val field: String,
    val before: Double,
    val after: Double,
    val repaired: Boolean
)

/** 输入规格：窑径、窑高、装料量；允许携带 NaN 与越界值，由兜底层归一。 */
data class AshpitBlankSpec(
    val diameterM: Double,
    val heightM: Double,
    val chargeTons: Double
)

/** 兜底对象：归一后的确定数值、命中类别、严重度、修复字段数与逐字段留痕；永不为 null。 */
data class AshpitBlankFallback(
    val diameterM: Double,
    val heightM: Double,
    val chargeTons: Double,
    val kind: BlankKind,
    val severity: Severity,
    val repairedCount: Int,
    val repairs: List<FieldRepair>
)

/** 宿主状态机：空闲 → 已兜底；本包不设失败态，任何入参都能落到确定对象。 */
sealed class AshpitBlankState {
    /** 尚未收到任何规格。 */
    data object Idle : AshpitBlankState()

    /** 兜底完成：携带原始规格与归一后的对象。 */
    data class Resolved(val spec: AshpitBlankSpec, val fallback: AshpitBlankFallback) : AshpitBlankState()
}

/** 宿主可接收的事件。 */
sealed class AshpitBlankEvent {
    /** 提交规格请求兜底归一。 */
    data class Resolve(val spec: AshpitBlankSpec) : AshpitBlankEvent()

    /** 复位到空闲态并清空累计。 */
    data object Reset : AshpitBlankEvent()
}

/** 量程与兜底常数：上下限沿用竖窑经验口径；默认值用于替换非法项。 */
object AshpitBlankConst {
    /** 窑径下限。 */
    const val MIN_DIAMETER_M: Double = 0.1

    /** 窑径上限。 */
    const val MAX_DIAMETER_M: Double = 30.0

    /** 窑高下限。 */
    const val MIN_HEIGHT_M: Double = 0.1

    /** 窑高上限。 */
    const val MAX_HEIGHT_M: Double = 60.0

    /** 装料量下限。 */
    const val MIN_CHARGE_TONS: Double = 0.0

    /** 装料量上限。 */
    const val MAX_CHARGE_TONS: Double = 500.0

    /** 窑径兜底默认值：常规小竖窑口径。 */
    const val DEFAULT_DIAMETER_M: Double = 2.0

    /** 窑高兜底默认值：常规小竖窑高度。 */
    const val DEFAULT_HEIGHT_M: Double = 4.0

    /** 装料量兜底默认值：常规单窑装料。 */
    const val DEFAULT_CHARGE_TONS: Double = 1.0

    /** 窑径字段名：留痕记录用，避免硬编码散落各处。 */
    const val FIELD_DIAMETER: String = "diameter"

    /** 窑高字段名。 */
    const val FIELD_HEIGHT: String = "height"

    /** 装料字段名。 */
    const val FIELD_CHARGE: String = "charge"
}
