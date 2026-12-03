package io.legado.app.ui.video

/**
 * 字幕断行纯函数裁决器（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕所有「正文 × 行宽权重 × 行数上限 → 断行状态」的裁决收口在 [wrap] / [reduce]：
 * 按权重累计装字，切点优先取最近空白，其次取标点后，都没有才按字符硬断；行数达上限仍溢出时末行
 * 省略并标记、显式计溢出权重；空文本、行宽非正、行数上限非法、文本超硬上限、单字超宽一律拒绝。
 * 同一输入多次裁决必得同一结果（幂等、确定序），结果只依赖原文顺序，不依赖 hash 序。
 *
 * 〔纯净度承诺〕纯函数簇：无 IO、无随机、无可变全局、无平台依赖；非法输入不抛异常，返回
 * [SubtitleLineWrapState.Rejected]。度量口径为字符权重（全角 2 / 半角 1），不读实测字形墨宽；
 * 字符按码点迭代，代理对整体保留，禁按 UTF-16 代码单元粗暴截断。
 */
object SubtitleLineWrapper {

    /**
     * 纯函数归并：当前态 + 事件 → 下一态。
     *
     * 事件分发到 [wrap]；本函数不抛任何异常。
     */
    fun reduce(
        state: SubtitleLineWrapState,
        event: SubtitleLineWrapEvent,
    ): SubtitleLineWrapState = when (event) {
        is SubtitleLineWrapEvent.WrapRequest -> wrap(
            text = event.text,
            maxLineWeight = event.maxLineWeight,
            maxLines = event.maxLines,
            allowEllipsis = event.allowEllipsis,
        )
    }

    /**
     * 按最大行宽权重断一条字幕正文。
     *
     * @param text 字幕正文；空串 / 纯空白返回 [SubtitleLineWrapRejectReason.EmptyText]
     * @param maxLineWeight 单行最大权重；0 或负值返回 [SubtitleLineWrapRejectReason.IllegalLineWidth]
     * @param maxLines 行数上限；越出 [SubtitleLineWrapPolicy.MIN_LINES]…[SubtitleLineWrapPolicy.MAX_LINES]
     *   返回 [SubtitleLineWrapRejectReason.IllegalLineCountLimit]
     * @param allowEllipsis 行数达上限仍溢出时是否在末行追加省略标记
     * @return sealed 两态：[SubtitleLineWrapState.Wrapped] / [SubtitleLineWrapState.Rejected]
     */
    fun wrap(
        text: CharSequence,
        maxLineWeight: Int = SubtitleLineWrapPolicy.DEFAULT_MAX_LINE_WEIGHT,
        maxLines: Int = SubtitleLineWrapPolicy.MAX_LINES,
        allowEllipsis: Boolean = true,
    ): SubtitleLineWrapState {
        // 边界①：行宽权重 ≤ 0 时任何字符都无法落格，显式分支，不静默兜底。
        if (maxLineWeight <= 0) {
            val detail = if (maxLineWeight < 0) {
                "负行宽权重：$maxLineWeight（< 0），行宽字段非法，须上层回传有效行宽"
            } else {
                "行宽权重为 0：单行容量 0 权重，字符无法落格，须上层回传有效行宽"
            }
            return SubtitleLineWrapState.Rejected(
                SubtitleLineWrapRejectReason.IllegalLineWidth(maxLineWeight, detail),
            )
        }

        // 边界②：行数上限越出允许区间（1…MAX_LINES），显式分支拒绝。
        if (maxLines < SubtitleLineWrapPolicy.MIN_LINES || maxLines > SubtitleLineWrapPolicy.MAX_LINES) {
            val detail = when {
                maxLines < SubtitleLineWrapPolicy.MIN_LINES ->
                    "行数上限 $maxLines 小于下限 ${SubtitleLineWrapPolicy.MIN_LINES}，无可落字版面"
                else ->
                    "行数上限 $maxLines 大于上屏硬约束 ${SubtitleLineWrapPolicy.MAX_LINES}，须按至多两行收敛"
            }
            return SubtitleLineWrapState.Rejected(
                SubtitleLineWrapRejectReason.IllegalLineCountLimit(maxLines, detail),
            )
        }

        // 归一化为码点序列：裁边缘空白、连续空白折叠为单空格；按码点迭代以完整保留代理对。
        val cps = normalize(text)

        // 边界③：折叠后无有效字符，不产出空行。
        if (cps.isEmpty()) {
            return SubtitleLineWrapState.Rejected(
                SubtitleLineWrapRejectReason.EmptyText(
                    "空文本或纯空白：裁掉边缘与连续空白后无有效字符，须上层回传正文",
                ),
            )
        }

        val totalWeight = cps.sumOf { weightOf(it) }

        // 边界④：整段权重超文本硬上限，不在上屏前处理无限长串。
        if (totalWeight > SubtitleLineWrapPolicy.MAX_TEXT_WEIGHT) {
            return SubtitleLineWrapState.Rejected(
                SubtitleLineWrapRejectReason.TextOverHardLimit(
                    weight = totalWeight,
                    limit = SubtitleLineWrapPolicy.MAX_TEXT_WEIGHT,
                    detail = "文本权重和 $totalWeight 超过硬上限 ${SubtitleLineWrapPolicy.MAX_TEXT_WEIGHT}，须上游拆分或截断",
                ),
            )
        }

        // 边界⑤：任一不可拆单元（整字 / 代理对）权重超行宽，显式拒绝，不拆字符。
        val tooWide = cps.firstOrNull { weightOf(it) > maxLineWeight }
        if (tooWide != null) {
            return SubtitleLineWrapState.Rejected(
                SubtitleLineWrapRejectReason.SingleCharTooWide(
                    atomDesc = describeAtom(tooWide),
                    attemptedWidth = maxLineWeight,
                    detail = "该单元权重 ${weightOf(tooWide)} 超出行宽 $maxLineWeight，不可拆开放入单行",
                ),
            )
        }

        // 贪心装行 → 按行数上限收敛 → 溢出省略或显式计权重。
        val rawLines = fillLines(cps, maxLineWeight)
        return converge(rawLines, maxLines, maxLineWeight, allowEllipsis)
    }

