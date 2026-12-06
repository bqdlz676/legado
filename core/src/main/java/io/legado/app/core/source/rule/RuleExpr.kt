package io.legado.app.core.source.rule

/**
 * 单步取数规则表达式（sealed 封闭四态）。
 *
 * 〔分工边界〕本层只做**规则表达**：把一条规则原文归类成带前缀的表达式并留存原文，
 * **不实现 CSS 选择器引擎、不实现 JSON 取值、不编译正则**；真正在页面 / 文本上跑匹配
 * 归后续执行层。这样规则定义与执行解耦，规则解析可纯 JVM 单测，执行层换实现不影响本件。
 *
 * 〔为什么坏语法要降级而不是报错〕书源规则来自线上存量与用户手填，前缀后空 payload、
 * 组号非数字、拼错前缀等病态输入很常见；解析阶段一旦抛异常，一条坏规则会拖垮整本书
 * 的目录解析。故口径是：识别不出合法形态就落 [RuleExpr.Literal] 原文直出，由健康度统计
 * 记账、摘要层提示，而不是中断流程。不抛异常、不静默吞掉——降级本身留痕在 [RuleExpr.Literal]。
 */
sealed interface RuleExpr {

    /** CSS 选择器步骤：只存选择器原文，本层不跑选择器匹配。 */
    data class Css(val selector: String) : RuleExpr

    /** JSON 路径步骤：只存路径原文，本层不做 JSON 解析与取值。 */
    data class Json(val path: String) : RuleExpr

    /**
     * 正则步骤。
     *
     * @param pattern 正则原文；本层不编译、不校验合法性，非法模式由执行层兜底
     * @param group 捕获组号，0 表示取整段匹配；非负整数
     */
    data class Regex(val pattern: String, val group: Int = 0) : RuleExpr

    /** 字面量步骤：无前缀、未识别前缀或语法瑕疵降级而来，原文按纯文本对待。 */
    data class Literal(val text: String) : RuleExpr
}

private const val PREFIX_CSS: String = "@css:"
private const val PREFIX_JSON: String = "@json:"
private const val PREFIX_REGEX: String = "@regex:"

/** 正则步骤可选后缀分隔符：`pattern##组号`；不写后缀时组号取 0。 */
private const val GROUP_SEPARATOR: String = "##"

/**
 * 解析单步规则原文。
 *
 * 前缀识别（先去首尾空白再匹配，大小写按字面）：
 * - `@css:` → [RuleExpr.Css]
 * - `@json:` → [RuleExpr.Json]
 * - `@regex:` → [RuleExpr.Regex]，可带 `##组号` 后缀
 * - 无前缀、前缀后 payload 为空、组号非法 → [RuleExpr.Literal]，不抛异常
 */
fun parseExpr(raw: String): RuleExpr {
    val trimmed = raw.trim()
    return when {
        trimmed.startsWith(PREFIX_CSS) -> {
            val payload = trimmed.removePrefix(PREFIX_CSS).trim()
            if (payload.isEmpty()) RuleExpr.Literal(trimmed) else RuleExpr.Css(payload)
        }
        trimmed.startsWith(PREFIX_JSON) -> {
            val payload = trimmed.removePrefix(PREFIX_JSON).trim()
            if (payload.isEmpty()) RuleExpr.Literal(trimmed) else RuleExpr.Json(payload)
        }
        trimmed.startsWith(PREFIX_REGEX) ->
            parseRegex(trimmed.removePrefix(PREFIX_REGEX).trim())
        else -> RuleExpr.Literal(trimmed)
    }
}

/** 解析 `@regex:` 后缀；pattern 为空或组号非非负整数时降级 [RuleExpr.Literal]。 */
private fun parseRegex(payload: String): RuleExpr {
    if (payload.isEmpty()) return RuleExpr.Literal(payload)

    val sepIndex = payload.lastIndexOf(GROUP_SEPARATOR)
    if (sepIndex < 0) return RuleExpr.Regex(payload, 0)

    val pattern = payload.substring(0, sepIndex).trim()
    val groupText = payload.substring(sepIndex + GROUP_SEPARATOR.length).trim()
    val group = groupText.toIntOrNull()
    if (pattern.isEmpty() || group == null || group < 0) {
        return RuleExpr.Literal(payload)
    }
    return RuleExpr.Regex(pattern, group)
}
