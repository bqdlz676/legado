package io.legado.app.core.quote

import io.legado.app.core.quote.ClipRejectReason.EMPTY_CLIP
import io.legado.app.core.quote.ClipRejectReason.EMPTY_SOURCE
import io.legado.app.core.quote.ClipRejectReason.INVERTED_BOUNDS
import io.legado.app.core.quote.ClipRejectReason.OUT_OF_RANGE
import io.legado.app.core.quote.ClipRejectReason.SPAN_TOO_LONG
import io.legado.app.core.quote.QuoteClipResult.AlreadyAtBoundary
import io.legado.app.core.quote.QuoteClipResult.Completed
import io.legado.app.core.quote.QuoteClipResult.Rejected

/**
 * 引文片段边界补全纯函数内核：给定正文与片段区间，起点 / 终点落在词中时向外扩到最近空白或
 * 标点边界，两端已落边界则不改，扩不动的一侧保持原样并回报；越界 / 倒置 / 空原文 / 跨度
 * 超上限一律走 [QuoteClipResult] 封闭分支。
 *
 * 为什么存在：摘录与命中展示常从词中间取段，切断一个词既不美观也不利回源；本件把片段收拢到
 * 完整词上，并按侧保留省略号标注口径。不读平台类型、不起线程、不写文件系统，纯 JVM 可被
 * 单测，接线层只消费补全后模型贴到卡片 / 批注上。
 *
 * 〔口径冻结〕
 * - 偏移为字符偏移（0 起始，半开 [start, end)），与正文字符序列对齐，不按字节。
 * - 向前扩：起点前一字符是词内字则向左扫，落在最近空白 / 标点之后（分隔符不纳入片段）；起点
 *   已贴 0 或前一字符已是边界，不向前扩。前缀扫不到任何边界时，保持原起点、记 `leftBlocked`。
 * - 向后扩：终点后一字符是词内字则向右扫，落在最近空白 / 标点之前；终点已贴正文末或后一字符
 *   已是边界，不向后扩。后缀扫不到任何边界时，保持原终点、记 `rightBlocked`。
 * - 省略号：补全后起点 > 0 记前置省略，终点 < 正文长度记后置省略；触全文边界的一侧不加。
 * - 校验顺序固定：原文空 → 起止倒置 → 空片段 → 越界 → 跨度守卫；首个失败即返回，保证同输入
 *   两次补全走同一分支、结果确定，不依赖哈希序或集合遍历序。
 */
object QuoteClipCompleter {

    /**
     * 补全跨度上限（码元数）：扩到边界后的片段长度超过该值整段拒绝，不做前缀裁剪。
     *
     * 取值依据（W21）：规格 `docs/落文-规格切片/切片-25-卡片设计规格.md:48`（§十 分享卡片）
     * 只给定稿字号与版式，未单列引文片段字数上限；`docs/落文-原文/落文-原文-04-八项新功能
     * .md:206-207` 的 `range: [0,120] / [120,280]` 是注释数据区间样例，非片段补全跨度
     * 上限。故兜底沿用既有先例 `core/annotate/AnnotationExport.kt:27`
     * `MAX_EXCERPT_CHARS = 120` 的摘录长度口径，跨件不打架。
     */
    const val DEFAULT_MAX_SPAN_CHARS: Int = 120

    /** 词内空白边界：落在这些字符之后 / 之前视为词界，分隔符本身不纳入片段。 */
    private val WORD_BREAK = setOf(' ', '\t', '\u3000', '\n', '\r')

    /** 句读 / 标点边界：无空白中文串按这些字符落刀。 */
    private val PUNCT_BREAK = setOf(
        '。', '！', '？', '；', '，', '、', '：', '「', '」', '『', '』',
        '“', '”', '‘', '’', '（', '）', '《', '》', '〈', '〉', '—', '…', '·',
        ',', '.', ';', ':', '!', '?', '(', ')', '[', ']', '{', '}',
    )

    /** 全部词界字符：空白与标点合集，集中一处定义。 */
    private val ANY_BREAK = WORD_BREAK + PUNCT_BREAK

