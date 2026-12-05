package io.legado.app.core.a2.tpl2

/**
 * 三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：占位替换一次收口，无缺值与非法情形。
 * - [ASSUMED] 推定：变量缺省，按兜底串落位。
 * - [CLAMPED] 钳制：占位名超出长度上限，截断到上限内保留。
 * - [INVALID] 非法：未闭合占位、空名 / 非法名字符、嵌套占位。
 */
enum class Tpl2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单个占位回执。
 *
 * @param name 占位名；非法占位时为空串
 * @param raw 模板内原始占位片段（含 `${` 与 `}`），非法情形原样留痕
 * @param index 占位在模板中的序号（从 0 起）
 * @param resolved 是否在变量表中命中
 * @param mark 三态标记
 */
data class Tpl2Slot2(
    val name: String,
    val raw: String,
    val index: Int,
    val resolved: Boolean,
    val mark: Tpl2Mark2,
)

/**
 * 模板替换回执（只读）。
 *
 * @param output 单次替换后的成品串；插入值不再回扫占位
 * @param slots 占位回执列表
 * @param replacedCount 命中变量并替换的占位数
 * @param missingCount 缺省走兜底串的占位数
 * @param illegalCount 非法占位数（未闭合 / 空名 / 嵌套）
 * @param mark 三态标记
 */
data class Tpl2Result2(
    val output: String,
    val slots: List<Tpl2Slot2>,
    val replacedCount: Int,
    val missingCount: Int,
    val illegalCount: Int,
    val mark: Tpl2Mark2,
)
