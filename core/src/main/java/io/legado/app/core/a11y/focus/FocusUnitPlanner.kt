package io.legado.app.core.a11y.focus

/**
 * 页内可聚焦单元规划内核：把一页排版内容切成有序、可定位、带朗读标签的聚焦单元清单。
 *
 * 为什么需要它：读屏焦点不能只到「元素」粒度——用户要能按段、按句、按行逐项跳转与朗读；
 * 本件给定一页标题 / 正文段 / 夹批 / 页码块，按三档粒度切出单元有序列表，每单元带回在合成页
 * 文本中的起止下标与朗读标签。纯字符串与整数运算，不接焦点高亮、不读坐标、不引平台 API。
 *
 * 〔排序口径〕标题块最先，正文段按原始顺序紧随、段内夹批跟在所属段之后，页码块整体最后；
 * 同角色内保持输入原始顺序（稳定序），不按坐标重排。
 *
 * 〔粒度口径〕[UnitGranularity.PARAGRAPH] 整块一段；[UnitGranularity.SENTENCE] 按句末
 * 标点（。！？；…）收口成句；[UnitGranularity.LINE] 按显式换行符切行，无换行则整块一行。
 * 空白块与空白夹批跳过；全部跳过落 [FocusUnitResult.EmptyInput]，不抛异常、不补默认单元。
 */
object FocusUnitPlanner {

    /** 切分粒度：按段 / 按句 / 按行。 */
    enum class UnitGranularity { PARAGRAPH, SENTENCE, LINE }

    /** 单元角色：标题 / 正文段 / 夹批 / 页码。 */
    enum class UnitKind { HEADING, PARAGRAPH, NOTE, PAGE_NUMBER }

    /**
     * 输入页块（不可变）。
     * @param kind 角色，决定排序档位与朗读标签。
     * @param text 块原文；纯空白块跳过。
     * @param notes 挂在本块后的夹批；逐条成为独立夹批单元，跟在所属块之后。
     */
    data class FocusBlock(
        val kind: UnitKind,
        val text: String,
        val notes: List<String> = emptyList(),
    )

    /**
     * 聚焦单元（不可变）。
     * @param seq 单元序号：返回序列内 0 起递增。
     * @param kind 单元角色。
     * @param label 朗读标签：角色短名 / 段序号，供读屏逐项播报。
     * @param blockIndex 归属原始块序号（0 起）；夹批单元记其锚点块序号。
     * @param globalStart 在合成页文本中的起始下标（含）。
     * @param globalEndExclusive 在合成页文本中的结束下标（排他）。
     * @param text 单元原文逐字切片，未做补字。
     */
    data class FocusUnit(
        val seq: Int,
        val kind: UnitKind,
        val label: String,
        val blockIndex: Int,
        val globalStart: Int,
        val globalEndExclusive: Int,
        val text: String,
    )

    /** 规划封闭结果：就绪 / 空输入两态互斥，禁 `null`。 */
    sealed class FocusUnitResult {

        /** 就绪：单元有序清单；[pageText] 为各单元文本按序拼接的合成页文本。 */
        data class Ready(
            val units: List<FocusUnit>,
            val pageText: String,
        ) : FocusUnitResult()

        /** 空输入：无任何可读单元；上层须先回传页面内容。 */
        data class EmptyInput(val reason: String) : FocusUnitResult()
    }

    /** 句末标点：句级切分的收口边界。 */
    private val SENTENCE_ENDERS: Set<Char> = setOf('。', '！', '？', '；', '…')

