package io.legado.app.core.compute

/**
 * 横排断行禁则与避头尾纯函数（零 Android 依赖）。
 *
 * 为什么归 core：避头点 / 避尾点、拉丁词与数字串不可拆、行内空白折叠、CJK 与拉丁混排
 * 断点选取，都是给定文本与行宽预算后的规则判定；不触碰平台 `Paint` / `View`、不读皮肤与
 * 字号谱系。字形墨色、字距、行距整层后置，本件只出「切成哪几行、断点在哪、哪里做了标点
 * 挤压 / 字号微缩、哪里无法安放」的决策数据。
 *
 * 〔口径〕单位为栅格格（一字身 = 1 格）；决策切片与原文下标逐字对齐，不静默丢字符。
 * 无法合法落位的走 [LineBreakDecision.Unbreakable]，信号非法 / 缺失走
 * [LineBreakDecision.InsufficientData]，均带非空原因。阈值集中在本对象常量区，KDoc 写明依据。
 *
 * 〔与 W14 竖排件口径差异〕竖排件 [VerticalPunctuationPolicy] 逐字出格位决策并允许句读
 * 悬挂溢出；本横排件按「可断单元」打包成行，避头标点随上行拉回、避尾标点随下行推出，
 * 不做行框外悬挂。横排西文按词成单元，竖排件不区分拉丁词边界。
 */
object LineBreakPolicy {

    // ---- 宽度预算常量（格） ----

    /**
     * CJK 单字占格：横排等宽排版一字一格。
     *
     * 依据：与 W14 竖排件 [VerticalPunctuationPolicy.NORMAL_GRID_CELLS] 同口径，汉字在本
     * 内核按整格预算；窄体收窄、字距调整归接线层度量端口，本件不读字形宽度。
     */
    const val CJK_CHAR_CELLS: Float = 1f

    /**
     * 拉丁字母 / 数字单字符占格。
     *
     * 依据：西文窄体收窄归度量端口处理；本内核按整格估算，保证断行决策不依赖具体字形宽度。
     */
    const val LATIN_CHAR_CELLS: Float = 1f

    /** 标点常规占格：与普通字符同格，挤压前的基准值。 */
    const val PUNCT_NORMAL_CELLS: Float = 1f

    /**
     * 标点挤压后实占格：避头回退 / 行尾轻微溢出时，句读与括注压到半格。
     *
     * 依据：横排句读（，。、；：？！）与括注在传统排版中字身不满格；半格预算为挤压后的
     * 上限，与 W14 括注压缩 [VerticalPunctuationPolicy.BRACKET_COMPRESSED_CELLS] 对齐。
     */
    const val PUNCT_SQUEEZED_CELLS: Float = 0.5f

    /**
     * 可触发标点挤压的最大溢出格数：溢出 ≤ 此值先挤压标点，不直接判不可断。
     *
     * 依据：仅轻微超宽（一个标点身位以内）才值得用挤压回收；溢出过大说明行宽预算本身
     * 不足，应走微缩或不可断分支，避免把标点压到不可读。
     */
    const val MAX_PUNCT_SQUEEZE_OVERFLOW_CELLS: Float = 1f

    /**
     * 字号微缩下限比例：单字实占格不得低于整格 × 此比例；再低即影响可读，判不可断。
     *
     * 依据：横排正文微缩通常只在 80%–100% 区间内微调；低于 80% 字形过瘦，属于排版事故
     * 而非可接受的避让，故在此截断并交上层回排。
     */
    const val MIN_SHRINK_RATIO: Float = 0.8f

    /**
     * 微缩步长（预留）：逐档下压直到可容；本内核取一次到位比例，步长供接线层做分期动画
     * 消费，不参与本件判定。
     */
    const val FONT_SHRINK_STEP: Float = 0.05f

    // ---- 避头尾字符集（与 W14 竖排件同表，横排独立判定） ----

