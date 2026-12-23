package io.legado.app.core.quote

import io.legado.app.core.quote.QuoteWindowResult.FullText
import io.legado.app.core.quote.QuoteWindowResult.Rejected
import io.legado.app.core.quote.QuoteWindowResult.TooLong
import io.legado.app.core.quote.QuoteWindowResult.Window
import io.legado.app.core.quote.WindowReason.EMPTY_INTERVAL
import io.legado.app.core.quote.WindowReason.INVALID_CAP
import io.legado.app.core.quote.WindowReason.INVERTED_BOUNDS
import io.legado.app.core.quote.WindowReason.OUT_OF_RANGE

/**
 * 引文窗口截取纯函数内核：给定正文与命中区间，把命中位置居中展开到窗口上限，优先落在
 * 句读 / 段末边界，切进词中时向内回退到最近空白或标点并记录回退量。
 *
 * 为什么存在：阅读层命中某段文字后，分享 / 批注卡片需要带出周边上下文，而不是只贴命中
 * 两三个字；本件在长正文里裁出一段以命中为中心、带前后省略号标注的上下文窗口。首尾触
 * 全文边界时不加省略号；中间截断时按侧补省略号；起止倒挂、空区间、上限非法、越界、超长
 * 一律走 [QuoteWindowResult] 封闭分支。本件不读平台类型、不起线程、不写文件系统，纯 JVM
 * 可被单测，接线层只负责把窗口文本贴到卡片 / 批注上。
 *
 * 〔口径冻结〕
 * - 偏移为字符偏移（0 起始，半开 [start, end)），与正文字符序列对齐，不按字节。
 * - 居中：命中区间两侧均分窗口余量；一侧触全文边界后，余量让给另一侧；命中区间本身完整
 *   保留在窗口内，窗口起点 ≤ 命中起点、窗口终点 ≥ 命中终点。
 * - 边界优先：优先在句读符（`。！？；，、`）或段末（`\n` / `\r`）处截断避免切词；句读 /
 *   段末不可得时退到最近空白（空格 / 制表 / 全角空格）；两侧都无边界的长串按窗口上限强切。
 * - 回退量：左右两侧向内退到可切边界所让出的码元数之和，恒 ≥ 0；强切侧回退量记 0。
 * - 省略号：窗口起点 > 0 记前置省略，窗口终点 < 正文长度记后置省略；触全文边界的一侧不加。
 * - 校验顺序固定为：窗口上限 → 几何非法 → 空区间 → 越界 → 超长守卫；首个失败即返回，
 *   保证同输入两次截取走同一分支、结果确定。
 */
object QuoteWindowCutter {

    /**
     * 默认窗口上限（码元数）：居中上下文窗口的目标长度。
     *
     * 取值依据：沿用 core/annotate/AnnotationExport.kt:27 既有摘录长度上限先例 120 字，
     * 跨件口径不打架；规格 docs/落文-规格切片/切片-25-卡片设计规格.md 只给定稿字号，未单列
     * 上下文窗口字数上限，故不另立数字。
     */
    const val DEFAULT_WINDOW_CHARS: Int = 120

    /**
     * 硬守卫上限（码元数）：窗口上限超过该值整段拒绝；命中区间超过该值落 [TooLong]，
     * 不做前缀裁剪。
     *
     * 兜底取值：对齐 core/anomaly/AnomalyLexicon.kt:166 `MAX_INPUT_CHARS = 2000` 的
     * 畸形大输入守卫先例；规格未给引文窗口硬顶，取此值避免超大文本把纯 JVM 计算量顶爆。
     */
    const val HARD_MAX_WINDOW_CHARS: Int = 2000

    /** 句读符与段末边界：优先在这些字符之后落刀，避免把一句切成两半。 */
    private val SENTENCE_BREAK = setOf('。', '！', '？', '；', '，', '、', '\n', '\r')

    /** 词内空白边界：句读 / 段末不可得时，退到最近空白处落刀。 */
    private val WORD_BREAK = setOf(' ', '\t', '\u3000', '\n', '\r')

    /** 全部可切边界：句读 / 段末优先，空白次之；实际取命中区间内侧最近的一处。 */
    private val ANY_BREAK = SENTENCE_BREAK + WORD_BREAK

