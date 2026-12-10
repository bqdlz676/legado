package io.legado.app.core.host.bronzeblank

/**
 * bronzeblank 空态兜底模型：六种缺测与极端输入各归一种确定对象。
 * 为什么 kind 单独成枚举：图谱卡片要按兜底类型区分展示文案，归一标志标记是否被换算过，
 * 不允许调用方靠判尺寸猜类型，避免空态页面渲染分支互相串味。
 */

/** 兜底默认口径：缺测时用一套常见中小型礼器尺寸占位，保证下游比例计算有值可算。 */
const val BLANK_DEFAULT_RIM: Double = 100.0
const val BLANK_DEFAULT_BELLY: Double = 60.0
const val BLANK_DEFAULT_LEG: Double = 30.0

/** 兜底量程下限：小于该值的正尺寸按极小钳制处理。 */
const val BLANK_MIN_MM: Double = 1.0

/** 兜底量程上限：大于该值的尺寸按极大钳制处理。 */
const val BLANK_MAX_MM: Double = 5000.0

/** 空态类型：六种兜底加正常态，覆盖规格里列出的全部输入形态。 */
enum class BlankKind(val label: String) {
    EMPTY_SAMPLE("空采样"),
    SINGLE_VALUE("单值重复"),
    ZERO_BELLY("零腹深"),
    ALL_NAN("全缺测归一"),
    HUGE_CLAMPED("极大钳制"),
    TINY_CLAMPED("极小钳制"),
    NORMAL("正常采样")
}

/** 兜底错误码：保留给未知类型与非法兜底请求，正常归一不记错误。 */
enum class BlankError(val code: String, val message: String) {
    OK("B00", "兜底有效"),
    ILLEGAL_FALLBACK("B01", "兜底请求参数非法"),
    UNKNOWN_KIND("B02", "空态类型未识别")
}

/** 兜底采样：归一标志为真表示尺寸经过换算或钳制，note 记录来由供复核。 */
data class BlankSample(
    val rimDiameter: Double,
    val bellyDepth: Double,
    val legHeight: Double,
    val kind: BlankKind,
    val normalized: Boolean,
    val note: String
)

/** 空态汇总口径：按类型分桶，兜底数与正常数分开统计，确定性标志恒为真。 */
data class BlankStats(
    val total: Int,
    val fallbackCount: Int,
    val normalCount: Int,
    val byKind: Map<BlankKind, Int>,
    val deterministic: Boolean
)

/** 兜底口径参照：每种空态对应的归一动作说明，供卡片脚注解释来由。 */
data class BlankRoute(val kind: BlankKind, val action: String)

/** 路由动作表：与 Host 六个兜底分支一一对应，文案集中维护避免散落各分支。 */
fun blankRoutes(): List<BlankRoute> {
    return listOf(
        BlankRoute(BlankKind.EMPTY_SAMPLE, "三元组全零，占位默认口径"),
        BlankRoute(BlankKind.SINGLE_VALUE, "单值复制三维"),
        BlankRoute(BlankKind.ZERO_BELLY, "腹深记零，余件回默认"),
        BlankRoute(BlankKind.ALL_NAN, "缺测归一默认口径"),
        BlankRoute(BlankKind.HUGE_CLAMPED, "超上限钳到极大值"),
        BlankRoute(BlankKind.TINY_CLAMPED, "低于下限钳到极小值"),
        BlankRoute(BlankKind.NORMAL, "原样登记")
    )
}

/** 默认口径三元组：集中导出，Host 与测试引用同一组占位值，避免默认值漂移。 */
fun defaultTriple(): Triple<Double, Double, Double> {
    return Triple(BLANK_DEFAULT_RIM, BLANK_DEFAULT_BELLY, BLANK_DEFAULT_LEG)
}

/** 兜底类型总数：含正常态在内的全部枚举数，供空态概览校验分支完整性。 */
fun blankKindCount(): Int {
    return BlankKind.values().size
}
