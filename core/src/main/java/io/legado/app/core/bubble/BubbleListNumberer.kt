package io.legado.app.core.bubble

/**
 * 气泡文本内有序列表项编号识别、跨列表分组与乱序重排纯 JVM 内核（A 段纯新增，只落规则；
 * 不接 UI、不触网、不读时钟、不引平台类型）。
 *
 * 〔职责边界〕本件只回答「一段行清单里哪些行是有序列表项、属于哪一段连续分组、编号是否连续、
 * 重号或跳号时按出现顺序重排了多少项」：吃行清单，出密封结论。不做脚注注号配对、不识别数量
 * 单位、不校验链接协议；排版测量、气泡展示、注文落页归后置接线层与既有同域件。
 *
 * 〔识别口径，固定〕① 空清单 / 行数超上限先落拒绝态 → ② 逐行按形式封闭集识别首部编号标记
 * （`1.` 十进制点号 / `①` 中文圈号 / `(1)` 括号数字）→ ③ 原编号越限拒绝 → ④ 相邻编号行
 * 归为同一分组，无编号行（含空行）断开分组 → ⑤ 同组形式混用拒绝 → ⑥ 组内编号按出现顺序
 * 归一为 1 起连续序列；各项原编号与新编号一致则整判无需重排，否则落已重排并回报改写项数。
 *
 * 〔纯 JVM 口径〕不可变数据 + 纯函数；同输入两次调用结论逐字段一致（幂等），输出按行序号升序
 * 稳定排列，不依赖集合 hash 序；禁随机、禁 `null` 兜底、禁静默降级、禁静默改写。
 */
object BubbleListNumberer {

    /** 一行标记的识别中间结果：归一编号、形式、原编号片段与标记后正文。 */
    private data class Marker(
        val number: Int,
        val form: ListItemForm,
        val raw: String,
        val body: String,
    )

    /**
     * 判定入口：对一行清单做列表项识别、分组与编号归一，出密封结论。
     *
     * 校验次序：空清单闸 → 行数超上限闸 → 逐行识别标记 → 编号越限闸 → 分组与形式混用闸 →
     * 连续判定 / 重排收口。任一非法维度落封闭 sealed 分支，不抛异常、不补默认结论。
     *
     * @param lines 待判定行清单；空 / 超上限 / 形式混用 / 编号越限分别落
     *   [BubbleListNumberState.Rejected]。
     * @return 密封结论三分支：[BubbleListNumberState.Renumbered] /
     *   [BubbleListNumberState.AlreadyOrdered] / [BubbleListNumberState.Rejected]。
     */
    fun analyze(lines: List<String>): BubbleListNumberState {
        // 边界一：行数为 0——无可判定对象，落空清单拒绝，不造默认结论。
        if (lines.isEmpty()) {
            return BubbleListNumberState.Rejected(
                reason = ListNumberRejectReason.EMPTY_ROWS,
                message = "行清单为空，无列表项可判定，须上层补正文",
                rowCount = lines.size,
            )
        }

        // 边界二：行数超上限——拒绝判定，交上层分段，不在内核做长尾全量匹配。
        if (lines.size > ListNumberBudget.MAX_ROWS) {
            return BubbleListNumberState.Rejected(
                reason = ListNumberRejectReason.TOO_MANY_ROWS,
                message = "行数 ${lines.size} 超过上限 ${ListNumberBudget.MAX_ROWS}，交上层分段",
                rowCount = lines.size,
            )
        }

        val markers = ArrayList<Marker?>(lines.size)
        for (line in lines) {
            markers.add(tryMarker(line))
        }

        // 边界三：编号越限——任一识别编号超上限即拒绝，不在内核压缩编号。
        val overflow = markers.mapNotNull { it?.number }
            .firstOrNull { it > ListNumberBudget.MAX_NUMBER }
        if (overflow != null) {
            return BubbleListNumberState.Rejected(
                reason = ListNumberRejectReason.NUMBER_TOO_LARGE,
                message = "编号 $overflow 超过上限 ${ListNumberBudget.MAX_NUMBER}，编号口径非法，须上层拆段 / 精简条目",
                rowCount = lines.size,
            )
        }

        // 分组：相邻编号行连续归组；无编号行断开当前组，下一条编号行另起新组。
        val groupRows = mutableListOf<MutableList<Pair<Int, Marker>>>()
        var current: MutableList<Pair<Int, Marker>>? = null
        markers.forEachIndexed { rowIndex, marker ->
            if (marker == null) {
                current = null
                return@forEachIndexed
            }
            if (current == null) {
                val fresh = mutableListOf<Pair<Int, Marker>>()
                groupRows.add(fresh)
                current = fresh
            }
            current!!.add(rowIndex to marker)
        }

        // 边界四：同组形式混用——一组内出现两种及以上形式即整判拒绝，形式口径交上层统一。
        for (group in groupRows) {
            val forms = group.map { it.second.form }.toSet()
            if (forms.size > 1) {
                return BubbleListNumberState.Rejected(
                    reason = ListNumberRejectReason.MIXED_FORM,
                    message = "分组内编号形式混用：${forms.joinToString("、")}；同一段列表须统一写法",
                    rowCount = lines.size,
                )
            }
        }

        var rewrittenCount = 0
        val groups = groupRows.mapIndexed { groupIndex, rows ->
            val form = rows.first().second.form
            val items = rows.mapIndexed { position, (rowIndex, marker) ->
                val newNumber = position + 1
                if (marker.number != newNumber) rewrittenCount++
                ListListItem(
                    rowIndex = rowIndex,
                    originalNumber = marker.number,
                    renumberedNumber = newNumber,
                    form = marker.form,
                    raw = marker.raw,
                    body = marker.body,
                )
            }
            ListNumberGroup(groupIndex = groupIndex, form = form, items = items)
        }

        // 连续判定：改写项数为 0 即各组原编号均为 1 起连续序列，原样保留；否则回报改写项数。
        return if (rewrittenCount == 0) {
            BubbleListNumberState.AlreadyOrdered(groups = groups, groupCount = groups.size)
        } else {
            BubbleListNumberState.Renumbered(
                groups = groups,
                groupCount = groups.size,
                rewrittenCount = rewrittenCount,
            )
        }
    }