    /**
     * 截取入口：校验上限与命中区间 → 全文可容判定 → 居中展开 → 边界回退 → 封装窗口模型。
     *
     * @param text 章节正文全文；命中偏移相对它计算
     * @param hitStart 命中区间起点字符偏移（含）
     * @param hitEnd 命中区间终点字符偏移（不含）
     * @param maxChars 窗口上限码元数；默认 [DEFAULT_WINDOW_CHARS]，调用方一般无需覆写
     */
    fun cut(
        text: String,
        hitStart: Int,
        hitEnd: Int,
        maxChars: Int = DEFAULT_WINDOW_CHARS,
    ): QuoteWindowResult {
        if (maxChars <= 0 || maxChars > HARD_MAX_WINDOW_CHARS) {
            return Rejected(
                INVALID_CAP,
                "窗口上限非法：maxChars=$maxChars（须 0 < 上限 ≤ $HARD_MAX_WINDOW_CHARS）",
            )
        }
        if (hitStart < 0 || hitEnd < 0 || hitEnd < hitStart) {
            return Rejected(
                INVERTED_BOUNDS,
                "命中边界倒挂或为负：hitStart=$hitStart，hitEnd=$hitEnd（须 0 ≤ start ≤ end）",
            )
        }
        if (hitStart == hitEnd) {
            return Rejected(
                EMPTY_INTERVAL,
                "命中区间为空：hitStart=hitEnd=$hitStart，无命中片段可居中",
            )
        }
        if (hitStart > text.length || hitEnd > text.length) {
            return Rejected(
                OUT_OF_RANGE,
                "命中区间越界：hitStart=$hitStart，hitEnd=$hitEnd，正文长度=${text.length}",
            )
        }

        val hitLen = hitEnd - hitStart
        if (hitLen > HARD_MAX_WINDOW_CHARS) {
            return TooLong(
                requested = hitLen,
                limit = HARD_MAX_WINDOW_CHARS,
                reason = "命中区间 ${hitLen} 码元超过硬守卫上限 $HARD_MAX_WINDOW_CHARS，整段拒绝不裁剪",
            )
        }

        if (text.length <= maxChars) {
            return FullText(
                QuoteWindowModel(
                    start = 0,
                    end = text.length,
                    leadingEllipsis = false,
                    trailingEllipsis = false,
                    fallbackChars = 0,
                ),
            )
        }

        val windowLen = maxChars.coerceAtMost(text.length)
        val slack = (windowLen - hitLen).coerceAtLeast(0)
        val leftBudget = slack / 2
        val rightBudget = slack - leftBudget

        var start = hitStart - leftBudget
        var end = hitEnd + rightBudget
        if (start < 0) {
            end += -start
            start = 0
        }
        if (end > text.length) {
            start -= end - text.length
            end = text.length
        }
        start = start.coerceAtLeast(0)
        end = end.coerceAtMost(text.length)

        val leftFallback = retreatLeft(text, start, hitStart)
        start += leftFallback
        val rightFallback = retreatRight(text, end, hitEnd)
        end -= rightFallback

        val model = QuoteWindowModel(
            start = start,
            end = end,
            leadingEllipsis = start > 0,
            trailingEllipsis = end < text.length,
            fallbackChars = leftFallback + rightFallback,
        )
        return Window(model)
    }

    /**
     * 左边界向内回退：从粗略起点向命中起点扫描，落在最近可切边界之后；返回向右让出的
     * 码元数。起点已贴命中起点、或区间内无边界时返回 0（强切）。
     */
    private fun retreatLeft(text: String, start: Int, hitStart: Int): Int {
        if (start >= hitStart) return 0
        var i = start
        while (i < hitStart) {
            // 起点已贴正文首字（i == 0）：左侧无字符可作边界，按强切回退 0，不取下标 -1。
            if (i == 0) return 0
            if (text[i - 1] in ANY_BREAK) return i - start
            i += 1
        }
        return 0
    }

    /**
     * 右边界向内回退：从粗略终点向命中终点回扫，落在最近可切边界之前；返回向左让出的
     * 码元数。终点已贴命中终点、或区间内无边界时返回 0（强切）。
     */
    private fun retreatRight(text: String, end: Int, hitEnd: Int): Int {
        if (end <= hitEnd) return 0
        var j = end
        while (j > hitEnd) {
            if (text[j - 1] in ANY_BREAK) return end - j
            j -= 1
        }
        return 0
    }
}
