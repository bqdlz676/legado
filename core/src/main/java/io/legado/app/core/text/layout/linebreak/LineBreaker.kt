package io.legado.app.core.text.layout.linebreak

/**
 * 一行折行结果：原文直摘区间 + 断点类型 + 悬挂标记 + 本行占用宽。
 *
 * 〔区间口径〕半开区间 `[start, end)`；[text] 恒等于 `source.substring(start, end)`，
 * 空白单元不进行，标点随原文保留，不做省略号替换。
 */
data class BrokenLine(
    val text: String,
    val start: Int,
    val end: Int,
    val kind: BreakCandidate,
    val hung: Boolean,
    val width: Double,
)

/**
 * 断行总结果：行序列 + 汇总统计。
 */
data class BreakResult(
    val lines: List<BrokenLine>,
    val stats: BreakStats,
)

/**
 * 断行与禁则内核：贪心累积 → 超宽回退最近合法断点 → 行首 / 行尾禁则配合
 * [HangPolicy] 处置 → 无合法断点走 [BreakCandidate.Emergency] 硬切并打标。
 *
 * 〔算法口径〕
 * 1. 先把原文切成不可再分单元：ASCII 字母数字串整体为一个词单元（内部不可断），
 *    其余字符逐字成单元，空白不占单元、不随行携带；显式换行 `\n` 为强制单元。
 * 2. 贪心累积单元到当前行；下一单元加入即超宽时，在当前行末回退到合法断点。
 * 3. 断点禁则：下一单元首字属行首禁则、或当前行末字属行尾禁则时，按策略处置：
 *    [HangPolicy.HANG] 悬挂保留断点并打悬挂标；[HangPolicy.SQUEEZE] 先把违禁
 *    标点挤窄挂上行尾，挤不下再推移；[HangPolicy.PUSH] 违禁字符整体移邻行。
 * 4. 单个不可拆单元本身超宽、且行内无任何断点时，按宽硬切成 [Emergency] 行，
 *    剩余字符回灌单元序列继续排，不丢字、不空白态。
 *
 * 〔划界〕纯 Kotlin 标准库，不读资产、不联网、不持全局状态；与 `core/text/`
 * 下 match / glossary / normalize / sentence / sortkey 各包互不引用。
 */
object LineBreaker {

    /**
     * 断行入口。[maxWidth] 为每行版心可用宽（与字宽同一尺度）；[metrics] 注入
     * 字宽分档策略；[policy] 为禁则处置口径，缺省 [HangPolicy.DEFAULT]。
     */
    fun breakLines(
        text: String,
        maxWidth: Double,
        metrics: GlyphMetrics = GlyphMetrics.Default,
        policy: HangPolicy = HangPolicy.DEFAULT,
    ): BreakResult {
        if (text.isEmpty()) return BreakResult(emptyList(), BreakStats.Empty)
        val units = tokenize(text, metrics).toMutableList()
        val out = mutableListOf<BrokenLine>()
        val counters = Counters()
        pack(units, text, maxWidth, metrics, policy, out, counters)
        val stats = BreakStats.fromLines(
            lineLengths = out.map { it.text.length },
            emergencyCount = counters.emergency,
            hangCount = counters.hang,
        )
        return BreakResult(out, stats)
    }

    /** 断行循环内累加的计数器；私有可变，不外泄。 */
    private class Counters(var emergency: Int = 0, var hang: Int = 0)

    /** 不可再分排版单元。 */
    private data class Unit(
        val start: Int,
        val end: Int,
        val text: String,
        val width: Double,
        val word: Boolean,
        val newline: Boolean = false,
    )

    /** 边界裁决结果：keep 为保留进本行的单元全局序号，nextCursor 为下一未消费单元。 */
    private data class BoundaryDecision(
        val keep: List<Int>,
        val nextCursor: Int,
        val hung: Boolean,
        val kind: BreakCandidate,
        val width: Double,
    )