    /**
     * 规划入口：对一页块出有序聚焦单元。
     * @param blocks 页块序列。
     * @param granularity 切分粒度，默认按段。
     */
    fun plan(
        blocks: List<FocusBlock>,
        granularity: UnitGranularity = UnitGranularity.PARAGRAPH,
    ): FocusUnitResult {
        val ordered = orderByRole(blocks)
        val units = mutableListOf<FocusUnit>()
        var paragraphOrdinal = 0
        var cursor = 0

        ordered.forEach { (block, blockIndex) ->
            val body = block.text.trim()
            val pieces = when (block.kind) {
                UnitKind.PARAGRAPH -> splitBody(body, granularity)
                UnitKind.HEADING -> listOf(body).filter { it.isNotEmpty() }
                UnitKind.PAGE_NUMBER -> listOf(body).filter { it.isNotEmpty() }
                UnitKind.NOTE -> listOf(body).filter { it.isNotEmpty() }
            }
            if (block.kind == UnitKind.PARAGRAPH && pieces.isNotEmpty()) paragraphOrdinal += 1
            val label = labelFor(block.kind, paragraphOrdinal)
            pieces.forEach { piece ->
                val start = cursor
                cursor += piece.length
                units += FocusUnit(
                    seq = units.size,
                    kind = block.kind,
                    label = label,
                    blockIndex = blockIndex,
                    globalStart = start,
                    globalEndExclusive = cursor,
                    text = piece,
                )
            }
            block.notes.filter { it.isNotBlank() }.forEach { note ->
                val noteText = "注：" + note.trim()
                val start = cursor
                cursor += noteText.length
                units += FocusUnit(
                    seq = units.size,
                    kind = UnitKind.NOTE,
                    label = "夹批",
                    blockIndex = blockIndex,
                    globalStart = start,
                    globalEndExclusive = cursor,
                    text = noteText,
                )
            }
        }

        if (units.isEmpty()) {
            return FocusUnitResult.EmptyInput(
                reason = "页内无任何可读单元：块与夹批均为空白，须上层回传页面内容",
            )
        }
        return FocusUnitResult.Ready(units = units, pageText = units.joinToString("") { it.text })
    }

    /** 角色排序：标题 → 正文段（含其夹批）→ 页码；同角色内保持原始插入序号稳定序。 */
    private fun orderByRole(blocks: List<FocusBlock>): List<Pair<FocusBlock, Int>> {
        val ranked = blocks.mapIndexed { index, block -> block to index }
        return ranked.sortedWith { a, b ->
            rank(a.first.kind).compareTo(rank(b.first.kind)).ifZero { a.second.compareTo(b.second) }
        }
    }

    /** 角色档位：标题 0、正文 1、夹批 2、页码 3；夹批作为独立块时排正文之后。 */
    private fun rank(kind: UnitKind): Int = when (kind) {
        UnitKind.HEADING -> 0
        UnitKind.PARAGRAPH -> 1
        UnitKind.NOTE -> 2
        UnitKind.PAGE_NUMBER -> 3
    }

    /** 朗读标签：正文段带段序号，其余角色给短名。 */
    private fun labelFor(kind: UnitKind, paragraphOrdinal: Int): String = when (kind) {
        UnitKind.HEADING -> "标题"
        UnitKind.PARAGRAPH -> "第 $paragraphOrdinal 段"
        UnitKind.NOTE -> "夹批"
        UnitKind.PAGE_NUMBER -> "页码"
    }

    /** 正文切块：按粒度切；段级整块，句级按句末标点，行级按换行符。 */
    private fun splitBody(body: String, granularity: UnitGranularity): List<String> = when (granularity) {
        UnitGranularity.PARAGRAPH -> listOf(body).filter { it.isNotEmpty() }
        UnitGranularity.SENTENCE -> splitSentences(body)
        UnitGranularity.LINE -> body.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** 句级切分：句末标点随句收口；末句无标点收尾时剩余文字自成一句。 */
    private fun splitSentences(body: String): List<String> {
        if (body.isEmpty()) return emptyList()
        val sentences = mutableListOf<String>()
        var start = 0
        body.forEachIndexed { index, ch ->
            if (ch in SENTENCE_ENDERS) {
                val piece = body.substring(start, index + 1).trim()
                if (piece.isNotEmpty()) sentences += piece
                start = index + 1
            }
        }
        val tail = body.substring(start).trim()
        if (tail.isNotEmpty()) sentences += tail
        return sentences
    }

    /** 零值回退比较：主档位相等时用插入序号稳定序。 */
    private fun Int.ifZero(fallback: () -> Int): Int = if (this == 0) fallback() else this
}