    /**
     * 补全入口：校验原文与边界 → 左侧扩边界 → 右侧扩边界 → 跨度守卫 → 归类封装模型。
     *
     * @param text 章节正文全文；片段偏移相对它计算
     * @param start 片段起点字符偏移（含）
     * @param end 片段终点字符偏移（不含）
     * @param maxSpanChars 补全后片段跨度上限码元数；默认 [DEFAULT_MAX_SPAN_CHARS]
     */
    fun complete(
        text: String,
        start: Int,
        end: Int,
        maxSpanChars: Int = DEFAULT_MAX_SPAN_CHARS,
    ): QuoteClipResult {
        if (text.isEmpty()) {
            return Rejected(EMPTY_SOURCE, "原文为空：无片段可补全")
        }
        if (start < 0 || end < 0 || end < start) {
            return Rejected(
                INVERTED_BOUNDS,
                "起止倒置或为负：start=$start，end=$end（须 0 ≤ start ≤ end）",
            )
        }
        if (start == end) {
            return Rejected(EMPTY_CLIP, "空片段：start=end=$start，无词可扩")
        }
        if (start > text.length || end > text.length) {
            return Rejected(
                OUT_OF_RANGE,
                "片段越界：start=$start，end=$end，正文长度=${text.length}",
            )
        }

        val left = extendLeft(text, start)
        val right = extendRight(text, end, text.length)

        val span = right.end - left.start
        if (span > maxSpanChars) {
            return Rejected(
                SPAN_TOO_LONG,
                "补全跨度 $span 码元超过上限 $maxSpanChars，整段拒绝不裁剪",
                requestedSpan = span,
                limit = maxSpanChars,
            )
        }

        val model = QuoteClipModel(
            originalStart = start,
            originalEnd = end,
            start = left.start,
            end = right.end,
            leadingEllipsis = left.start > 0,
            trailingEllipsis = right.end < text.length,
            leftExtended = left.extended,
            rightExtended = right.extended,
            leftBlocked = left.blocked,
            rightBlocked = right.blocked,
        )
        return if (model.leftAtBoundary && model.rightAtBoundary) {
            AlreadyAtBoundary(model)
        } else {
            Completed(model)
        }
    }

    /** 请求事件入口：把 [ClipRequest] 拆给主入口，复用同一校验与补全口径。 */
    fun complete(request: ClipRequest): QuoteClipResult =
        complete(request.text, request.start, request.end, request.maxSpanChars)

    /** 左侧补全结果：新起点 + 是否扩过 + 是否卡住。 */
    private data class LeftOutcome(val start: Int, val extended: Boolean, val blocked: Boolean)

    /** 右侧补全结果：新终点 + 是否扩过 + 是否卡住。 */
    private data class RightOutcome(val end: Int, val extended: Boolean, val blocked: Boolean)

    /**
     * 向前扩：起点已贴 0 或前一字符已是边界则不动；否则向左扫到最近边界之后；扫不到边界则
     * 保持原起点并记 blocked（扩不动显式回报）。
     */
    private fun extendLeft(text: String, start: Int): LeftOutcome {
        if (start == 0) return LeftOutcome(start, extended = false, blocked = false)
        if (text[start - 1] in ANY_BREAK) {
            return LeftOutcome(start, extended = false, blocked = false)
        }
        var i = start - 2
        while (i >= 0) {
            if (text[i] in ANY_BREAK) {
                return LeftOutcome(i + 1, extended = true, blocked = false)
            }
            i -= 1
        }
        return LeftOutcome(start, extended = false, blocked = true)
    }

    /**
     * 向后扩：终点已贴正文末或后一字符已是边界则不动；否则向右扫到最近边界之前；扫不到边界
     * 则保持原终点并记 blocked。
     */
    private fun extendRight(text: String, end: Int, length: Int): RightOutcome {
        if (end == length) return RightOutcome(end, extended = false, blocked = false)
        if (text[end] in ANY_BREAK) {
            return RightOutcome(end, extended = false, blocked = false)
        }
        var j = end + 1
        while (j < length) {
            if (text[j] in ANY_BREAK) {
                return RightOutcome(j, extended = true, blocked = false)
            }
            j += 1
        }
        return RightOutcome(end, extended = false, blocked = true)
    }
}