    private fun pack(
        units: MutableList<Unit>,
        source: String,
        maxWidth: Double,
        metrics: GlyphMetrics,
        policy: HangPolicy,
        out: MutableList<BrokenLine>,
        counters: Counters,
    ) {
        val cur = mutableListOf<Int>()
        var curWidth = 0.0
        var i = 0
        while (i < units.size) {
            val u = units[i]
            if (u.newline) {
                flushCurrent(units, cur, curWidth, BreakCandidate.Forced(u.start), source, out)
                cur.clear()
                curWidth = 0.0
                i++
                continue
            }
            if (cur.isEmpty() && u.width > maxWidth) {
                emergencyCut(units, u, i, source, maxWidth, metrics, out, counters)
                continue
            }
            if (cur.isNotEmpty() && curWidth + u.width > maxWidth) {
                val decision = resolveBoundary(
                    units, cur, i, curWidth, maxWidth, metrics, policy, counters,
                )
                emitLine(units, decision.keep, decision.kind, decision.hung, decision.width, source, out)
                cur.clear()
                curWidth = 0.0
                i = decision.nextCursor
                continue
            }
            cur.add(i)
            curWidth += u.width
            i++
        }
        if (cur.isNotEmpty()) {
            flushCurrent(units, cur, curWidth, BreakCandidate.Soft(units[cur.last()].end), source, out)
        }
    }

    /** 超宽单元紧急硬切：按宽逐字切出一行，剩余字符回灌单元序列续排。 */
    private fun emergencyCut(
        units: MutableList<Unit>,
        u: Unit,
        index: Int,
        source: String,
        maxWidth: Double,
        metrics: GlyphMetrics,
        out: MutableList<BrokenLine>,
        counters: Counters,
    ) {
        counters.emergency++
        var k = u.start
        var w = 0.0
        while (k < u.end && w + metrics.widthOf(source[k]) <= maxWidth) {
            w += metrics.widthOf(source[k])
            k++
        }
        if (k == u.start) k = u.start + 1 // 至少落一字，防空行死循环
        out += BrokenLine(
            text = source.substring(u.start, k),
            start = u.start,
            end = k,
            kind = BreakCandidate.Emergency(k),
            hung = false,
            width = w,
        )
        units.removeAt(index)
        val leftover = source.substring(k, u.end)
        val shifted = tokenize(leftover, metrics).map {
            it.copy(start = it.start + k, end = it.end + k)
        }
        units.addAll(index, shifted)
    }

    /** 边界裁决：按策略处置行首 / 行尾禁则冲突。 */
    private fun resolveBoundary(
        units: List<Unit>,
        cur: List<Int>,
        nextIdx: Int,
        curWidth: Double,
        maxWidth: Double,
        metrics: GlyphMetrics,
        policy: HangPolicy,
        counters: Counters,
    ): BoundaryDecision {
        val lastUnit = units[cur.last()]
        val nextUnit = units[nextIdx]
        val nextStartForbidden = BreakRules.isLineStartForbidden(nextUnit.text.first())
        val prevEndForbidden = BreakRules.isLineEndForbidden(lastUnit.text.last())
        val forbidden = nextStartForbidden || prevEndForbidden

        return when (policy) {
            HangPolicy.HANG -> {
                val hung = forbidden
                if (hung) counters.hang++
                BoundaryDecision(cur, nextIdx, hung, BreakCandidate.Soft(lastUnit.end), curWidth)
            }
            HangPolicy.SQUEEZE -> {
                if (!forbidden) {
                    BoundaryDecision(cur, nextIdx, false, BreakCandidate.Soft(lastUnit.end), curWidth)
                } else if (nextStartForbidden) {
                    val squeezedWidth = curWidth +
                        metrics.compressedWidthOf(nextUnit.text.first())
                    if (squeezedWidth <= maxWidth) {
                        val keep = cur + nextIdx
                        BoundaryDecision(
                            keep, nextIdx + 1, false,
                            BreakCandidate.Soft(nextUnit.end), squeezedWidth,
                        )
                    } else {
                        pushBoundary(units, cur, nextIdx, curWidth)
                    }
                } else {
                    pushBoundary(units, cur, nextIdx, curWidth)
                }
            }
            HangPolicy.PUSH -> pushBoundary(units, cur, nextIdx, curWidth)
        }
    }

