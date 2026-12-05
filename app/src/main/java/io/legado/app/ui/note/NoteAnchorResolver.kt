package io.legado.app.ui.note

import kotlin.math.abs

/**
 * WB307 · 笔记段落锚定与失效回退判定归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 原文锚定命中优先：先在当前正文里扫描锚点原文子串；唯一命中即钉回，记
 *    [AnchorStrategy.EXACT_UNIQUE]；
 *  - 多处命中消歧：取前后文窗口内的紧邻文本作指纹；指纹可辨时按距旧段落偏移最近落点，
 *    记 [AnchorStrategy.CONTEXT_DISAMBIGUATED]；指纹全部相同不可辨时按正文出现顺序取
 *    首现，记 [AnchorStrategy.FIRST_OCCURRENCE]，确定序、不并列交人工；
 *  - 失效段落回退：锚点原文零次出现后，按旧段落偏移回退；偏移合法且目标段非空、与锚点
 *    有共同字符，回退到该段，记 [AnchorStrategy.PARAGRAPH_FALLBACK]；
 *  - 孤立态：偏移越界、目标段空白、整段被改写三种落空分别落 [NoteAnchorState.Orphaned]
 *    并带失败原因；不静默降级、不猜默认落点；
 *  - 确定性：同输入两次裁决逐字段一致；无 IO、无 clock、无协程、无随机，入参字符串不改写。
 *
 * 〔纯净度承诺〕纯 Kotlin：不接 ViewModel / Adapter 实例、不碰平台类型；本件不 import
 * `android.*` / `androidx.*`，同包状态类型直接引用。非法输入不抛业务异常，落拒绝态。
 */
object NoteAnchorResolver {

    /** 前后文指纹各取字符数缺省值（字）；阈值集中此处，分支内不散落魔法数。 */
    const val DEFAULT_CONTEXT_WINDOW: Int = 8

    /**
     * 单条笔记锚定入口：按「输入校验 → 原文扫描 → 多处消歧 → 段落偏移回退」出封闭结果。
     *
     * 校验顺序固定为：正文空白 → 锚点空白 → 窗口负值 → 偏移负值；首个失败即返回拒绝分支，
     * 保证同一输入两次裁决走同一分支。
     *
     * @param body 当前笔记正文；段落以换行符切分
     * @param anchorText 保存时记下的锚点原文；身份锚点，空白属拒入
     * @param contextWindow 前后文各取字符数；负值落拒绝分支
     * @param oldParagraphOffset 保存时所在段落序号（0 起始）；负值落拒绝分支，越界落孤立态
     */
    fun resolve(
        body: String,
        anchorText: String,
        contextWindow: Int,
        oldParagraphOffset: Int,
    ): NoteAnchorState {
        if (body.isBlank()) {
            return NoteAnchorState.Rejected(
                reason = RejectReason.EMPTY_BODY,
                message = "笔记正文为空，无段落可锚定笔记",
            )
        }
        if (anchorText.isBlank()) {
            return NoteAnchorState.Rejected(
                reason = RejectReason.BLANK_ANCHOR,
                message = "锚点原文为空白串，无身份线索可匹配",
            )
        }
        if (contextWindow < 0) {
            return NoteAnchorState.Rejected(
                reason = RejectReason.INVALID_WINDOW,
                message = "前后文窗口 $contextWindow 为负值，指纹通道不可用",
            )
        }
        if (oldParagraphOffset < 0) {
            return NoteAnchorState.Rejected(
                reason = RejectReason.INVALID_OFFSET,
                message = "旧段落偏移 $oldParagraphOffset 为负值，记录不可用",
            )
        }

        val paragraphs = body.split("\n")
        val paragraphStarts = paragraphStarts(paragraphs)
        val occurrences = findOccurrences(body, anchorText, paragraphStarts, contextWindow)

        if (occurrences.isEmpty()) {
            return fallbackByParagraph(paragraphs, anchorText, oldParagraphOffset)
        }
        if (occurrences.size == 1) {
            val only = occurrences.first()
            return NoteAnchorState.Anchored(
                paragraphIndex = only.paragraphIndex,
                charStart = only.start,
                charEnd = only.end,
                strategy = AnchorStrategy.EXACT_UNIQUE,
            )
        }
        return disambiguate(occurrences, oldParagraphOffset)
    }

