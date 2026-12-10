package io.legado.app.core.a2.srcrule2

/** 表达式支路：CSS 选择器、XPath、裸正则；前缀识别不出的归 INVALID。 */
enum class ExprKind {

    /** CSS 选择器支路，体为选择器串。 */
    CSS,

    /** XPath 支路，体为路径表达式。 */
    XPATH,

    /** 正则支路：无前缀裸串，或显式 @regex 前缀。 */
    REGEX,

    /** 兜底支路：空表达式或未知前缀，不进下游取值链路。 */
    INVALID,
}

/**
 * 拆解后的规则表达式回执。
 *
 * @param raw 原始表达式原文，留痕供上层回写修正
 * @param kind 识别出的支路
 * @param body 前缀之后的有效体；空表达式或非法前缀时为空串
 * @param invalid 无法识别（空表达式 / 未知前缀 / 前缀后缺体）的标记，上层统计可直接消费
 * @param reason 非法原因；有效表达式为空串，只留结论不抛异常到内核边界
 */
data class RuleExpr(
    val raw: String,
    val kind: ExprKind,
    val body: String,
    val invalid: Boolean,
    val reason: String,
)

/**
 * 规则表达式拆解器。
 *
 * 为什么只认三种前缀：选择器类规则必须带支路前缀才能决定下游用 CSS 还是 XPath 引擎；
 * 裸串没有前缀语义，统一收口为正则支路，避免把一段普通文本误判成选择器。
 * 未知前缀显式标 invalid 而不是猜成正则——猜错会让坏规则静默命中，排查时无处留痕。
 */
object ExprParser {

    /** CSS 前缀字面量；与 XPath、正则前缀并列，改前缀口径只动这里。 */
    const val PREFIX_CSS: String = "@css"

    /** XPath 前缀字面量。 */
    const val PREFIX_XPATH: String = "@xpath"

    /** 显式正则前缀字面量；裸串（无前缀）同样归正则支路。 */
    const val PREFIX_REGEX: String = "@regex"

    /**
     * 拆解单条表达式。
     *
     * 分隔符接受空格或冒号（`@css .title` 与 `@css:.title` 同口径）；前缀后缺有效体
     * 判 invalid，因为空体在任何支路都选不出东西，留到取值阶段只会得到空命中。
     */
    fun parse(raw: String): RuleExpr {
        if (raw.isBlank()) {
            return RuleExpr(raw, ExprKind.INVALID, "", invalid = true, reason = "空表达式")
        }
        val trimmed = raw.trim()
        if (!trimmed.startsWith("@")) {
            return RuleExpr(raw, ExprKind.REGEX, trimmed, invalid = false, reason = "")
        }

        val splitAt = separatorIndex(trimmed)
        val prefix = if (splitAt >= 0) trimmed.substring(0, splitAt) else trimmed
        val body = if (splitAt >= 0) trimmed.substring(splitAt + 1).trim() else ""

        val kind = when (prefix) {
            PREFIX_CSS -> ExprKind.CSS
            PREFIX_XPATH -> ExprKind.XPATH
            PREFIX_REGEX -> ExprKind.REGEX
            else -> ExprKind.INVALID
        }
        if (kind == ExprKind.INVALID) {
            return RuleExpr(raw, kind, body, invalid = true, reason = "未知前缀 $prefix")
        }
        if (body.isEmpty()) {
            return RuleExpr(raw, kind, body, invalid = true, reason = "前缀后缺体")
        }
        return RuleExpr(raw, kind, body, invalid = false, reason = "")
    }

    /** 找前缀与体之间的分隔符位置：空格优先，其次冒号；都没有返回 -1。 */
    private fun separatorIndex(text: String): Int {
        val space = text.indexOf(' ')
        val colon = text.indexOf(':')
        return when {
            space >= 0 && (colon < 0 || space < colon) -> space
            colon >= 0 -> colon
            else -> -1
        }
    }
}
