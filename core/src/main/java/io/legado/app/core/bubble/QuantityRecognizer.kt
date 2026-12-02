package io.legado.app.core.bubble

/**
 * 气泡正文「数字 + 常见单位」识别纯 JVM 内核（A 段纯新增，只落识别规则；不接 UI、不触网、
 * 不读时钟、不引平台类型）。
 *
 * 〔职责边界〕本件只回答「一段气泡正文里哪些片段是可归表的数量 + 单位，跨度与归一值是什么」：
 * 吃正文与封闭单位表，出密封识别结论。不做分词建树、不做单位换算、不打开目标、不内置链接表；
 * 排版测量、跳转动作、气泡展示归后置接线层。
 *
 * 〔识别口径，固定〕① 空 / 纯空白 / 单位表空 / 超长先落拒绝态 → ② 逐码元扫描数字（阿拉伯半角 /
 * 全角、整数或一位小数；中文数字 一/二/…/十/百/千 转十进制）→ ③ 数字后按后缀长度降序最长匹配
 * 封闭单位表，未知后缀不入结果（不猜）→ ④ 层级词（章 / 卷 / 回 / 部 / 节）允许前缀「第」随片段留痕
 * → ⑤ 命中按起点下标升序稳定排列，超 [QuantityBudget.MAX_HITS] 截断并回报真实总数。
 *
 * 〔纯 JVM 口径〕不可变数据 + 纯函数；同输入两次调用结论逐字段一致（幂等），排序按下标而非 hash 序，
 * 禁随机、禁 `null` 兜底、禁静默降级。
 */
object QuantityRecognizer {

    /** 中文倍率字：十 / 百 / 千；与个位数字组合成复合中文数。 */
    private val CN_MULTIPLIERS: Set<Char> = setOf('十', '百', '千')

    /** 中文数字字符 → 十进制数字；「两」按口语二归 2，「零 / 〇」归 0。 */
    private val CN_DIGIT: Map<Char, Int> = mapOf(
        '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3,
        '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
    )

    /**
     * 识别入口：对一段气泡正文做数量 + 单位扫描，出密封结论。
     *
     * 校验次序：空白闸 → 单位表闸 → 超长闸 → 逐码元数字 / 单位匹配 → 排序收口。任一非法维度落封闭
     * sealed 分支，不抛异常、不补默认结论。
     *
     * @param text 待扫描正文；空 / 纯空白 / 超长分别落 [QuantityState.Rejected]。
     * @param unitTable 封闭后缀 → 单位键表；不传取 [QuantityBudget.UNIT_TABLE]，传空集落拒绝。
     * @return 密封结论三分支：[QuantityState.Identified] / [QuantityState.NoHit] /
     *   [QuantityState.Rejected]。
     */
    fun scan(
        text: String,
        unitTable: Map<String, UnitKey> = QuantityBudget.UNIT_TABLE,
    ): QuantityState {
        // 边界一：空串 / 纯空白——无可识别对象，落空文本拒绝，不造默认结论。
        if (text.isEmpty() || text.isBlank()) {
            return QuantityState.Rejected(
                reason = QuantityRejectReason.EMPTY_TEXT,
                message = "正文为空串或纯空白，无数量 / 单位可识别，须上层补正文",
                length = text.length,
            )
        }

        // 边界二：单位表为空集——识别无封闭依据，按配置错误拒绝，不启用内置猜测单位。
        if (unitTable.isEmpty()) {
            return QuantityState.Rejected(
                reason = QuantityRejectReason.EMPTY_UNIT_TABLE,
                message = "单位表为空集，后缀无可归键，须上层注入封闭单位表",
                length = text.length,
            )
        }

        // 边界三：超长——拒绝扫描，交上层分段后再扫，不在气泡内做长尾全量匹配。
        if (text.length > QuantityBudget.MAX_TEXT_LENGTH) {
            return QuantityState.Rejected(
                reason = QuantityRejectReason.TEXT_TOO_LONG,
                message = "正文码元数 ${text.length} 超过上限 ${QuantityBudget.MAX_TEXT_LENGTH}，交上层分段",
                length = text.length,
            )
        }

        val hits = mutableListOf<QuantitySpan>()
        var i = 0
        while (i < text.length) {
            // 层级命中允许前缀「第」（如「第三章」）；非层级后缀不把「第」算进片段起点。
            val hasPrefixDi = text[i] == '第'
            val numStart = if (hasPrefixDi) i + 1 else i

            val number = readNumber(text, numStart)
            if (number == null) {
                i++
                continue
            }

            val unit = matchUnit(text, number.second, unitTable)
            if (unit == null) {
                // 裸数字或未知单位：不入结果；从当前位推进一位，避免死循环。
                i++
                continue
            }

            val suffix = unit.first
            val key = unit.second
            val end = unit.third
            val start = if (hasPrefixDi && key == UnitKey.LEVEL) i else numStart
            hits.add(
                QuantitySpan(
                    start = start,
                    end = end,
                    raw = text.substring(start, end),
                    numeric = number.first,
                    unitKey = key,
                    unitRaw = suffix,
                ),
            )
            i = end
        }

        if (hits.isEmpty()) {
            return QuantityState.NoHit(
                reason = "正文内无可归表的「数字 + 单位」组合；裸数字与未知单位均不入结果",
            )
        }

        // 按下标升序稳定排列；同输入幂等，不依赖集合 hash 序。
        val ordered = hits.sortedBy { it.start }
        val total = ordered.size
        val spans = if (total > QuantityBudget.MAX_HITS) {
            ordered.take(QuantityBudget.MAX_HITS)
        } else {
            ordered
        }
        return QuantityState.Identified(spans = spans, totalCount = total)
    }

