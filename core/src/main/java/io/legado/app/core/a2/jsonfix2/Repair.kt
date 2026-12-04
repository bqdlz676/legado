package io.legado.app.core.a2.jsonfix2

/**
 * 容错 JSON 修补结果。
 *
 * @param repaired 是否做过任意一类修补点
 * @param unparseable 完全无法修补：返空文本，不进入重试循环
 * @param repairedText 修补后的文本；unparseable 时为 null
 * @param trailingCommaCount 去掉的尾逗号个数
 * @param bracketCloseCount 行尾补齐的闭合括号个数
 * @param singleQuoteCount 单引号转双引号个数
 * @param totalRepairs 三类修补点合计
 */
data class JsonRepair(
    val repaired: Boolean,
    val unparseable: Boolean,
    val repairedText: String?,
    val trailingCommaCount: Int,
    val bracketCloseCount: Int,
    val singleQuoteCount: Int,
    val totalRepairs: Int,
) {

    /**
     * JSON 容错修补器：纯文本层三道修补，不依赖解析器。
     *
     * 为什么只做文本级修补：本层定位是采集脏数据的第一道兜底，合法 JSON 由上层解析；
     * 文本层能确定性修好的只有尾逗号、缺闭合括号、单引号三类，其余语法垃圾不臆造，
     * 直接标 unparseable 返空，交上层丢弃或换源，避免在坏串上反复重试死循环。
     */
    companion object {

        /** 尾逗号：逗号后只跟空白，再到对象/数组收口。 */
        private val TRAILING_COMMA = Regex(",[ \\t\\r\\n]*(?=[}\\]])")

        /**
         * 修补一段 JSON 文本。
         *
         * @param input 原始文本；null 或空白判 unparseable
         */
        fun repair(input: String?): JsonRepair {
            if (input == null || input.isBlank()) return unparseable()

            // 第一道：单引号转双引号。文本级启发式，字符串内部撇号也会被转，
            // 但采集脏数据里单引号包裹键值更常见，先归一到双引号口径。
            val singleQuoteCount = input.count { it == '\'' }
            var text = if (singleQuoteCount > 0) input.replace("'", "\"") else input

            // 第二道：去尾逗号。逐处摘除，直到再无匹配；文本固定，正则迭代必然终止。
            var trailingCommaCount = 0
            while (true) {
                val match = TRAILING_COMMA.find(text) ?: break
                text = text.removeRange(match.range.first, match.range.first + 1)
                trailingCommaCount++
            }

            // 第三道：括号配平扫描。字符串内的括号不计；收口括号无栈可配或配错类型，
            // 属文本级无法挽回的错构，判 unparseable。
            val stack = mutableListOf<Char>()
            var inString = false
            var escaped = false
            var underflow = false
            for (c in text) {
                when {
                    escaped -> escaped = false
                    inString -> {
                        if (c == '\\') escaped = true
                        else if (c == '"') inString = false
                    }
                    c == '"' -> inString = true
                    c == '{' || c == '[' -> stack.add(c)
                    c == '}' || c == ']' -> {
                        val open = stack.removeLastOrNull()
                        if (open == null || matchingClose(open) != c) {
                            underflow = true
                            break
                        }
                    }
                }
            }
            if (underflow) return unparseable()

            // 未闭合括号按开栈逆序补齐：后开的先关，配平顺序才正确。
            val closes = stack.reversed().map { matchingClose(it) }.joinToString("")
            val bracketCloseCount = closes.length
            val total = singleQuoteCount + trailingCommaCount + bracketCloseCount

            return JsonRepair(
                repaired = total > 0,
                unparseable = false,
                repairedText = text + closes,
                trailingCommaCount = trailingCommaCount,
                bracketCloseCount = bracketCloseCount,
                singleQuoteCount = singleQuoteCount,
                totalRepairs = total,
            )
        }

        /** 开括号对应的收口符。 */
        private fun matchingClose(open: Char): Char = if (open == '{') '}' else ']'

        /** 无法修补的基线：全部计数归零，文本为 null。 */
        private fun unparseable(): JsonRepair =
            JsonRepair(repaired = false, unparseable = true, repairedText = null,
                trailingCommaCount = 0, bracketCloseCount = 0, singleQuoteCount = 0,
                totalRepairs = 0)
    }
}
