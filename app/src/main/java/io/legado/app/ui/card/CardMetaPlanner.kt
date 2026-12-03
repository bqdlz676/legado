package io.legado.app.ui.card

/**
 * WB143 · 卡片元信息行纯函数排布器（普通 JVM 单测可直接驱动，不保留跨请求可变状态）。
 *
 * 规则口径：
 *  - 校验：字段集为空、字段类型重复、可用宽度非正、字段文本空白，各落 [CardMetaState.Rejected]
 *    对应原因码，不抛裸异常、不补默认字段；
 *  - 定序：按优先级降序排布，同优先级按 [MetaFieldType.typeOrder]（来源 → 字数 → 时间）定序；
 *    排序只看这两个键，结果不依赖入参遍历序与 hashCode 序；
 *  - 整体省略：累计宽度超可用宽度时，从最低优先级字段起整体省略并计入省略数，高优先级字段保留；
 *  - 单字段截断：最高优先级字段单独仍超宽时，按字符截断保留前缀并追加省略标记，回报保留 / 截掉
 *    字符数；其余字段整体省略；
 *  - 幂等 / 确定：同输入两次排布逐字段一致；返回新清单，不回写入参。
 */
object CardMetaPlanner {

    /**
     * 排布主入口：候选字段集 + 可用宽度 → 排布 / 截断 / 拒绝三态之一。
     *
     * @param fields 候选字段；非法输入落拒绝态，原因见 [MetaRejectReason]。
     * @param availableWidth 本行可用宽度（字符宽度单位），口径见 [CardMetaBudget.UNIT_PER_CHAR]。
     * @return 排布结论；三分支穷尽，禁把结果读成 null。
     */
    fun plan(fields: List<MetaField>, availableWidth: Int): CardMetaState {
        val rejected = validate(fields, availableWidth)
        if (rejected != null) return rejected

        val ordered = fields.sortedWith(
            compareByDescending<MetaField> { it.priority }
                .thenBy { it.type.typeOrder },
        )

        val head = ordered.first()
        val headWidth = fieldWidth(head)
        if (headWidth > availableWidth) {
            return truncateHead(head, ordered.size - 1, availableWidth)
        }

        val selected = mutableListOf<MetaField>()
        var remaining = availableWidth - headWidth
        selected += head
        var omitted = 0
        for (field in ordered.drop(1)) {
            val cost = fieldWidth(field) + CardMetaBudget.SEPARATOR_UNITS
            if (cost <= remaining) {
                selected += field
                remaining -= cost
            } else {
                omitted += 1
            }
        }
        return CardMetaState.Arranged(displayed = selected, omittedCount = omitted)
    }

    /**
     * 事件入口：从 [CardMetaEvent.Layout] 取字段集与宽度，转 [plan]；归约规则与主入口一致。
     */
    fun plan(event: CardMetaEvent.Layout): CardMetaState =
        plan(event.fields, event.availableWidth)

    /** 输入校验：按空集 → 类型重复 → 宽度非正 → 文本空白的顺序逐档判定，命中即回拒绝态。 */
    private fun validate(fields: List<MetaField>, availableWidth: Int): CardMetaState.Rejected? {
        if (fields.isEmpty()) {
            return CardMetaState.Rejected(
                reason = MetaRejectReason.EMPTY_FIELD_SET,
                detail = "候选字段集为空：元信息行无可上屏字段，不落空占位行。",
            )
        }
        val duplicate = fields.groupBy { it.type }.entries.firstOrNull { it.value.size > 1 }
        if (duplicate != null) {
            return CardMetaState.Rejected(
                reason = MetaRejectReason.DUPLICATE_TYPE,
                detail = "字段类型 ${duplicate.key} 重复 ${duplicate.value.size} 次：封闭集每档至多一个字段。",
            )
        }
        if (availableWidth <= 0) {
            return CardMetaState.Rejected(
                reason = MetaRejectReason.NON_POSITIVE_WIDTH,
                detail = "可用宽度 $availableWidth 非正：宽度必须为正整数单位。",
            )
        }
        val blank = fields.firstOrNull { it.text.isBlank() }
        if (blank != null) {
            return CardMetaState.Rejected(
                reason = MetaRejectReason.BLANK_TEXT,
                detail = "字段 ${blank.type} 文本为空（空串或纯空白）：空白文案不占位上屏。",
            )
        }
        return null
    }

    /** 单字段宽度：字符数 × 单字符宽度单位；不读字体度量，口径见 [CardMetaBudget.UNIT_PER_CHAR]。 */
    private fun fieldWidth(field: MetaField): Int =
        field.text.length * CardMetaBudget.UNIT_PER_CHAR

    /**
     * 最高优先级字段超宽截断：保留不超过可用宽度的前缀，追加省略标记；回报保留 / 截掉字符数，
     * 同批其余字段整体省略并计入省略数。
     */
    private fun truncateHead(
        head: MetaField,
        omittedCount: Int,
        availableWidth: Int,
    ): CardMetaState.Truncated {
        val retained = (availableWidth / CardMetaBudget.UNIT_PER_CHAR)
            .coerceIn(0, head.text.length)
        val dropped = head.text.length - retained
        val truncatedText = head.text.take(retained) + CardMetaBudget.ELLIPSIS
        return CardMetaState.Truncated(
            field = head,
            retainedChars = retained,
            droppedChars = dropped,
            omittedCount = omittedCount,
            truncatedText = truncatedText,
        )
    }
}
