package io.legado.app.core.text.layout.style

/**
 * 层叠结果：生效样式 + 每字段最终来源作用域 + 同层冲突标记。
 *
 * @param style 合并后的样式；未被任何层提供的字段保持 null，留给解析器给默认值。
 * @param sources 每字段最终生效值来自哪个作用域；未被提供的字段不进表。
 * @param conflicts 同作用域并列条目重复填同一字段、后填优先而发生冲突的字段。
 */
data class CascadedStyle(
    val style: ParagraphStyle,
    val sources: Map<StyleField, StyleScope>,
    val conflicts: Set<StyleField>,
) {
    /** 冲突字段条数；统计看板与回归对账用。 */
    val conflictCount: Int get() = conflicts.size
}

/**
 * 层叠合并算法：自低到高逐层覆盖非空字段，记录每字段最终来源作用域。
 */
object StyleCascade {

    /**
     * 归并一条样式链。
     *
     * 〔口径〕①非空字段顶掉下层值并记来源；②同作用域内重复填同一字段，后填优先并标
     * [CascadedStyle.conflicts]；③高作用域覆盖低作用域，低作用域不回头顶高作用域；
     * ④null 字段不参与合并，下层已生效值原样保留。
     *
     * @param layers 链内条目可任意次序，内部按 [StyleScope.priority] 稳定归并。
     */
    fun cascade(layers: List<StyleLayer>): CascadedStyle {
        val values = LinkedHashMap<StyleField, Any?>()
        val sources = LinkedHashMap<StyleField, StyleScope>()
        val conflicts = mutableSetOf<StyleField>()
        val ordered = layers.sortedBy { it.scope.priority }

        for (layer in ordered) {
            for (field in StyleField.All) {
                val incoming = layer.style.fieldValue(field) ?: continue
                val currentSource = sources[field]
                when {
                    currentSource == null -> {
                        values[field] = incoming
                        sources[field] = layer.scope
                    }
                    currentSource == layer.scope -> {
                        // 同层冲突：后填优先，原值被同层条目顶掉，留痕供上层识别。
                        values[field] = incoming
                        conflicts.add(field)
                    }
                    layer.scope.priority > currentSource.priority -> {
                        values[field] = incoming
                        sources[field] = layer.scope
                    }
                    // 更低作用域：高作用域已定，本条忽略。
                }
            }
        }
        return CascadedStyle(
            style = rebuild(values),
            sources = sources,
            conflicts = conflicts,
        )
    }

    /** 按字段表重建样式；表内缺字段回落到 null。 */
    private fun rebuild(values: Map<StyleField, Any?>): ParagraphStyle = ParagraphStyle(
        firstLineIndent = values[StyleField.FIRST_LINE_INDENT] as Float?,
        leftIndent = values[StyleField.LEFT_INDENT] as Float?,
        rightIndent = values[StyleField.RIGHT_INDENT] as Float?,
        lineGap = values[StyleField.LINE_GAP] as Float?,
        letterGap = values[StyleField.LETTER_GAP] as Float?,
        align = values[StyleField.ALIGN] as ParagraphAlign?,
        fontSizeScale = values[StyleField.FONT_SIZE_SCALE] as Float?,
        spaceBefore = values[StyleField.SPACE_BEFORE] as Float?,
        spaceAfter = values[StyleField.SPACE_AFTER] as Float?,
    )
}