    /**
     * 行首避头集：不得出现在一行开头的闭侧标点与句读。
     *
     * 依据：中文排版禁则（避头点 / 行末禁则）：句读、闭括号、闭引号、省略号、破折号、
     * 百分号不得居行首；若折行后落行首，须随上行拉回。
     */
    private val HEAD_FORBIDDEN: Set<Char> = setOf(
        '，', '。', '、', '；', '：', '？', '！',
        '》', '」', '』', '】', '〉', '”', '’', '）',
        '…', '—', '%',
    )

    /**
     * 行尾避尾集：不得出现在一行末尾的开侧标点。
     *
     * 依据：开括号、开引号、书名号起首不得居行尾；若落行尾，须随下行推出。
     */
    private val TAIL_FORBIDDEN: Set<Char> = setOf(
        '（', '《', '「', '『', '【', '〈', '“', '‘',
    )

    /** ASCII 标点集：与避头尾集之外的常见西文句读，按标点单元处理。 */
    private val ASCII_PUNCT: Set<Char> = setOf(
        '.', ',', '!', '?', ';', ':', '-', '(', ')', '[', ']',
        '<', '>', '/', '\\', '"', '\'', '·',
    )

    /**
     * 对一段文本出横排断行决策。
     *
     * @param text 待排版文本；空串、纯空白串返回 [LineBreakDecision.InsufficientData]，
     *   不抛异常、不兜底空行。
     * @param lineBudgetCells 单行栅格容量（格）；0 或负值属非法行宽，收
     *   [LineBreakDecision.InsufficientData]，不按 0 宽静默兜底。
     * @param breakCandidates 上层给出的允许断点下标（如句读边界、词边界）；候选只放宽
     *   断点，不强制折行；落在拉丁词 / 数字串内部的候选作废（原子单元不可拆）。
     * @return sealed 四态：[LineBreakDecision.Broken] / [LineBreakDecision.Squeezed] /
     *   [LineBreakDecision.Unbreakable] / [LineBreakDecision.InsufficientData]。
     */
    fun plan(
        text: CharSequence,
        lineBudgetCells: Float,
        breakCandidates: List<Int> = emptyList(),
    ): LineBreakDecision {
        // 非法行宽边界：预算 ≤ 0 时任何字符都无法落格，显式分支，不静默丢字符。
        if (lineBudgetCells <= 0f) {
            val reason = if (lineBudgetCells < 0f) {
                "负行宽预算：$lineBudgetCells 格（< 0），字段非法，须上层回传有效行宽"
            } else {
                "行宽为 0：单行容量 0 格，字符无法落格，须上层回传有效行宽"
            }
            return LineBreakDecision.InsufficientData(reason)
        }

        // 空文本边界：无字符可排，信号整体缺失。
        if (text.isEmpty()) {
            return LineBreakDecision.InsufficientData("空文本：长度为 0，无字符可排")
        }

        val units = tokenize(text)
        // 纯空白边界：折叠后无有效字符，不产出空行。
        if (units.isEmpty()) {
            return LineBreakDecision.InsufficientData(
                "纯空白文本：连续空白折叠后无有效字符，须上层回传正文",
            )
        }

        val candidateSet = breakCandidates.toSet()
        val lines = mutableListOf<LineSlice>()
        val breaks = mutableListOf<Int>()
        val squeezes = mutableListOf<SqueezeRecord>()

        var lineUnits = mutableListOf<Unit>()
        var lineUsed = 0f
        var requeue: Unit? = null
        var index = 0

        fun flushLine() {
            if (lineUnits.isEmpty()) return
            lines += LineSlice(
                startIndex = lineUnits.first().start,
                endIndex = lineUnits.last().end,
                usedCells = lineUsed,
            )
            lineUnits = mutableListOf()
            lineUsed = 0f
        }

        while (index < units.size || requeue != null) {
            val current = requeue ?: units[index]
            requeue = null
            val currentCells = cellsOf(current)

            if (lineUsed + currentCells <= lineBudgetCells) {
                lineUnits += current
                lineUsed += currentCells
                index += 1
                continue
            }

            // 当前行已有内容，当前单元放不下：先判避尾，再判避头，最后折行。
            if (lineUnits.isNotEmpty()) {
                // 避尾推移仅作用于行尾非首单元：开括号居行首合法，行首单元豁免，避免来回弹。
                if (lineUnits.size > 1) {
                    val last = lineUnits.last()
                    if (charAt(text, last.end - 1) in TAIL_FORBIDDEN) {
                        lineUnits.removeAt(lineUnits.lastIndex)
                        lineUsed -= cellsOf(last)
                        flushLine()
                        breaks += last.start
                        requeue = last
                        continue
                    }
                }

                // 避头：当前单元首字符属避头集，不折到下行；拉回上行并尝试挤压 / 微缩容纳。
                if (charAt(text, current.start) in HEAD_FORBIDDEN) {
                    val pullback = fitPullback(
                        lineUnits = lineUnits,
                        incoming = current,
                        lineUsed = lineUsed,
                        incomingCells = currentCells,
                        budget = lineBudgetCells,
                        text = text,
                    )
                    when (pullback) {
                        is PullbackResult.Fitted -> {
                            lineUnits += current
                            lineUsed = pullback.usedCells
                            squeezes += pullback.records
                            index += 1
                            continue
                        }
                        is PullbackResult.Unbreakable -> {
                            flushLine()
                            return LineBreakDecision.Unbreakable(pullback.offset, pullback.reason)
                        }
                    }
                }

                // 普通折行：当前单元落到下行。显式候选若落在原子词内部则作废，
                // 词内断点不记入 breaks；词边界与 CJK 边界天然可断。
                if (admitsCandidate(current, candidateSet)) {
                    breaks += current.start
                }
                flushLine()
                // 当前单元落到下行：重新入队下一循环，不得跳过（否则字被漏切）。
                requeue = current
                continue
            }

            // 当前行为空：单元独占一行仍超预算，先标点挤压，再字号微缩，再判不可断。
            val alone = fitAlone(current, lineBudgetCells)
            when (alone) {
                is AloneResult.Fitted -> {
                    lineUnits += current
                    lineUsed = alone.usedCells
                    squeezes += alone.record
                    index += 1
                }
                is AloneResult.Unbreakable -> {
                    return LineBreakDecision.Unbreakable(alone.offset, alone.reason)
                }
            }
        }
        flushLine()

        return when {
            squeezes.isNotEmpty() -> LineBreakDecision.Squeezed(lines, squeezes)
            else -> LineBreakDecision.Broken(lines, breaks)
        }
    }

