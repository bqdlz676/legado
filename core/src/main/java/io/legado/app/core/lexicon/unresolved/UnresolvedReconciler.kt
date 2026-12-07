package io.legado.app.core.lexicon.unresolved

import io.legado.app.core.text.glossary.GlossaryScanner

/**
 * 行内对账分段（接线清单 A1 对账薄层）：一趟主表 + 台账二次匹配，把一行文本切成互不重叠的
 * 三段类；解析留在 core 纯 JVM，视图只消费分段结果。
 *
 * - [SOLVED] 主表（词条扫描）已解命中：既有样式 / 既有点按链路不动，标注层不重复加记号。
 * - [PENDING] 台账在池待考：常驻虚线 + 「?」角标；与点按气泡共用同一只读台账口径。
 * - [PLAIN] 纯文本：不标。
 *
 * 终态压制：仅 [TerminalState.EXEMPT] / [TerminalState.NOISE] 不标注；其余在池条目
 * （含 SOLVED-CANDIDATE 候选待复核态，读取器映射为 RESOLVED）照标，候选复核前不按已解展示。
 */
enum class UnresolvedSegmentKind { SOLVED, PENDING, PLAIN }

/** 待考区间：[start] 含 / [end] 不含，下标对齐原文；[entry] 为台账首现可标注条目。 */
data class PendingSpan(
    val start: Int,
    val end: Int,
    val entry: UnresolvedEntry,
)

/** 一行对账分段：[start] 含 / [end] 不含；[pending] 仅 [UnresolvedSegmentKind.PENDING] 段携带。 */
data class UnresolvedSegment(
    val start: Int,
    val end: Int,
    val kind: UnresolvedSegmentKind,
    val pending: PendingSpan? = null,
)

/**
 * 一行对账结果：[segments] 按升序互不重叠；[truncated] 为主表扫描预算截断标记，
 * 原样透传标注层（标注不全提示用），不在对账层静默省略。
 */
data class UnresolvedReconcileResult(
    val segments: List<UnresolvedSegment>,
    val truncated: Boolean,
)

/**
 * 主表 / 台账二次匹配薄件：不持资产句柄、不持 UI 状态；扫描器与读取器均由上层注入。
 *
 * 降级口径：[scanner] / [reader] 任一缺件（null）对应一侧静默落空，不抛穿透、不造候选；
 * 单次查询异常按空序列处理。[reader] 在场但 `ledgerPresent=false` 时不产生待考段。
 */
object UnresolvedReconciler {

    /** 台账待考匹配窗口：2–4 字，最长优先，与点按对账口径一致。 */
    const val MIN_WINDOW = 2
    const val MAX_WINDOW = 4

    /** 二次匹配主入口：先圈主表已解区间，已解区间之外再按窗口查台账。 */
    fun reconcile(
        text: CharSequence,
        scanner: GlossaryScanner?,
        reader: UnresolvedLedgerReader?,
    ): UnresolvedReconcileResult {
        val n = text.length
        val solved = solvedRanges(text, scanner)
        val truncated = scanner?.let {
            runCatching { it.scan(text).truncated }.getOrElse { false }
        } ?: false

        val pending = ArrayList<PendingSpan>()
        if (reader != null && reader.ledgerPresent) {
            var i = 0
            while (i < n) {
                if (inRanges(i, solved)) {
                    i++
                    continue
                }
                var hitLen = 0
                var hitEntry: UnresolvedEntry? = null
                for (len in MAX_WINDOW downTo MIN_WINDOW) {
                    if (i + len > n) continue
                    val candidate = text.subSequence(i, i + len).toString().trim()
                    if (candidate.length < MIN_WINDOW) break
                    val entries = runCatching { reader.bySubject(candidate) }
                        .getOrElse { emptyList() }
                    val first = entries.firstOrNull { entry ->
                        val state = runCatching { reader.terminalState(entry.subject) }.getOrNull()
                        state != TerminalState.EXEMPT && state != TerminalState.NOISE
                    }
                    if (first != null) {
                        hitLen = len
                        hitEntry = first
                        break
                    }
                }
                if (hitEntry != null) {
                    pending += PendingSpan(i, i + hitLen, hitEntry)
                    i += hitLen
                } else {
                    i++
                }
            }
        }
        return UnresolvedReconcileResult(
            segments = assemble(text, solved, pending),
            truncated = truncated,
        )
    }

    /** 主表已解区间（半开）；扫描器缺件 / 扫描异常返空序列。 */
    fun solvedRanges(text: CharSequence, scanner: GlossaryScanner?): List<IntRange> {
        if (scanner == null) return emptyList()
        return runCatching {
            scanner.scan(text).hits.map { it.start until it.end }
        }.getOrElse { emptyList() }
    }

    private fun inRanges(index: Int, ranges: List<IntRange>): Boolean =
        ranges.any { index in it }

    /** 把已解区间、待考区间与其余纯文本间隙拼成升序不重叠分段。 */
    private fun assemble(
        text: CharSequence,
        solved: List<IntRange>,
        pending: List<PendingSpan>,
    ): List<UnresolvedSegment> {
        val marks = ArrayList<UnresolvedSegment>()
        solved.forEach {
            marks += UnresolvedSegment(it.first, it.last + 1, UnresolvedSegmentKind.SOLVED)
        }
        pending.forEach {
            marks += UnresolvedSegment(it.start, it.end, UnresolvedSegmentKind.PENDING, it)
        }
        marks.sortBy { it.start }
        val out = ArrayList<UnresolvedSegment>()
        var cursor = 0
        for (m in marks) {
            if (m.start > cursor) {
                out += UnresolvedSegment(cursor, m.start, UnresolvedSegmentKind.PLAIN)
            }
            if (m.end > cursor) cursor = m.end
            out += m
        }
        if (cursor < text.length) {
            out += UnresolvedSegment(cursor, text.length, UnresolvedSegmentKind.PLAIN)
        }
        return out
    }
}
