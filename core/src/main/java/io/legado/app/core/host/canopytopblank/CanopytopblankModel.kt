package io.legado.app.core.host.canopytopblank

import kotlin.math.isNaN

/**
 * 六种兜底注记模型。
 * 口径：空伞骨、零半径、负伞杆长、参数全 NaN、极巨（超上限）、极微（低于下限）
 * 六种输入各返回确定对象；禁止 null，禁止抛异常，兜底数值落在工艺常规范畴内。
 */

/** 缺陷类别；NONE 表示输入正常。顺序即统计计数表的下标顺序。 */
enum class BlankDefect(val label: String) {
    EMPTY_RIBS("空伞骨"),
    ZERO_RADIUS("零半径"),
    NEGATIVE_ROD("负伞杆长"),
    ALL_NAN("参数全 NaN"),
    OVERSIZED("极巨超限"),
    UNDERSIZED("极微低于下限"),
    NONE("无缺陷"),
}

/** 错误码：0 无缺陷，1–6 对应六类兜底。 */
object BlankErrorCode {
    const val OK = 0
    const val EMPTY_RIBS = 1
    const val ZERO_RADIUS = 2
    const val NEGATIVE_ROD = 3
    const val ALL_NAN = 4
    const val OVERSIZED = 5
    const val UNDERSIZED = 6
}

/** 工艺区间与兜底缺省值；单位米。兜底取传统常规范畴内的中间值。 */
object BlankSpec {
    const val RIBS_MIN = 4
    const val RIBS_MAX = 32
    const val RADIUS_MIN = 0.10
    const val RADIUS_MAX = 0.80
    const val ROD_MIN = 0.30
    const val ROD_MAX = 1.50
    const val SHEET_AREA = 0.05
    const val FALLBACK_RIBS = 8
    const val FALLBACK_RADIUS = 0.30
    const val FALLBACK_ROD = 0.60

    /** 兜底骨数是否在合法区间，供宿主与测试复用。 */
    fun ribsInRange(ribs: Int): Boolean = ribs in RIBS_MIN..RIBS_MAX

    /** 兜底半径是否在合法区间。 */
    fun radiusInRange(radius: Double): Boolean =
        !radius.isNaN() && radius >= RADIUS_MIN && radius <= RADIUS_MAX

    /** 兜底杆长是否在合法区间。 */
    fun rodInRange(rodLength: Double): Boolean =
        !rodLength.isNaN() && rodLength >= ROD_MIN && rodLength <= ROD_MAX
}

/** 兜底输入：伞骨数、伞面半径、伞杆长。 */
data class BlankInput(
    val ribs: Int,
    val radius: Double,
    val rodLength: Double,
)

/**
 * 兜底确定对象。
 * 无论原输入如何，fallback 都给一套落在区间内的可用数值，面积与用纸由缺省半径推算。
 */
data class BlankFallback(
    val ribs: Int,
    val radius: Double,
    val rodLength: Double,
    val area: Double,
    val paperCount: Int,
)

/** 缺陷目录条目：类别、标签、错误码与兜底口径，供上层展示与分流。 */
data class BlankCatalog(
    val defect: BlankDefect,
    val label: String,
    val code: Int,
    val note: String,
)

/**
 * 兜底派生视图：是否触发兜底、兜底骨数/半径/杆长，供卡片与占位渲染直出。
 */
data class BlankView(
    val defect: BlankDefect,
    val triggered: Boolean,
    val fallbackRibs: Int,
    val fallbackRadius: Double,
    val fallbackRod: Double,
)

/** 兜底结果：缺陷类别 + 确定兜底对象 + 注记；code 与 defect 一一对应。 */
data class BlankResult(
    val code: Int,
    val defect: BlankDefect,
    val fallback: BlankFallback,
    val message: String,
) {
    val ok: Boolean
        get() = defect == BlankDefect.NONE
}

/** 兜底统计快照条目。 */
data class BlankSample(
    val defect: BlankDefect,
    val ok: Boolean,
)

/** 兜底口径说明。 */
object BlankBasis {
    const val PRIORITY_NOTE = "判定优先级：全 NaN → 空骨 → 零半径 → 负杆 → 极巨 → 极微"
    const val FALLBACK_NOTE = "兜底数值固定为八骨、半径 0.30 米、杆长 0.60 米，可直接用于占位渲染"
    const val CATALOG_NOTE = "六类缺陷各有确定错误码与兜底口径，不允许返回 null 或抛异常"
}
