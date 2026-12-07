package io.legado.app.core.host.teacupblank

/**
 * 空规格兜底模型：六种异常输入（空规格/零投茶/负厚/全 NaN/极巨/极微）各落确定归因，
 * 输出确定对象，字段不允许 null，运行不允许崩。
 *
 * 为什么兜底独立成包：上层泡茶流程在数据缺失、缓存失败、手滑输参时都会进到这里；
 * 若各模块各自判空，口径会散落。本包把“坏输入怎么落”收口成一张归因表，Host 只查表归一。
 */

/** 兜底归因码：OK 为合法；其余一一对应六种异常输入。 */
enum class BlankReason {
    OK,
    EMPTY_SPEC,
    ZERO_TEA,
    NEGATIVE_THICKNESS,
    ALL_NAN,
    EXTREME_HUGE,
    EXTREME_TINY,
}

/** 严重度：OK 正常；SOFT 可补填后继续；FATAL 必须重填，不能带坏参数进冲泡流程。 */
enum class Severity {
    OK,
    SOFT,
    FATAL,
}

/** 责任字段：归因落到具体哪一项入参，便于前端定位高亮；NONE 表示合法或三项同责。 */
enum class FieldBlame {
    NONE,
    DIAMETER,
    THICKNESS,
    TEA,
}

/** 兜底输入：直径 mm、厚度 mm、投茶量 g，全用 Double 承接 NaN 与极端值探测。 */
data class BlankInput(
    val diameterMm: Double,
    val thicknessMm: Double,
    val teaGrams: Double,
)

/**
 * 归一结果：reason 为归因码；三个 Safe 字段为归一后的安全值（非法回落 0.0 或夹到界内）；
 * severity 为严重度，blame 为责任字段，handled 恒 true——六种坏输入都已被本包接住。
 * 为什么 Safe 用基本类型而非可空类型：调用方解构即取，可空会把兜底再变成空指针风险。
 */
data class BlankResult(
    val reason: BlankReason,
    val diameterSafe: Double,
    val thicknessSafe: Double,
    val teaSafe: Double,
    val severity: Severity,
    val blame: FieldBlame,
    val handled: Boolean,
    val note: String,
) {
    companion object {
        /** 初始空态：尚未兜底时的确定对象，安全值全零，handled=false 表示未经过本包。 */
        fun initial(): BlankResult = BlankResult(
            reason = BlankReason.EMPTY_SPEC,
            diameterSafe = 0.0,
            thicknessSafe = 0.0,
            teaSafe = 0.0,
            severity = Severity.SOFT,
            blame = FieldBlame.NONE,
            handled = false,
            note = "尚未兜底",
        )
    }
}

/** 兜底处置建议：严重度 + 责任字段 + 人读动作，供前端提示条整卡取用。 */
data class FallbackPlan(
    val severity: Severity,
    val blame: FieldBlame,
    val action: String,
)

/** 批量兜底汇总：总数/合法/致命/可补填/是否全部接住，供一批规格分析后总览。 */
data class BatchSummary(
    val total: Int,
    val ok: Int,
    val fatal: Int,
    val soft: Int,
    val allHandled: Boolean,
)

/** 极端界：abs 大于 HUGE 判极巨；正数 abs 小于 TINY 判极微。 */
object BlankBounds {
    const val HUGE: Double = 1.0e9
    const val TINY: Double = 1.0e-9
    const val DIAMETER_SANE_MAX: Double = 500.0
    const val THICKNESS_SANE_MAX: Double = 100.0
    const val TEA_SANE_MAX: Double = 500.0
}
