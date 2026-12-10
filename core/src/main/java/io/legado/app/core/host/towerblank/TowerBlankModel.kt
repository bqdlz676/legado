package io.legado.app.core.host.towerblank

/**
 * 退化场景坐标点。
 * 与 form 模块坐标同构，但本模块只做安全兜底，不做几何合法性落榜。
 */
data class TowerBlankPoint(val x: Double, val y: Double)

/**
 * 退化输入类别。
 * 分类顺序在 Host 层写死：空 → 单点 → 含 NaN → 段数超限 → 零长 → 极短 → 正常，
 * 类别之间不交叉，保证同输入永远落到同一档。
 */
enum class BlankCategory {
    NORMAL,
    EMPTY,
    SINGLE,
    ZERO_LENGTH,
    ALL_NAN,
    OVERFLOW,
    TOO_SHORT
}

/**
 * 安全兜底结果。
 * @param category 命中的退化类别；正常折线记 NORMAL
 * @param safeLength 安全总长，退化场景一律记 0.0，不回传 NaN
 * @param safeTurns 安全转折数，退化场景记 0
 * @param closure 安全围合度，截断在 [0,1]
 * @param fallbackUsed 实际启用的兜底手段注记，供排查空态来源
 * @param errorCode 0 正常；非 0 对应退化类别
 * @param pointCount 原始点数，原样带回便于复核分类
 */
data class BlankOutcome(
    val category: BlankCategory,
    val safeLength: Double,
    val safeTurns: Int,
    val closure: Double,
    val fallbackUsed: String,
    val errorCode: Int,
    val pointCount: Int
)

/** 段数超限阈值：超过该点数视为极多段，先截断再统计，防止长列表拖垮批次。 */
const val OVERFLOW_LIMIT = 10000

/** 极短阈值：总长小于该值视为退化短折线，围合度口径不再有意义。 */
const val SHORT_EPS = 1.0e-6

/** 类别总数固定为七：Stats 列序与测试断言以此为准。 */
const val CATEGORY_COUNT = 7
