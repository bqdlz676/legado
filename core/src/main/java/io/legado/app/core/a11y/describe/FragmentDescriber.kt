package io.legado.app.core.a11y.describe

/**
 * 阅读片段语义描述合成内核：把标题、正文行、注音、夹批等分散排版片段合成为一句可直接朗读的文本。
 *
 * 为什么需要它：读屏与朗读拿到的不是整章成文，而是排版层切出的有序片段；本件只做纯字符串
 * 合成——按角色补朗读前缀、夹批落位到所属正文之后依次念出、跨行省略号断行的两段直接连读不插
 * 停顿。不接 TTS、不读坐标与字号、不引平台 API、不碰 IO / 时钟 / 随机。
 *
 * 〔落位口径〕挂在正文 / 标题片段上的 [DescribeFragment.notes]，主体念完后逐条以「注：…」
 * 紧随其后；夹批不插到正文中间，避免打断句读。空白片段与空白夹批跳过，不产出空朗读段。
 *
 * 〔断行口径〕前一片段以省略号（… / …… / ...）收尾、当前片段仍是正文或续行时，两句属同一
 * 跨行句，直接拼接不加停顿分隔；其余独立片段之间以分号停顿分隔。纯函数：同输入两次结果逐字段一致。
 */
object FragmentDescriber {

    /** 片段角色：标题 / 正文段 / 注音 / 夹批 / 续行。 */
    enum class FragmentKind { HEADING, PARAGRAPH, PHONETIC, NOTE, LINE }

    /**
     * 输入片段（不可变）。
     * @param kind 角色，决定朗读前缀与连读归属。
     * @param text 片段原文；纯空白片段跳过。
     * @param notes 挂在本片段后的夹批；仅正文 / 标题携带，落位主体之后逐条念出。
     */
    data class DescribeFragment(
        val kind: FragmentKind,
        val text: String,
        val notes: List<String> = emptyList(),
    )

    /** 合成后的朗读段（不可变）：[label] 为角色短名，[spoken] 为可直接念出的文本。 */
    data class DescribedSegment(
        val kind: FragmentKind,
        val label: String,
        val spoken: String,
    )

    /** 合成封闭结果：就绪 / 空输入两态互斥，禁 `null` 兜底。 */
    sealed class DescribeResult {

        /** 就绪：分段清单与合并后的整句朗读文本；[spoken] 为各段按口径拼接的结果。 */
        data class Ready(
            val segments: List<DescribedSegment>,
            val spoken: String,
        ) : DescribeResult()

        /** 空输入：全部片段与夹批均为空白；上层须先回传页面片段，本件不补默认朗读词。 */
        data class EmptyInput(val reason: String) : DescribeResult()
    }

    /** 夹批朗读前缀。 */
    private const val NOTE_PREFIX: String = "注："

    /** 注音朗读前缀。 */
    private const val PHONETIC_PREFIX: String = "注音："

    /** 标题朗读前缀。 */
    private const val HEADING_PREFIX: String = "标题："

    /** 独立片段之间的停顿分隔符。 */
    private const val PAUSE: String = "；"

    /**
     * 合成入口：对有序片段出朗读分段与整句文本。
     * @param fragments 片段序列；全部空白返回 [DescribeResult.EmptyInput]。
     */
    fun describe(fragments: List<DescribeFragment>): DescribeResult {
        val retained = fragments.filter {
            it.text.isNotBlank() || it.notes.any { note -> note.isNotBlank() }
        }
        if (retained.isEmpty()) {
            return DescribeResult.EmptyInput(
                reason = "片段序列为空或全空白：无可读内容，须上层回传页面片段",
            )
        }

        val segments = mutableListOf<DescribedSegment>()
        retained.forEach { fragment ->
            val body = fragment.text.trim()
            if (body.isNotEmpty()) {
                segments += segmentFor(fragment.kind, body)
            }
            fragment.notes.filter { it.isNotBlank() }.forEach { note ->
                segments += DescribedSegment(
                    kind = FragmentKind.NOTE,
                    label = "夹批",
                    spoken = NOTE_PREFIX + note.trim(),
                )
            }
        }

        val spoken = joinSegments(segments)
        return DescribeResult.Ready(segments = segments, spoken = spoken)
    }

    /** 角色前缀映射：标题 / 注音补前缀，正文与续行原样念出。 */
    private fun segmentFor(kind: FragmentKind, body: String): DescribedSegment = when (kind) {
        FragmentKind.HEADING -> DescribedSegment(kind, "标题", HEADING_PREFIX + body)
        FragmentKind.PARAGRAPH -> DescribedSegment(kind, "正文", body)
        FragmentKind.PHONETIC -> DescribedSegment(kind, "注音", PHONETIC_PREFIX + body)
        FragmentKind.NOTE -> DescribedSegment(kind, "夹批", NOTE_PREFIX + body)
        FragmentKind.LINE -> DescribedSegment(kind, "续行", body)
    }

    /**
     * 分段拼接：省略号断行连读——前段以省略号收尾且当前段为正文 / 续行时直接拼接；
     * 其余段间插停顿分隔。连读判定只看文本收尾与角色，不依赖坐标。
     */
    private fun joinSegments(segments: List<DescribedSegment>): String {
        val builder = StringBuilder()
        segments.forEachIndexed { index, segment ->
            if (index == 0) {
                builder.append(segment.spoken)
                return@forEachIndexed
            }
            val prev = segments[index - 1]
            val continuation = endsWithEllipsis(prev.spoken) &&
                (segment.kind == FragmentKind.PARAGRAPH || segment.kind == FragmentKind.LINE)
            if (!continuation) builder.append(PAUSE)
            builder.append(segment.spoken)
        }
        return builder.toString()
    }

    /** 是否以省略号收尾：兼容单字符 …、双字符 …… 与三点 ...。 */
    private fun endsWithEllipsis(text: String): Boolean =
        text.endsWith("…") || text.endsWith("...")
}