    // ---- 内部实现 ----

    /** 可断单元分类：CJK 单字 / 拉丁数字原子词 / 标点。 */
    private enum class UnitKind {
        /** CJK 单字：字间可断。 */
        Cjk,

        /** 拉丁字母 / 数字串：原子单元，词内不可断。 */
        Word,

        /** 标点：受避头尾禁则约束。 */
        Punct,
    }

    /**
     * 断行单元（不可变；下标对齐原文）。
     *
     * @param start 起始字符下标（含）。
     * @param end 结束字符下标（不含）。
     * @param kind 单元分类。
     */
    private data class Unit(
        val start: Int,
        val end: Int,
        val kind: UnitKind,
    )

    /** 单元占格：按分类取单字格数 × 长度。 */
    private fun cellsOf(unit: Unit): Float = when (unit.kind) {
        UnitKind.Cjk -> (unit.end - unit.start) * CJK_CHAR_CELLS
        UnitKind.Word -> (unit.end - unit.start) * LATIN_CHAR_CELLS
        UnitKind.Punct -> PUNCT_NORMAL_CELLS
    }

    /** 逐字分类切单元；连续空白折叠丢弃，不产出单元、不占格。 */
    private fun tokenize(text: CharSequence): List<Unit> {
        val units = mutableListOf<Unit>()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch.isWhitespace()) {
                i += 1
                continue
            }
            when {
                isLatinDigit(ch) -> {
                    var j = i
                    while (j < text.length && isLatinDigit(text[j])) j += 1
                    units += Unit(i, j, UnitKind.Word)
                    i = j
                }
                ch in HEAD_FORBIDDEN || ch in TAIL_FORBIDDEN || ch in ASCII_PUNCT -> {
                    units += Unit(i, i + 1, UnitKind.Punct)
                    i += 1
                }
                else -> {
                    // CJK 按单字成单元，保证字间断点可被贪心选取。
                    units += Unit(i, i + 1, UnitKind.Cjk)
                    i += 1
                }
            }
        }
        return units
    }

    /**
     * 显式候选合法性：候选下标落在原子词内部时作废（词内不可断）；词边界与 CJK 边界
     * 不依赖候选集，恒可断。候选集为空表示上层未约束断点。
     */
    private fun admitsCandidate(unit: Unit, candidates: Set<Int>): Boolean {
        if (candidates.isEmpty() || unit.kind != UnitKind.Word) return true
        return candidates.none { it in unit.start + 1 until unit.end }
    }

    /** 拉丁字母 / 数字判定：词内不可断的字符范围。 */
    private fun isLatinDigit(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z' || ch.isDigit()

    /** 安全取字符：单元下标由分词器构造，恒在界内；兜底返回空白避免越界。 */
    private fun charAt(text: CharSequence, index: Int): Char =
        if (index in text.indices) text[index] else ' '

    /** 独占一行的容纳结果：挤压 / 微缩后可容，或判不可断。 */
    private sealed class AloneResult {
        data class Fitted(
            val usedCells: Float,
            val record: SqueezeRecord,
        ) : AloneResult()

        data class Unbreakable(
            val offset: Int,
            val reason: String,
        ) : AloneResult()
    }

    /** 独占一行超预算时的避让顺序：标点挤压 → 字号微缩 → 不可断。 */
    private fun fitAlone(unit: Unit, budget: Float): AloneResult {
        val cells = cellsOf(unit)

        // 第一档：标点压半格。仅标点单元适用；非标点无半格可压。
        if (unit.kind == UnitKind.Punct && PUNCT_SQUEEZED_CELLS <= budget) {
            return AloneResult.Fitted(
                usedCells = PUNCT_SQUEEZED_CELLS,
                record = SqueezeRecord(
                    charIndex = unit.start,
                    kind = SqueezeKind.PunctuationCompression,
                    savedCells = PUNCT_NORMAL_CELLS - PUNCT_SQUEEZED_CELLS,
                ),
            )
        }

        // 第二档：字号微缩到可容；比例不得低于下限。
        val ratio = budget / cells
        if (ratio >= MIN_SHRINK_RATIO) {
            val shrunk = cells * ratio
            return AloneResult.Fitted(
                usedCells = shrunk,
                record = SqueezeRecord(
                    charIndex = unit.start,
                    kind = SqueezeKind.FontMicroShrink,
                    savedCells = cells - shrunk,
                ),
            )
        }

        // 第三档：微缩仍低于可读下限，判不可断，交上层回排。
        return AloneResult.Unbreakable(
            offset = unit.start,
            reason = "不可断单元：下标 ${unit.start} 的单元占 $cells 格，行宽预算 $budget 格，" +
                "微缩比例 $ratio 低于下限 $MIN_SHRINK_RATIO，无法在可读范围内容纳",
        )
    }

    /** 避头回退的容纳结果：拉回上行后可容，或判不可断。 */
    private sealed class PullbackResult {
        data class Fitted(
            val usedCells: Float,
            val records: List<SqueezeRecord>,
        ) : PullbackResult()

        data class Unbreakable(
            val offset: Int,
            val reason: String,
        ) : PullbackResult()
    }

    /**
     * 避头拉回：把避头标点留在上行尾部，先压标点半格，再对整行微缩；都不满足则不可断。
     *
     * @param lineUnits 当前行已有单元。
     * @param incoming 被避头禁则留在上行的标点单元。
     * @param lineUsed 当前行已用格数。
     * @param incomingCells 标点单元常规格数。
     */
    private fun fitPullback(
        lineUnits: List<Unit>,
        incoming: Unit,
        lineUsed: Float,
        incomingCells: Float,
        budget: Float,
        text: CharSequence,
    ): PullbackResult {
        val combined = lineUsed + incomingCells
        val overflow = combined - budget

        // 第一档：标点挤压。溢出在容忍内且压半格后可容。
        if (incoming.kind == UnitKind.Punct &&
            overflow <= MAX_PUNCT_SQUEEZE_OVERFLOW_CELLS &&
            lineUsed + PUNCT_SQUEEZED_CELLS <= budget
        ) {
            val record = SqueezeRecord(
                charIndex = incoming.start,
                kind = SqueezeKind.PunctuationCompression,
                savedCells = incomingCells - PUNCT_SQUEEZED_CELLS,
            )
            return PullbackResult.Fitted(lineUsed + PUNCT_SQUEEZED_CELLS, listOf(record))
        }

        // 第二档：整行微缩。比例不得低于可读下限。
        val ratio = budget / combined
        if (ratio >= MIN_SHRINK_RATIO) {
            val anchor = lineUnits.firstOrNull()?.start ?: incoming.start
            val record = SqueezeRecord(
                charIndex = anchor,
                kind = SqueezeKind.FontMicroShrink,
                savedCells = combined - budget,
            )
            return PullbackResult.Fitted(budget, listOf(record))
        }

        // 第三档：避头拉回后仍超微缩下限，不可断；原因带首字符便于回源。
        val headChar = charAt(text, incoming.start)
        return PullbackResult.Unbreakable(
            offset = incoming.start,
            reason = "避头回退失败：下标 ${incoming.start} 的避头标点「$headChar」拉回上行后" +
                "占 $combined 格，超行宽预算 $budget 格，微缩比例 $ratio 低于下限 " +
                "$MIN_SHRINK_RATIO，须上层放宽行宽或回排",
        )
    }
}

