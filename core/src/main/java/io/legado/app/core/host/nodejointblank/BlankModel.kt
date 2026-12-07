package io.legado.app.core.host.nodejointblank

// 六种兜底模型：空竹段、零壁厚、负节长、参数全 NaN、极巨、极微。
// 每种输入都有确定回落路径；模型只定义类型、常量与信封，回落规则落在 Host，夹取口径落在 Stats。

/** 六种兜底输入类型；枚举顺序即 Host 内分派顺序，测试按此顺序覆盖。 */
enum class BlankKind(val label: String) {
    EMPTY_SEGMENT("空竹段"),
    ZERO_WALL("零壁厚"),
    NEGATIVE_LENGTH("负节长"),
    ALL_NAN("参数全 NaN"),
    HUGE("极巨超上限"),
    TINY("极微低于下限");
}

/** 错误码口径：0 表示已回落为安全默认值，1 表示类型未识别。
 *  兜底包不向调用方抛异常，未识别类型也返回默认对象并记码。 */
object BlankCode {
    const val OK_FALLBACK = 0
    const val ERR_UNKNOWN_KIND = 1
}

/** 本地可加工区间（毫米）。
 *  为什么本包自带一份而不引用形制包：兜底层要能独立成立，
 *  上游包缺失或改口径时，六种回落仍按本包常量收敛，不产生跨包耦合。 */
object BlankBound {
    const val DIA_MIN = 10.0
    const val DIA_MAX = 500.0
    const val WALL_MIN = 0.5
    const val WALL_MAX = 200.0
    const val LEN_MIN = 10.0
    const val LEN_MAX = 5000.0
}

/** 兜底入参：类型加三个原始数值；原始值可能为 0、负数、NaN 或越界大数。 */
data class BlankInput(
    val kind: BlankKind,
    val diameter: Double,
    val wall: Double,
    val length: Double
)

/** 回落安全值：夹取或替换后的直径、壁厚、总长，clamped 标记是否做过修正，
 *  note 记录回落原因，供上层展示兜底来源。 */
data class BlankSafe(
    val safeDiameter: Double,
    val safeWall: Double,
    val safeLength: Double,
    val clamped: Boolean,
    val note: String
)

/** 兜底结果信封：code 判读口径，kind 记录类型，safe 恒非空。 */
data class BlankResult(
    val code: Int,
    val kind: BlankKind,
    val safe: BlankSafe
)

/** 被兜底的三个字段；Stats 按字段取上下限与默认值，避免在各分支里重复写常量。 */
enum class BlankField(val label: String) {
    DIAMETER("直径"),
    WALL("壁厚"),
    LENGTH("总长");
}

/** 批次兜底汇总：总条数、发生修正条数、各字段被夹取次数。
 *  计数表初始化为三字段零，空批次返回全零汇总对象。 */
data class BlankBatchSummary(
    val total: Int,
    val fallbackCount: Int,
    val diameterFixes: Int,
    val wallFixes: Int,
    val lengthFixes: Int
)
