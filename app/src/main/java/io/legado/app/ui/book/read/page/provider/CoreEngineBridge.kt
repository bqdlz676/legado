package io.legado.app.ui.book.read.page.provider

import android.text.TextPaint
import io.legado.app.core.text.layout.compose.ComposeLayer
import io.legado.app.core.text.layout.compose.ComposeRequest
import io.legado.app.core.text.layout.compose.LayoutComposer
import io.legado.app.core.text.layout.compose.Orientation
import io.legado.app.core.text.layout.compose.PageSpec
import io.legado.app.core.text.layout.compose.PlacedLine
import io.legado.app.core.text.layout.compose.TextStyle
import io.legado.app.core.text.layout.justify.Justifier

/**
 * 阅读页 ↔ `core.text.layout` 引擎适配层（横排主线）。
 *
 * 〔职责边界〕
 * - 本桥把一段横排正文送进引擎 [LayoutComposer] 拿回断行边界（半开区间 `[start, end)`），
 *   再用已持有 [TextPaint] 逐字实测宽，交引擎公共入口 [Justifier] 分配行内 x / 尾随间隙
 *   与两端对齐拉伸量，随 [CoreParagraphGeometry] 回注旧行循环；引擎不接管字形绘制。
 * - 引擎内部任一层掉线、抛异常、或产出版面不能覆盖原文时，本桥返回 null 并把原因记进
 *   [traces]；调用方随后回退旧布局（ZhLayout / StaticLayout），降级不允许静默发生，每条
 *   记录都能回源到调用点与掉线层。
 * - 竖排（[Orientation.VERTICAL]）在本接线上是可选支线，当前正文主线只接横排；中文定制
 *   断行 [ZhLayout]、段首标点悬挂、标题对齐、高亮行高度量等旧特性不在引擎覆盖范围内，
 *   前置裁决不通过即记痕跳过。
 */

/**
 * 一次引擎跳过 / 降级留痕。
 *
 * @property callSite 发起排版的旧路径方法名，如 `setTypeText`。
 * @property layer 引擎点名的掉线层；前置条件不满足、入口异常或版面校验失败时为 null。
 * @property reason 可读原因（异常消息 / 类名 / 校验失败摘要），不向用户暴露内部栈。
 * @property fallback 回退到的旧路径标识：`ZhLayout` / `StaticLayout` / `StaticLayout.Builder`。
 */
data class CoreEngineTrace(
    val callSite: String,
    val layer: ComposeLayer?,
    val reason: String,
    val fallback: String,
)

object CoreEngineBridge {

    /** 留痕环形上限：只保留最近若干条，避免长章节撑爆内存。 */
    private const val MAX_TRACES = 64

    private val traces = mutableListOf<CoreEngineTrace>()

    /** 最近一次接线以来的跳过 / 降级留痕（拷贝出的只读快照）。 */
    fun traces(): List<CoreEngineTrace> = synchronized(this) { traces.toList() }

    @Synchronized
    private fun record(callSite: String, layer: ComposeLayer?, reason: String, fallback: String) {
        if (traces.size >= MAX_TRACES) traces.removeAt(0)
        traces.add(CoreEngineTrace(callSite, layer, reason, fallback))
    }

    /**
     * 前置条件不满足：不发起引擎合成，记一条跳过留痕并返回 null。
     *
     * 为什么前置跳过也要留痕：旧路径保留为兜底，但「为什么没走新引擎」必须可回源，
     * 不能让阅读层看起来像新引擎在跑、实际全程旧路径而无记录。
     */
    fun skip(callSite: String, reason: String, fallback: String): CoreParagraphGeometry? {
        record(callSite, null, reason, fallback)
        return null
    }

