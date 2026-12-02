package io.legado.app.core.quote

/**
 * 引文窗口截取的模型与封闭状态族：以命中区间为中心在正文中裁出居中窗口，标注前后省略号
 * 与避让词中切分的回退量。
 *
 * 为什么存在：WB09 [QuoteExcerptor] 只处理「用户选区本身」的清洗、归一与截断；本件面向
 * 「命中位置周边的上下文窗口」——在长正文里把命中区间居中展开到窗口上限，优先落在句读 /
 * 段末边界，切进词中时向内回退到最近空白或标点并记录回退量，首尾触全文边界则不加省略号。
 * 本件不持有平台类型、不读时钟与全局状态，core 零 `android.*` / `androidx.*` /
 * `io.legado.app.ui.*` import，纯 JVM 可被单测。
 *
 * 〔偏移口径〕一律为字符偏移（0 起始，半开区间 [start, end)），与章节正文字符序列对齐，
 * 不按字节偏移；回退量为避让词中切分所让出的码元数，恒 ≥ 0。
 */

/**
 * 窗口模型：半开区间 [start, end) 相对原正文；省略标志表示该侧仍有未纳入窗口的正文；
 * [fallbackChars] 为左右两侧向内回退到边界所让出的码元数之和，恒 ≥ 0。
 *
 * @property start 窗口起始字符偏移（含）
 * @property end 窗口结束字符偏移（不含）
 * @property leadingEllipsis 窗口左侧未覆盖全文起点，需在窗口前补前置省略号
 * @property trailingEllipsis 窗口右侧未覆盖全文终点，需在窗口后补后置省略号
 * @property fallbackChars 避让词中切分的回退量（左右两侧合计，非负）
 */
data class QuoteWindowModel(
    val start: Int,
    val end: Int,
    val leadingEllipsis: Boolean,
    val trailingEllipsis: Boolean,
    val fallbackChars: Int,
) {
    /** 窗口内码元数（半开区间长度）。 */
    val length: Int get() = end - start
}

/**
 * 拒绝原因码：封闭枚举，区分空区间 / 起止倒挂 / 窗口上限非法 / 越界，禁裸字符串兜底、
 * 禁把几何非法与越界混进同一分支。
 */
enum class WindowReason {
    /** 空区间：命中起点等于终点，无命中片段可居中。 */
    EMPTY_INTERVAL,

    /** 起止倒挂：起点 / 终点为负，或终点早于起点。 */
    INVERTED_BOUNDS,

    /** 窗口上限非法：上限 ≤ 0，或超过硬守卫上限 2000 个码元。 */
    INVALID_CAP,

    /** 越界：命中起点 / 终点落在正文长度之外；不静默裁剪到正文长度以内。 */
    OUT_OF_RANGE,
}

/**
 * 窗口截取封闭结果族：全文可容 / 窗口截取 / 超长拒绝 / 拒绝各有封闭分支，禁 `null` 字段、
 * 禁抛异常、禁静默降级、禁空白态；同输入两次调用逐字段一致。
 */
sealed interface QuoteWindowResult {

    /** 全文可容：正文不超过窗口上限，整段返回，前后均无省略号。 */
    data class FullText(val model: QuoteWindowModel) : QuoteWindowResult

    /** 窗口截取：命中区间居中；双省略标志与回退量见 [model]。 */
    data class Window(val model: QuoteWindowModel) : QuoteWindowResult

    /**
     * 超长拒绝：命中区间长度超过硬守卫上限，整段拒绝、不做前缀裁剪；[requested] 为命中
     * 区间码元数，[limit] 为硬守卫上限，[reason] 留痕畸形输入上下文。
     */
    data class TooLong(
        val requested: Int,
        val limit: Int,
        val reason: String,
    ) : QuoteWindowResult

    /** 拒绝：[reasonCode] 为封闭原因码，[reason] 为人话留痕，待补齐后可重试。 */
    data class Rejected(
        val reasonCode: WindowReason,
        val reason: String,
    ) : QuoteWindowResult
}

/**
 * 截取请求事件：一次窗口截取的不可变输入，[QuoteWindowCutter] 据此推进状态机；事件本身
 * 不携带可变状态，保证同请求两次截取结果确定。
 *
 * @property text 章节正文全文；命中偏移相对它计算
 * @property hitStart 命中区间起点字符偏移（含）
 * @property hitEnd 命中区间终点字符偏移（不含）
 * @property maxChars 窗口上限码元数；默认由 [QuoteWindowCutter.DEFAULT_WINDOW_CHARS] 给定
 */
data class WindowRequest(
    val text: String,
    val hitStart: Int,
    val hitEnd: Int,
    val maxChars: Int,
)