    /** 读数字：先试阿拉伯（半角 / 全角、整数或一位小数），不成再试中文数字；返回归一值与止位。 */
    private fun readNumber(text: String, start: Int): Pair<Double, Int>? {
        readArabic(text, start)?.let { return it }
        return readChinese(text, start)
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

    /** 读阿拉伯数字：整数串，可选一位小数；小数第二位不再纳入（口径只认一位小数）。 */
    private fun readArabic(text: String, start: Int): Pair<Double, Int>? {
        var i = start
        var sawDigit = false
        var intValue = 0
        while (i < text.length && isDigitChar(text[i])) {
            intValue = intValue * 10 + decodeDigit(text[i])
            sawDigit = true
            i++
        }
        if (!sawDigit) return null

        var value = intValue.toDouble()
        if (i < text.length && (text[i] == '.' || text[i] == '．') &&
            i + 1 < text.length && isDigitChar(text[i + 1])
        ) {
            value += decodeDigit(text[i + 1]) / 10.0
            i += 2
        }
        return value to i
    }

    /** 读中文数字：支持 十 / 百 / 千 倍率与个位组合（十二、二十、二十三、三百、三千五百）。 */
    private fun readChinese(text: String, start: Int): Pair<Double, Int>? {
        var i = start
        var lastDigit = -1
        var section = 0
        var any = false
        while (i < text.length &&
            (text[i] in CN_DIGIT.keys || text[i] in CN_MULTIPLIERS)
        ) {
            val c = text[i]
            when {
                c in CN_DIGIT -> {
                    lastDigit = CN_DIGIT.getValue(c)
                    any = true
                }
                c == '十' -> {
                    section += (if (lastDigit < 0) 1 else lastDigit) * 10
                    lastDigit = -1
                    any = true
                }
                c == '百' -> {
                    section += (if (lastDigit < 0) 0 else lastDigit) * 100
                    lastDigit = -1
                    any = true
                }
                c == '千' -> {
                    section += (if (lastDigit < 0) 0 else lastDigit) * 1000
                    lastDigit = -1
                    any = true
                }
            }
            i++
        }
        if (!any) return null
        return (section + lastDigit.coerceAtLeast(0)).toDouble() to i
    }

    /** 后缀最长匹配：按后缀长度降序查表，命中返回后缀原字、单位键与止位；未知后缀返回 null。 */
    private fun matchUnit(
        text: String,
        at: Int,
        table: Map<String, UnitKey>,
    ): Triple<String, UnitKey, Int>? {
        for ((suffix, key) in table.entries.sortedByDescending { it.key.length }) {
            if (text.startsWith(suffix, at)) {
                return Triple(suffix, key, at + suffix.length)
            }
        }
        return null
    }
}