    /** 推移口径：行首禁则标点拉回上行尾；行尾禁则开标点摘出上行推下行。 */
    private fun pushBoundary(
        units: List<Unit>,
        cur: List<Int>,
        nextIdx: Int,
        curWidth: Double,
    ): BoundaryDecision {
        val nextUnit = units[nextIdx]
        val nextStartForbidden = BreakRules.isLineStartForbidden(nextUnit.text.first())
        if (nextStartForbidden) {
            val keep = cur + nextIdx
            val width = curWidth + nextUnit.width
            return BoundaryDecision(
                keep, nextIdx + 1, false, BreakCandidate.Soft(nextUnit.end), width,
            )
        }
        if (cur.size > 1) {
            val keep = cur.dropLast(1)
            val removed = units[cur.last()]
            val width = curWidth - removed.width
            // 行尾禁则开标点摘出上行后须回采到下行首（与旧 core/compute/LineBreakPolicy 的
            // requeue 同口径）：nextCursor 指被摘单元下标而非下一单元；原 nextIdx 会把被摘
            // 单元跳过，开标点从行序列丢失（自检“逐行拼接 == 原文”据此掉字）。适用条件：本推移分支。
            return BoundaryDecision(keep, cur.last(), false, BreakCandidate.Soft(units[keep.last()].end), width)
        }
        // 上行只剩开标点：标点不能孤悬行尾，也不能独自成行，强行把下一单元挂
        // 上行同线（接受超宽）；开标点与其后首字必须同线是硬约束，优先于版心宽。
        val keep = cur + nextIdx
        val width = curWidth + nextUnit.width
        return BoundaryDecision(keep, nextIdx + 1, false, BreakCandidate.Soft(nextUnit.end), width)
    }

    /** 换行单元序列化为一行；文本按原文区间直摘。 */
    private fun flushCurrent(
        units: List<Unit>,
        cur: List<Int>,
        curWidth: Double,
        kind: BreakCandidate,
        source: String,
        out: MutableList<BrokenLine>,
    ) {
        if (cur.isEmpty()) return
        val first = units[cur.first()]
        val last = units[cur.last()]
        out += BrokenLine(
            text = source.substring(first.start, last.end),
            start = first.start,
            end = last.end,
            kind = kind,
            hung = false,
            width = curWidth,
        )
    }

    private fun emitLine(
        units: List<Unit>,
        indices: List<Int>,
        kind: BreakCandidate,
        hung: Boolean,
        width: Double,
        source: String,
        out: MutableList<BrokenLine>,
    ) {
        val first = units[indices.first()]
        val last = units[indices.last()]
        out += BrokenLine(
            text = source.substring(first.start, last.end),
            start = first.start,
            end = last.end,
            kind = kind,
            hung = hung,
            width = width,
        )
    }

    /** 单元切分：ASCII 字母数字串整体成词单元，其余逐字；空白跳过；换行单独成单元。 */
    private fun tokenize(text: String, metrics: GlyphMetrics): List<Unit> {
        val out = mutableListOf<Unit>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\n') {
                out += Unit(i, i + 1, "\n", 0.0, word = false, newline = true)
                i++
                continue
            }
            if (c == ' ' || c == '\t') {
                i++
                continue
            }
            if (isWordChar(c)) {
                var j = i + 1
                while (j < text.length && isWordChar(text[j])) j++
                val width = (i until j).sumOf { metrics.widthOf(text[it]) }
                out += Unit(i, j, text.substring(i, j), width, word = true)
                i = j
                continue
            }
            out += Unit(i, i + 1, c.toString(), metrics.widthOf(c), word = false)
            i++
        }
        return out
    }

    /** 词单元判定：仅 ASCII 字母 / 数字 / 下划线；汉字不进词单元，保持逐字可断。 */
    private fun isWordChar(c: Char): Boolean =
        c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_'
}
