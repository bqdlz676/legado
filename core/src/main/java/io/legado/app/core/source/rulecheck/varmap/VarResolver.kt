package io.legado.app.core.source.rulecheck.varmap

/**
 * 双花括号变量占位解析器（纯 JVM 纯函数）。
 *
 * 口径：
 * - 命中变量表的键代入值；缺失键保 `{{key}}` 原样并留痕，不替换为空串。
 * - 嵌套占位：代入值中再次出现的 `{{...}}` 逐层展开，上限 [VarPattern.MAX_DEPTH]。
 * - 注入防护：代入值中的 `< > & " '` 做 Unicode 转义，防止下游 HTML/脚本注入。
 *
 * 〔纯函数承诺〕不修改入参、不读时钟/日志/随机；时间一律走 [nowMs] 入参。
 */
object VarResolver {

    /** 注入风险字符 → Unicode 转义；转义表固定，便于测试逐字符核对。 */
    private val ESCAPE_TABLE: Map<Char, String> = mapOf(
        '<' to "\\u003C",
        '>' to "\\u003E",
        '&' to "\\u0026",
        '"' to "\\u0022",
        '\'' to "\\u0027",
    )

    /**
     * 解析模板。
     * @param raw 模板原文
     * @param vars 变量表；键存在但值为空串视为已提供，不计缺失
     * @param nowMs 调用方传入的时间戳，仅写入留痕，不参与判定
     */
    fun resolve(raw: String, vars: Map<String, String>, nowMs: Long): VarResult {
        val traces = mutableListOf<VarTrace>()
        val text = expand(raw, vars, depth = 1, nowMs, traces)
        return VarResult(text, traces.toList())
    }

    /** 逐层扫描段内占位符；depth 为当前层号，超限则保原样留痕。 */
    private fun expand(
        segment: String,
        vars: Map<String, String>,
        depth: Int,
        nowMs: Long,
        traces: MutableList<VarTrace>,
    ): String {
        val builder = StringBuilder()
        var cursor = 0
        for (match in VarPattern.PLACEHOLDER.findAll(segment)) {
            // 占位符之前的字面片段直接透传，不做二次扫描。
            builder.append(segment, cursor, match.range.first)
            val key = match.groupValues[1]
            val rawToken = match.value
            when {
                !VarPattern.isValidKey(key) -> {
                    traces.add(VarTrace(VarTraceKind.INVALID_KEY, key, rawToken, "键名含非法字符", nowMs))
                    builder.append(rawToken) // 非法键保原样，不查表
                }
                !vars.containsKey(key) -> {
                    traces.add(VarTrace(VarTraceKind.MISSING, key, rawToken, "变量表未提供该键", nowMs))
                    builder.append(rawToken) // 缺失保原样，与 rule 包空串口径区分
                }
                depth > VarPattern.MAX_DEPTH -> {
                    traces.add(
                        VarTrace(
                            VarTraceKind.NESTING_LIMIT,
                            key,
                            rawToken,
                            "超过嵌套上限 ${VarPattern.MAX_DEPTH}",
                            nowMs,
                        ),
                    )
                    builder.append(rawToken)
                }
                else -> {
                    val substituted = escape(vars.getValue(key), key, nowMs, traces)
                    // 代入值仍含占位符则再展开一层；内层失败各自留痕保原样。
                    builder.append(expand(substituted, vars, depth + 1, nowMs, traces))
                }
            }
            cursor = match.range.last + 1
        }
        builder.append(segment, cursor, segment.length)
        return builder.toString()
    }

    /** 对代入值做注入字符转义；发生转义时记一条 ESCAPED 留痕。 */
    private fun escape(
        value: String,
        key: String,
        nowMs: Long,
        traces: MutableList<VarTrace>,
    ): String {
        val out = StringBuilder()
        var escapedAny = false
        value.forEach { ch ->
            val mapped = ESCAPE_TABLE[ch]
            if (mapped != null) {
                out.append(mapped)
                escapedAny = true
            } else {
                out.append(ch)
            }
        }
        if (escapedAny) {
            traces.add(VarTrace(VarTraceKind.ESCAPED, key, value, "代入值含注入风险字符，已转义", nowMs))
        }
        return out.toString()
    }
}
