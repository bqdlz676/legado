package io.legado.app.core.a2.cssdecl2

/**
 * CSS 声明块解析内核（纯计算）。
 *
 * 职责边界：只吃 `String`，输出只读回执；不读文件、不接 IO、不持线程与全局可变状态。
 * 覆盖：注释剥离、分号切段（括号 / 引号保护）、首冒号配对、重复属性末次生效、
 * 非法声明下标留痕。选择器、嵌套规则块归上层，本件假定输入已是 `a:b;c:d` 形态的块体。
 */
object CssDecl2 {

    /**
     * 解析一个声明块。
     *
     * @param block 原始块体（可含注释、空白、换行）
     * @return 块回执；非法段保留在 [CssBlock2.declarations] 中并附原因，段下标不重排
     */
    fun parse(block: String): CssBlock2 {
        if (block.isBlank()) {
            return CssBlock2(
                declarations = emptyList(),
                overrides = emptyList(),
                duplicateCount = 0,
                commentCount = 0,
                protectedSemicolonCount = 0,
                mark = CssMark2.INVALID,
            )
        }

        val stripped = CssGuard2.stripComments(block)
        val split = CssGuard2.splitDeclarations(stripped.text)

        val items = mutableListOf<CssDeclItem2>()
        val lastIndexByProp = LinkedHashMap<String, Int>()
        val overrides = mutableListOf<CssOverride2>()
        var duplicate = 0

        split.segments.forEachIndexed { index, rawSeg ->
            val raw = rawSeg.trim()
            if (raw.isEmpty()) {
                items.add(
                    CssDeclItem2(
                        index = index,
                        property = "",
                        value = "",
                        raw = raw,
                        mark = CssMark2.INVALID,
                        reason = "empty-decl",
                    ),
                )
                return@forEachIndexed
            }

            val colon = raw.indexOf(':')
            if (colon < 0) {
                items.add(
                    CssDeclItem2(
                        index = index,
                        property = "",
                        value = "",
                        raw = raw,
                        mark = CssMark2.INVALID,
                        reason = "missing-colon",
                    ),
                )
                return@forEachIndexed
            }

            val property = raw.substring(0, colon).trim()
            val value = raw.substring(colon + 1).trim()
            if (property.isEmpty()) {
                items.add(
                    CssDeclItem2(
                        index = index,
                        property = property,
                        value = value,
                        raw = raw,
                        mark = CssMark2.INVALID,
                        reason = "empty-property",
                    ),
                )
                return@forEachIndexed
            }

            val baseMark = if (value.isEmpty()) CssMark2.ASSUMED else CssMark2.PLAIN
            val baseReason = if (value.isEmpty()) "empty-value" else null

            val earlier = lastIndexByProp[property]
            if (earlier != null) {
                duplicate++
                overrides.add(CssOverride2(property, earlier, index))
                val prev = items[earlier]
                items[earlier] = prev.copy(
                    mark = CssMark2.CLAMPED,
                    reason = "superseded-by-later",
                )
            }
            lastIndexByProp[property] = index
            items.add(
                CssDeclItem2(
                    index = index,
                    property = property,
                    value = value,
                    raw = raw,
                    mark = baseMark,
                    reason = baseReason,
                ),
            )
        }

        val docMark = when {
            items.any { it.mark == CssMark2.INVALID } -> CssMark2.INVALID
            stripped.unterminated -> CssMark2.ASSUMED
            items.any { it.mark == CssMark2.CLAMPED } -> CssMark2.CLAMPED
            items.any { it.mark == CssMark2.ASSUMED } -> CssMark2.ASSUMED
            else -> CssMark2.PLAIN
        }

        return CssBlock2(
            declarations = items,
            overrides = overrides,
            duplicateCount = duplicate,
            commentCount = stripped.commentCount,
            protectedSemicolonCount = split.protectedSemicolonCount,
            mark = docMark,
        )
    }
}