    /**
     * 尝试用 core 引擎排一段横排正文，回传断行边界 + 每行实测几何。
     *
     * 口径：入参一律 px；引擎格宽以字号 px 为 1 格，故版心宽 / 字号同尺度换算。
     * 引擎掉线（[ComposeResult.degradedAt] 非空）、抛异常、版面覆盖校验不通过，或某行
     * 两端对齐余量超出候选位拉伸容量（[CoreLineGeom.overflow]）时，记痕并返回 null，由
     * 调用方回退旧布局。
     *
     * @param text 段落原文（含段首缩进全角空格；不含跨段 \n 之外的结构标签）。
     * @param paint 阅读页已持有正文 TextPaint；逐字实测宽取自它，不使用引擎字宽分档估算。
     * @param textSizePx 正文字号 px，作为引擎字身宽与拉伸基准。
     * @param availableWidthPx 版心可用宽 px。
     * @param pageHeightPx 版心高 px，供引擎分页层参考；本接线按段落取行序列，不接管旧分页。
     * @param indentChars 首行缩进字数；当前传 0，缩进几何仍由旧路径度量。
     * @param justify 是否两端对齐；映射到引擎 [Justifier.AlignMode.JUSTIFY]，否则 LEFT。
     * @param chapterIndex 章节序号，回传引擎分页层留痕。
     * @param reviewCharWidth 评论标记字符兜底宽，透传测量器与旧 `getTextWidthsCompat` 对齐。
     */
    fun tryComposeHorizontal(
        callSite: String,
        text: String,
        paint: TextPaint,
        textSizePx: Float,
        availableWidthPx: Int,
        pageHeightPx: Int,
        indentChars: Int,
        justify: Boolean,
        chapterIndex: Int?,
        reviewCharWidth: Float,
    ): CoreParagraphGeometry? {
        if (text.isEmpty()) {
            record(callSite, null, "empty text", "StaticLayout")
            return null
        }
        val fontSize = textSizePx.coerceAtLeast(1f).toDouble()
        val request = ComposeRequest(
            text = text,
            chapterIndex = chapterIndex,
            style = TextStyle(
                fontSize = fontSize,
                letterSpacing = 0.0,
                lineGap = 0.0,
                indentChars = indentChars.coerceAtLeast(0),
                align = if (justify) Justifier.AlignMode.JUSTIFY else Justifier.AlignMode.LEFT,
                orientation = Orientation.HORIZONTAL,
            ),
            page = PageSpec(
                width = availableWidthPx.coerceAtLeast(1).toDouble(),
                height = pageHeightPx.coerceAtLeast(1).toDouble(),
            ),
        )

        val result = try {
            LayoutComposer.compose(request)
        } catch (t: Throwable) {
            // 入口兜底：合成流水线内部已分层降级，这里再兜一次未预期异常，保证不外抛炸阅读页。
            record(callSite, null, t.message ?: t.javaClass.simpleName, "StaticLayout")
            return null
        }

        if (result.degradedAt != null) {
            record(
                callSite = callSite,
                layer = result.degradedAt,
                reason = result.degradeReason ?: "engine degraded",
                fallback = "StaticLayout",
            )
            return null
        }

        val lines = result.plan.pages.flatMap { it.lines }
        if (!isValidBreaks(lines, text)) {
            record(
                callSite = callSite,
                layer = null,
                reason = "plan coverage invalid: pages=${result.plan.pages.size}, lines=${lines.size}",
                fallback = "StaticLayout",
            )
            return null
        }

        val starts = IntArray(lines.size) { lines[it].start }
        val ends = IntArray(lines.size) { lines[it].end }
        // 首尾空白被断行内核跳过单元化时，把边界贴回原文首尾，保证下游 substring 不丢字。
        val leadingWhitespace = text.takeWhile { it == ' ' || it == '\t' || it == '\n' }.length
        val trailingWhitespace = text.substring(leadingWhitespace)
            .takeLastWhile { it == ' ' || it == '\t' || it == '\n' }.length
        if (starts.first() > leadingWhitespace) starts[0] = 0
        if (ends.last() < text.length - trailingWhitespace) ends[ends.lastIndex] = text.length

        // 逐行实测几何：字宽来自 paint 真实度量，拉伸候选位与余量分配交引擎 Justifier。
        val geomLines = ArrayList<CoreLineGeom>(lines.size)
        for ((index, line) in lines.withIndex()) {
            val lineText = text.substring(line.start, line.end)
            val geom = CoreLineMeasurer.measure(
                paint = paint,
                lineText = lineText,
                lineStart = line.start,
                availableWidth = availableWidthPx.toFloat(),
                justify = justify,
                paragraphStart = index == 0,
                paragraphEnd = index == lines.lastIndex,
                charWidth = paint.textSize,
                reviewCharWidth = reviewCharWidth,
            )
            if (geom == null) {
                record(
                    callSite = callSite,
                    layer = null,
                    reason = "line measure empty: start=${line.start}, end=${line.end}",
                    fallback = "StaticLayout",
                )
                return null
            }
            if (geom.overflow) {
                // 候选位单处拉伸超半字宽：引擎已放弃拉伸回退左对齐；整段回退旧路径，不拿估算余量冒充精排。
                record(
                    callSite = callSite,
                    layer = ComposeLayer.JUSTIFY,
                    reason = "justify overflow: slack exceeds stretch capacity, line=$index, natural=${geom.naturalWidth}",
                    fallback = "StaticLayout",
                )
                return null
            }
            geomLines.add(geom)
        }
        return CoreParagraphGeometry(starts, ends, geomLines)
    }

    /**
     * 版面覆盖校验：行序列非空、区间在原文界内、单调不回退、行文本与区间一致；
     * 允许首尾空白未被单元覆盖（由调用方贴边），行与行之间不允许压盖或掉字。
     */
    private fun isValidBreaks(lines: List<PlacedLine>, text: String): Boolean {
        if (lines.isEmpty()) return false
        var prevEnd = 0
        for (line in lines) {
            if (line.start < 0 || line.end <= line.start || line.end > text.length) return false
            if (line.start < prevEnd) return false
            if (text.substring(line.start, line.end) != line.text) return false
            prevEnd = line.end
        }
        return true
    }
}
