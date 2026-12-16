package io.legado.app.core.text.layout.compose

import io.legado.app.core.text.layout.linebreak.BrokenLine
import io.legado.app.core.text.layout.linebreak.GlyphMetrics
import io.legado.app.core.text.layout.linebreak.LineBreaker

/**
 * 降级兜底：流水线任一层抛异常时，只出「断行 + 左对齐 + 单页」的可用版面。
 *
 * 为什么保底单页而不是空白：阅读页不允许整篇空白；即便断行内核也掉线，退到按
 * 换行符切段、逐字成行，原文一字不丢。绕排与脚注在兜底版面一律不带——它们是
 * 增强层，掉线不影响正文可读。
 *
 * 兜底口径与正常流水线的差异：不做两端对齐、不做横竖取向分支、不分页、不留占位
 * 与脚注；所有行压进一页，y 自上而下累加。后续可由上层重新发起一次正常 compose。
 */
object ComposeFallback {

    /**
     * 兜底合成。
     *
     * @param request 原始请求，样式只取字号 / 字距 / 行距，其余模式忽略。
     * @param faultLayer 掉线层，点名进结果与统计。
     * @param reason 异常消息或异常类名，留痕供排查；不向用户暴露内部栈。
     */
    fun compose(request: ComposeRequest, faultLayer: ComposeLayer, reason: String): ComposeResult {
        val plan = buildPlan(request)
        val stats = ComposeStats.of(plan.pages, faultLayer)
        return ComposeResult(
            plan = plan,
            stats = stats,
            degradedAt = faultLayer,
            degradeReason = reason,
        )
    }

    /** 装配兜底单页版面；空文本直出零页，不造占位页。 */
    private fun buildPlan(request: ComposeRequest): RenderPlan {
        if (request.text.isEmpty()) return RenderPlan(emptyList())

        val lines = breakSafely(request)
        val fontSize = request.style.fontSize.coerceAtLeast(1.0)
        val lineGap = request.style.lineGap.coerceAtLeast(0.0)
        val lineHeight = fontSize

        val placed = ArrayList<PlacedLine>(lines.size)
        var y = 0.0
        var cursor = 0
        for (line in lines) {
            val chars = placeLeft(line.text, fontSize, request.style.letterSpacing)
            placed += PlacedLine(
                text = line.text,
                start = line.start,
                end = line.end,
                y = y,
                height = lineHeight,
                chars = chars,
                stretched = false,
            )
            y += lineHeight + lineGap
            cursor = line.end
        }

        val anchor = if (placed.isEmpty()) IntRange.EMPTY else placed.first().start..placed.last().end
        val page = PagePlan(
            pageIndex = 0,
            lines = placed.toList(),
            floats = emptyList(),
            footnotes = emptyList(),
            anchorRange = anchor,
        )
        return RenderPlan(listOf(page))
    }

    /** 断行优先复用断行内核；内核再抛异常时退到换行符切段，保证不空。 */
    private fun breakSafely(request: ComposeRequest): List<BrokenLine> {
        return try {
            val metrics = GlyphMetrics(
                fullWidth = request.style.fontSize,
                halfWidth = request.style.fontSize / 2.0,
                compressWidth = request.style.fontSize / 4.0,
            )
            LineBreaker.breakLines(
                text = request.text,
                maxWidth = request.page.width.coerceAtLeast(1.0),
                metrics = metrics,
            ).lines
        } catch (_: Throwable) {
            var index = 0
            request.text.split('\n').map { segment ->
                val start = index
                val end = start + segment.length
                index = end + 1
                BrokenLine(
                    text = segment,
                    start = start,
                    end = end,
                    kind = io.legado.app.core.text.layout.linebreak.BreakCandidate.Soft(end),
                    hung = false,
                    width = segment.length * request.style.fontSize,
                )
            }
        }
    }

    /** 左对齐逐字落位：x 从 0 起排，字身宽 = 字号，字距追加在字间。 */
    private fun placeLeft(text: String, fontSize: Double, letterSpacing: Double): List<CharPlacement> {
        if (text.isEmpty()) return emptyList()
        val out = ArrayList<CharPlacement>(text.length)
        var x = 0.0
        for (c in text) {
            out += CharPlacement(char = c, x = x, width = fontSize)
            x += fontSize + letterSpacing.coerceAtLeast(0.0)
        }
        return out
    }
}
