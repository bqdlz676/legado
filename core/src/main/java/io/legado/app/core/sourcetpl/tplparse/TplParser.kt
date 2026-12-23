package io.legado.app.core.sourcetpl.tplparse

/**
 * 书源模板解析器：把原文切成字面片段与占位符节点（纯 JVM 纯函数，不持运行时状态）。
 *
 * 〔职责边界〕本件只做识别与标注，不查上下文、不取值、不填充；取值归 tplfill 子包，
 * 报错与修复建议归 tplcheck 子包。三包同概念件按 FQN 隔离，互不引用。
 *
 * 〔兜底口径〕
 * - 未闭合 `{{` 扫到串尾仍无匹配 `}}`：剩余原文整体回落字面节点，不抛异常、不丢字符。
 * - 键名非法（含花括号 / 空格 / 空串）：占位节点仍记录，[TplToken.Placeholder.valid] 置 false，
 *   留给填充 / 校验侧处置；解析层不因坏键中断。
 * - 嵌套：开闭标记按配对计数定层；body 内再出现 `{{` 标 depth=2；点路径键标 [TplKind.NESTED]。
 *
 * 〔纯函数承诺〕不修改入参、不读时钟 / 日志 / 随机；同输入必出同一份分词序列。
 */
object TplParser {

    /**
     * 解析模板原文。
     * @param raw 模板原文；null 不出现，调用方传空串时返回空结果。
     */
    fun parse(raw: String): TplParseResult {
        val tokens = mutableListOf<TplToken>()
        var i = 0
        var litStart = 0
        var unclosed = false
        val n = raw.length

        while (i < n) {
            if (raw.startsWith(TplPattern.OPEN, i)) {
                val openStart = i
                var balance = 1
                var j = i + TplPattern.OPEN.length
                // 按开闭标记配对计数；遇到嵌套 `{{` 加层，遇到 `}}` 降层，降到 0 即闭合。
                while (j < n && balance > 0) {
                    when {
                        raw.startsWith(TplPattern.OPEN, j) -> { balance += 1; j += TplPattern.OPEN.length }
                        raw.startsWith(TplPattern.CLOSE, j) -> { balance -= 1; j += TplPattern.CLOSE.length }
                        else -> j += 1
                    }
                }
                if (balance > 0) {
                    // 未闭合：剩余原文整体作字面保留，跳出扫描，不抛异常。
                    unclosed = true
                    break
                }
                val body = raw.substring(openStart + TplPattern.OPEN.length, j - TplPattern.CLOSE.length)
                if (openStart > litStart) {
                    tokens.add(TplToken.Literal(raw.substring(litStart, openStart), litStart, openStart))
                }
                val trimmed = body.trim()
                val hasNested = body.contains(TplPattern.OPEN)
                val depthLevel = if (hasNested) 2 else 1
                tokens.add(
                    TplToken.Placeholder(
                        key = trimmed,
                        raw = raw.substring(openStart, j),
                        kind = TplKind.classify(trimmed),
                        depth = depthLevel,
                        valid = TplPattern.isValidKey(trimmed),
                        start = openStart,
                        end = j,
                    ),
                )
                i = j
                litStart = i
            } else {
                i += 1
            }
        }
        if (litStart < n) {
            tokens.add(TplToken.Literal(raw.substring(litStart), litStart, n))
        }
        return TplParseResult(tokens = tokens.toList(), hasUnclosed = unclosed)
    }
}

/**
 * 解析结果；不可变。
 *
 * @param tokens 分词序列，字面与占位首尾相接，可拼回原文
 * @param hasUnclosed 原文是否存在未闭合占位；true 时尾部字符按字面保留
 */
data class TplParseResult(
    val tokens: List<TplToken>,
    val hasUnclosed: Boolean,
) {
    /** 全部占位节点，按原文顺序。 */
    val placeholders: List<TplToken.Placeholder>
        get() = tokens.filterIsInstance<TplToken.Placeholder>()

    /** 全部字面片段，按原文顺序。 */
    val literals: List<TplToken.Literal>
        get() = tokens.filterIsInstance<TplToken.Literal>()

    /** 占位节点个数。 */
    val placeholderCount: Int get() = placeholders.size

    /** 字面片段个数。 */
    val literalCount: Int get() = literals.size
}