    // ---- 内部实现 ----

    /** 贪心按权重装行；装不下时按「空白 → 标点 → 硬断」优先级选切点，新行从切点后续字符开始。 */
    private fun fillLines(cps: List<Int>, width: Int): List<List<Int>> {
        val lines = mutableListOf<MutableList<Int>>()
        var current = mutableListOf<Int>()
        var currentWeight = 0
        for (cp in cps) {
            val w = weightOf(cp)
            if (current.isEmpty()) {
                current.add(cp)
                currentWeight = w
                continue
            }
            if (currentWeight + w <= width) {
                current.add(cp)
                currentWeight += w
                continue
            }
            val cut = chooseCut(current)
            val kept = current.subList(0, cut).toMutableList()
            val rest = current.subList(cut, current.size).toMutableList()
            while (rest.isNotEmpty() && rest.first() == SPACE_CP) rest.removeAt(0)
            if (kept.isNotEmpty()) lines.add(kept)
            rest.add(cp)
            current = rest
            currentWeight = rest.sumOf { weightOf(it) }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }

    /**
     * 选切点：优先最近空白（空白留在切点外、不拖入行尾）；其次最近标点（标点留在上行末尾）；
     * 都没有则在当前行末硬断。切点只沿原文顺序回扫，结果确定。
     */
    private fun chooseCut(line: List<Int>): Int {
        for (i in line.indices.reversed()) {
            if (line[i] == SPACE_CP) return i
        }
        for (i in line.indices.reversed()) {
            if (line[i] in PUNCT_AFTER_BREAK) return i + 1
        }
        return line.size
    }

    /** 行数收敛：未超上限直接成线；超上限时余下字符并入末行，再按省略开关处理溢出。 */
    private fun converge(
        lines: List<List<Int>>,
        maxLines: Int,
        width: Int,
        allowEllipsis: Boolean,
    ): SubtitleLineWrapState {
        if (lines.size <= maxLines) {
            val built = lines.map { buildLine(it) }
            return SubtitleLineWrapState.Wrapped(
                lines = built,
                totalWeight = built.sumOf { it.weight },
                ellipsized = false,
                overflowWeight = 0,
            )
        }

        val kept = lines.take(maxLines - 1).toMutableList()
        val mergedOverflow = lines.drop(maxLines - 1).flatten()
        kept.add(mergedOverflow)

        val lastWeight = mergedOverflow.sumOf { weightOf(it) }
        if (lastWeight <= width) {
            val built = kept.map { buildLine(it) }
            return SubtitleLineWrapState.Wrapped(
                lines = built,
                totalWeight = built.sumOf { it.weight },
                ellipsized = false,
                overflowWeight = 0,
            )
        }

        val overflowWeight = lastWeight - width
        if (allowEllipsis) {
            val fitted = fitWithEllipsis(mergedOverflow, width)
            val built = kept.dropLast(1).map { buildLine(it) } + fitted
            return SubtitleLineWrapState.Wrapped(
                lines = built,
                totalWeight = built.sumOf { it.weight },
                ellipsized = true,
                overflowWeight = overflowWeight,
            )
        }

        val built = kept.map { buildLine(it) }
        return SubtitleLineWrapState.Wrapped(
            lines = built,
            totalWeight = built.sumOf { it.weight },
            ellipsized = false,
            overflowWeight = overflowWeight,
        )
    }

    /** 末行省略拟合：留出省略号权重后装入前缀字符，再追加省略标记；省略号放不下时退回首字。 */
    private fun fitWithEllipsis(cps: List<Int>, width: Int): SubtitleLineWrapLine {
        val ellipsisWeight = SubtitleLineWrapPolicy.WEIGHT_FULL_WIDTH
        val budget = width - ellipsisWeight
        val kept = mutableListOf<Int>()
        var keptWeight = 0
        for (cp in cps) {
            val cw = weightOf(cp)
            if (keptWeight + cw > budget) break
            kept.add(cp)
            keptWeight += cw
        }
        val text = when {
            kept.isNotEmpty() -> buildText(kept) + SubtitleLineWrapPolicy.ELLIPSIS
            cps.isNotEmpty() -> buildText(listOf(cps[0]))
            else -> ""
        }
        val lineWeight = if (kept.isNotEmpty()) keptWeight + ellipsisWeight else weightOf(cps.first())
        return SubtitleLineWrapLine(text, lineWeight)
    }

    /** 由码点序列装配一行：文本与权重和成对产出。 */
    private fun buildLine(cps: List<Int>): SubtitleLineWrapLine =
        SubtitleLineWrapLine(buildText(cps), cps.sumOf { weightOf(it) })

    /** 码点序列装配字符串；`appendCodePoint` 保证代理对整体成字，不按代码单元截断。 */
    private fun buildText(cps: List<Int>): String {
        val sb = StringBuilder()
        cps.forEach { sb.appendCodePoint(it) }
        return sb.toString()
    }

    /**
     * 文本归一：码点迭代；边缘空白裁掉；行内连续空白（空格 / 制表符等）折叠为单空格；
     * 不删非空白字符，归一前后非空白字符一一对应。
     */
    private fun normalize(text: CharSequence): List<Int> {
        val out = ArrayList<Int>()
        var prevSpace = false
        var started = false
        text.codePoints().forEach { cp ->
            if (Character.isWhitespace(cp)) {
                if (started && !prevSpace) {
                    out.add(SPACE_CP)
                    prevSpace = true
                }
            } else {
                out.add(cp)
                prevSpace = false
                started = true
            }
        }
        while (out.isNotEmpty() && out.last() == SPACE_CP) out.removeAt(out.size - 1)
        return out
    }

    /** 字符权重：全角记 [SubtitleLineWrapPolicy.WEIGHT_FULL_WIDTH]，其余记半角权重。 */
    private fun weightOf(cp: Int): Int =
        if (isFullWidth(cp)) SubtitleLineWrapPolicy.WEIGHT_FULL_WIDTH
        else SubtitleLineWrapPolicy.WEIGHT_HALF_WIDTH

    /**
     * 全角判定：CJK 表意文字、假名、谚文、全角形式、CJK 标点、宽 emoji 归全角；拉丁 / 数字 /
     * 半角标点 / 空格归半角。区间为兜底排版口径，未接实测字形宽度。
     */
    private fun isFullWidth(cp: Int): Boolean = when (cp) {
        in 0x1100..0x115F,   // 谚文字母
        in 0x2E80..0xA4CF,   // CJK 部首 / 表意文字 / 扩展 A
        in 0xAC00..0xD7A3,   // 谚文音节
        in 0xF900..0xFAFF,   // CJK 兼容表意文字
        in 0xFE30..0xFE4F,   // CJK 兼容形式
        in 0xFF00..0xFF60,   // 全角形式（全角标点 / 拉丁 / 数字）
        in 0xFFE0..0xFFE6,
        in 0x3000..0x303F,   // CJK 符号与标点
        in 0x3040..0x30FF,   // 平假名 / 片假名
        in 0x1F000..0x1FAFF, // 象形文字 / emoji 区段
        -> true
        else -> false
    }

    /** 受阻单元描述：代理对（码点 > 0xFFFF）单独标注，便于拒绝原因可读复核。 */
    private fun describeAtom(cp: Int): String =
        if (cp > 0xFFFF) "代理对字符 ${buildText(listOf(cp))}"
        else "字符 ${buildText(listOf(cp))}"

    /** 空白码点：归一后统一为半角空格。 */
    private const val SPACE_CP: Int = 0x20

    /** 可在其后断行的标点集：断行后标点留在上行末尾，不置次行行首。 */
    private val PUNCT_AFTER_BREAK: Set<Int> = setOf(
        '，'.code, '。'.code, '、'.code, '；'.code, '：'.code, '？'.code, '！'.code,
        ','.code, '.'.code, ';'.code, ':'.code, '?'.code, '!'.code,
        '）'.code, '」'.code, '』'.code, '】'.code, '》'.code, '”'.code, '’'.code,
        '…'.code, '—'.code, '·'.code,
    )
}