/**
 * 一行文本切片（不可变；下标对齐原文，相邻切片首尾相接、不漏字符）。
 *
 * @param startIndex 起始字符下标（含）。
 * @param endIndex 结束字符下标（不含）。
 * @param usedCells 该行实占格数（挤压 / 微缩后口径）。
 */
data class LineSlice(
    val startIndex: Int,
    val endIndex: Int,
    val usedCells: Float,
)

/** 避让记录类型：标点挤压或整行字号微缩。 */
enum class SqueezeKind {
    /** 标点压半格：句读 / 括注字身收窄。 */
    PunctuationCompression,

    /** 字号微缩：整行按比例下压到可容区间。 */
    FontMicroShrink,
}

/**
 * 单处避让记录（不可变）。
 *
 * @param charIndex 避让作用到的首字符下标（回源定位用）。
 * @param kind 避让方式。
 * @param savedCells 相对常规格数省下的格数（≥ 0）。
 */
data class SqueezeRecord(
    val charIndex: Int,
    val kind: SqueezeKind,
    val savedCells: Float,
)

/**
 * 横排断行决策（sealed 四态；每个分支携带定位信息与非空理由，供分页 / 渲染层逐行消费）。
 *
 * 视觉样式不在本件：行距、字距、墨色、微缩后的实际字号由后置皮肤层按决策类型取值。
 */
sealed class LineBreakDecision {

    /** 正常断行：全部单元在预算内容纳，未做挤压 / 微缩。 */
    data class Broken(
        val lines: List<LineSlice>,
        val breaks: List<Int>,
    ) : LineBreakDecision()

    /** 避让后可容：存在标点挤压或字号微缩记录；[lines] 为避让后的行切片。 */
    data class Squeezed(
        val lines: List<LineSlice>,
        val squeezedAt: List<SqueezeRecord>,
    ) : LineBreakDecision()

    /** 不可断：单个原子单元 / 避头回退在可读下限内仍无法容纳；[offset] 为受阻首字符下标。 */
    data class Unbreakable(
        val offset: Int,
        val reason: String,
    ) : LineBreakDecision()

    /** 数据不足：空文本 / 纯空白 / 行宽非法；[reason] 非空，上层走显式待定分支。 */
    data class InsufficientData(
        val reason: String,
    ) : LineBreakDecision()
}