    /** 在一行首部（允许前导空白）尝试三种形式之一；不成返回 null，不猜归属。 */
    private fun tryMarker(line: String): Marker? {
        var i = 0
        while (i < line.length && (line[i] == ' ' || line[i] == '\t')) i++
        tryDecimal(line, i)?.let { return it }
        tryCircled(line, i)?.let { return it }
        return tryParen(line, i)
    }

    /** 十进制点号：半角 / 全角数字串后随半角 `.` 或全角 `．`；编号须 ≥ 1。 */
    private fun tryDecimal(line: String, at: Int): Marker? {
        val digits = decodeDigitRun(line, at) ?: return null
        val afterDigits = digits.end
        if (afterDigits >= line.length) return null
        val dot = line[afterDigits]
        if (dot != '.' && dot != '．') return null
        if (digits.value < 1) return null
        val raw = line.substring(at, afterDigits + 1)
        val body = line.substring(afterDigits + 1).trim()
        return Marker(digits.value, ListItemForm.DECIMAL, raw, body)
    }

    /** 中文圈号：①–⑳、㉑–㉟，按圈位归一为整数编号。 */
    private fun tryCircled(line: String, at: Int): Marker? {
        if (at >= line.length) return null
        val c = line[at]
        val number = when {
            c in '①'..'⑳' -> c - '①' + 1
            c in '㉑'..'㉟' -> c - '㉑' + 21
            else -> return null
        }
        val body = line.substring(at + 1).trim()
        return Marker(number, ListItemForm.CIRCLED, c.toString(), body)
    }

    /** 括号数字：半角 `(n)` / 全角 `（n）`；括号内至少一位数字，编号须 ≥ 1。 */
    private fun tryParen(line: String, at: Int): Marker? {
        val open = line[at]
        val close = when (open) {
            '(' -> ')'
            '（' -> '）'
            else -> return null
        }
        val digits = decodeDigitRun(line, at + 1) ?: return null
        if (digits.end >= line.length || line[digits.end] != close) return null
        if (digits.value < 1) return null
        val raw = line.substring(at, digits.end + 1)
        val body = line.substring(digits.end + 1).trim()
        return Marker(digits.value, ListItemForm.PAREN, raw, body)
    }

    /** 数字串解码中间结果：归一值与止点下标；空串返回 null。 */
    private data class DigitRun(val value: Int, val end: Int)

    /** 从 [at] 起读半角 / 全角阿拉伯数字串；钳到上限 +1，越限口径统一交入口编号闸拒绝。 */
    private fun decodeDigitRun(line: String, at: Int): DigitRun? {
        var i = at
        var value = 0
        var sawDigit = false
        while (i < line.length && (isDigitChar(line[i]))) {
            value = (value * 10 + decodeDigit(line[i]))
                .coerceAtMost(ListNumberBudget.MAX_NUMBER + 1)
            sawDigit = true
            i++
        }
        if (!sawDigit) return null
        return DigitRun(value = value, end = i)
    }

    /** 是否为半角或全角阿拉伯数字字符。 */
    private fun isDigitChar(c: Char): Boolean =
        c in '0'..'9' || c in '０'..'９'

    /** 单个数字字符转 0..9；半角 / 全角同值。 */
    private fun decodeDigit(c: Char): Int = when {
        c in '0'..'9' -> c - '0'
        c in '０'..'９' -> c - '０'
        else -> 0
    }
}