    /** 多处命中消歧：指纹全同不可辨取首现；可辨按距旧段落偏移最近，并列按起点升序取首现。 */
    private fun disambiguate(
        occurrences: List<Occurrence>,
        oldParagraphOffset: Int,
    ): NoteAnchorState {
        val fingerprints = occurrences.map { it.fingerprint }.toSet()
        if (fingerprints.size == 1) {
            val first = occurrences.first()
            return NoteAnchorState.Anchored(
                paragraphIndex = first.paragraphIndex,
                charStart = first.start,
                charEnd = first.end,
                strategy = AnchorStrategy.FIRST_OCCURRENCE,
            )
        }
        val nearest = occurrences.minWith(
            compareBy(
                { abs(it.paragraphIndex - oldParagraphOffset) },
                { it.start },
            ),
        )
        return NoteAnchorState.Anchored(
            paragraphIndex = nearest.paragraphIndex,
            charStart = nearest.start,
            charEnd = nearest.end,
            strategy = AnchorStrategy.CONTEXT_DISAMBIGUATED,
        )
    }

    /** 段落偏移回退：越界 / 空白段 / 整段改写分别落孤立态；槽位仍有效且内容相关才回退钉回。 */
    private fun fallbackByParagraph(
        paragraphs: List<String>,
        anchorText: String,
        offset: Int,
    ): NoteAnchorState {
        if (offset >= paragraphs.size) {
            return NoteAnchorState.Orphaned(
                reason = OrphanReason.OFFSET_OUT_OF_RANGE,
                message = "锚点原文未命中，旧段落偏移 $offset 越过正文末尾（共 ${paragraphs.size} 段），目标段不存在",
            )
        }
        val target = paragraphs[offset]
        if (target.isBlank()) {
            return NoteAnchorState.Orphaned(
                reason = OrphanReason.BLANK_TARGET_PARAGRAPH,
                message = "锚点原文未命中，回退目标段（第 $offset 段）为空白段，无可贴回的有效内容",
            )
        }
        if (!sharesCharacter(anchorText, target)) {
            return NoteAnchorState.Orphaned(
                reason = OrphanReason.BODY_REPLACED,
                message = "锚点原文未命中，第 $offset 段与锚点无共同字符，正文已被整体替换，原值保留待人工找回",
            )
        }
        return NoteAnchorState.FallbackParagraph(
            paragraphIndex = offset,
            strategy = AnchorStrategy.PARAGRAPH_FALLBACK,
            message = "锚点原文已不在当前正文，按旧段落偏移钉回第 $offset 段",
        )
    }

    /** 原文子串全正文扫描：返回全部出现位置，顺序按正文起点升序（确定性排序）。 */
    private fun findOccurrences(
        body: String,
        anchorText: String,
        paragraphStarts: List<Int>,
        contextWindow: Int,
    ): List<Occurrence> {
        val out = mutableListOf<Occurrence>()
        var cursor = body.indexOf(anchorText)
        while (cursor >= 0) {
            val end = cursor + anchorText.length
            val paraIndex = paragraphIndexAt(paragraphStarts, cursor)
            val paraStart = paragraphStarts[paraIndex]
            // 本段字符半开区间 [paraStart, paraCharEnd)：中段止于下段起点前一字（换行位除外），末段止于正文末尾。
            val nextStart = paragraphStarts.getOrElse(paraIndex + 1) { body.length }
            val paraCharEnd = if (paraIndex + 1 < paragraphStarts.size) nextStart - 1 else body.length
            // 指纹窗口只在本段内截取：跨段重复段落的前后文不互相串味，保证同文重复段指纹一致。
            val before = body.substring(maxOf(paraStart, cursor - contextWindow), cursor)
            val after = body.substring(end, minOf(paraCharEnd, end + contextWindow))
            out += Occurrence(
                paragraphIndex = paraIndex,
                start = cursor,
                end = end,
                fingerprint = before + "|" + after,
            )
            cursor = body.indexOf(anchorText, cursor + 1)
        }
        return out
    }

    /** 计算每段在正文中的字符起点（0 起始），供字符偏移反查段落序号。 */
    private fun paragraphStarts(paragraphs: List<String>): List<Int> {
        val starts = mutableListOf<Int>()
        var acc = 0
        for (paragraph in paragraphs) {
            starts += acc
            acc += paragraph.length + 1
        }
        return starts
    }

    /** 字符偏移所在段落序号：按段起点升序定位，落在某段起点与下段起点之间即该段。 */
    private fun paragraphIndexAt(starts: List<Int>, offset: Int): Int {
        var idx = 0
        while (idx + 1 < starts.size && starts[idx + 1] <= offset) {
            idx++
        }
        return idx
    }

    /** 锚点与目标段是否存在共同字符；无共同字符视为整段被改写。 */
    private fun sharesCharacter(anchorText: String, paragraph: String): Boolean {
        val anchorChars = anchorText.toSet()
        return paragraph.any { it in anchorChars }
    }

    /** 原文出现位置中间记录：段落序号 + 半开区间 + 前后文指纹；消歧前的裸定位结果。 */
    private data class Occurrence(
        val paragraphIndex: Int,
        val start: Int,
        val end: Int,
        val fingerprint: String,
    )
}
