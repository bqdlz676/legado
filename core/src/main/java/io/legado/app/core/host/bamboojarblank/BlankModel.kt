package io.legado.app.core.host.bamboojarblank

/**
 * 兜底故障类型：覆盖空器形、零底径、负高、全 NaN、极巨、极微六种输入。
 * NONE 表示输入通过兜底检查，可进入正常几何注记。
 */
enum class BlankFault(val label: String) {
    /** 正常输入，未触发兜底。 */
    NONE("形制成立"),

    /** 空器形：四个参数全缺（null）。 */
    EMPTY_FORM("空器形"),

    /** 零底径：底径为零，器壁退化为锥面无圈足。 */
    ZERO_BOTTOM("零底径"),

    /** 负高：高度为负，几何方向不成立。 */
    NEG_HEIGHT("负高"),

    /** 参数全 NaN：字段都在但数值全是非数值。 */
    ALL_NAN("参数全 NaN"),

    /** 极巨：任一参数超过工程上限。 */
    OVERSIZE("极巨超上限"),

    /** 极微：任一正值参数低于工程下限。 */
    UNDERSIZE("极微低于下限")
}

/** 兜底输入：四个参数均可空，用来模拟脏数据与缺字段场景。 */
data class BlankInput(
    /** 口径，厘米；可空。 */
    val topDiameter: Double?,
    /** 底径，厘米；可空。 */
    val bottomDiameter: Double?,
    /** 高，厘米；可空。 */
    val height: Double?,
    /** 篾距，厘米；可空。 */
    val stripSpacing: Double?
)

/** 故障严重度分级：用于返工排序，级别越高越优先处理。 */
enum class BlankSeverity {
    /** 正常，无需返工。 */
    NONE,

    /** 轻度：越界类，参数方向成立只是尺寸出格。 */
    LIGHT,

    /** 中度：几何退化，零底径或负高。 */
    MEDIUM,

    /** 重度：数据不可用，空器形或全 NaN。 */
    SEVERE
}

/** 兜底结果模型：故障类型、修复值与安全几何量全部为确定对象。 */
data class BlankResult(
    /** 命中的故障类型；正常为 NONE。 */
    val fault: BlankFault,
    /** 修复后口径，厘米；脏值修复为确定默认值。 */
    val repairedTop: Double,
    /** 修复后底径，厘米。 */
    val repairedBottom: Double,
    /** 修复后高，厘米。 */
    val repairedHeight: Double,
    /** 修复后篾距，厘米。 */
    val repairedSpacing: Double,
    /** 安全侧面积，平方厘米；兜底态一律记零，不算危险几何量。 */
    val safeArea: Double,
    /** 处置注记：说明命中哪条兜底与修复口径。 */
    val note: String,
    /** 故障严重度；正常态为 NONE。 */
    val severity: BlankSeverity = BlankSeverity.NONE
)

/** 兜底判定的工程界限：与形制包同一套量纲，厘米。 */
object BlankBounds {
    /** 直径/高下限：低于此值视为极微。 */
    const val MIN_DIM = 1e-6

    /** 直径/高上限：高于此值视为极巨。 */
    const val MAX_DIM = 1e4

    /** 篾距下限。 */
    const val MIN_SPACING = 0.01

    /** 篾距上限。 */
    const val MAX_SPACING = 10.0
}
