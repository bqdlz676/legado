package io.legado.app.ui.book.read.page.provider

import android.text.TextPaint
import io.legado.app.core.text.layout.compose.ComposeRequest
import io.legado.app.core.text.layout.compose.LayoutComposer
import io.legado.app.core.text.layout.compose.Orientation
import io.legado.app.core.text.layout.compose.PagePlan
import io.legado.app.core.text.layout.compose.PageSpec
import io.legado.app.core.text.layout.compose.TextStyle
import io.legado.app.core.text.layout.footnote.NoteRef
import io.legado.app.core.text.layout.justify.Justifier

/**
 * 整章一次性版面计划桥（app 翻页页表的主依据）。
 *
 * 〔主备口径，不许双轨打架〕
 * - 主：整章文本一次进 [LayoutComposer]，拿回 [RenderPlan][io.legado.app.core.text.layout.compose.RenderPlan]
 *   的整章页划分；app 页表只认本桥快照的计划页界（页序号 / 锚点区间 / 行区间 / 本页脚注）。
 * - 备：整章计划掉线（引擎降级、空计划、覆盖校验不闭合、合成抛异常）返回 null，调用方回落
 *   引擎逐行分页器（[EnginePageBreaker]），再回落旧高度阈值；掉线经 [CoreEngineBridge] 留痕，
 *   不静默降级。逐段断行几何只用于行内落点，不另出第二套页界。
 *
 * 〔边界〕本桥只消费 core 公共入口，不改内核内部实现；不碰测试断言。
 */
object ChapterPlanBridge {

    /** 一页计划快照：app 页表直接按此落页。 */
    data class PlanPage(
        val pageIndex: Int,
        val anchorStart: Int,
        val anchorEnd: Int,
        val lineRanges: List<IntRange>,
        val notes: List<NoteRef>,
    )

    /** 整章计划快照；[chapterText] 与行区间下标同一基准。 */
    data class ChapterPlan(
        val pages: List<PlanPage>,
        val chapterText: String,
    )

    /**
     * 整章一次性合成并校验页划分。
     *
     * 校验口径：计划非空；每页行非空、锚点区间非空；页序 0 起连续；行区间在原文界内、单调
     * 不回退、页间首尾相接；首页首行起于文首、末页末行止于文尾（首尾空白贴边）。任一不闭合
     * 或合成抛异常 → 记痕返回 null，交调用方回落兜底。
     */
    fun plan(
        chapterText: String,
        paint: TextPaint,
        textSizePx: Float,
        availableWidthPx: Int,
        pageHeightPx: Int,
        indentChars: Int,
        alignMode: Justifier.AlignMode,
        notes: List<NoteRef>,
        lineGapPx: Float,
        chapterIndex: Int?,
    ): ChapterPlan? {
        if (chapterText.isEmpty()) {
            CoreEngineBridge.recordPaginate("ChapterPlanBridge", "empty chapter text", "AppPagination")
            return null
        }
        val fontSize = textSizePx.coerceAtLeast(1f).toDouble()
        val request = ComposeRequest(
            text = chapterText,
            chapterIndex = chapterIndex,
            style = TextStyle(
                fontSize = fontSize,
                letterSpacing = 0.0,
                // 行距 extra 折成格：引擎分页 / 行盒按行距预留，app 绘制仍按像素行高。
                lineGap = (lineGapPx / fontSize).coerceAtLeast(0.0),
                indentChars = indentChars.coerceAtLeast(0),
                align = alignMode,
                orientation = Orientation.HORIZONTAL,
            ),
            page = PageSpec(
                width = availableWidthPx.coerceAtLeast(1).toDouble(),
                height = pageHeightPx.coerceAtLeast(1).toDouble(),
            ),
            notes = notes,
        )
        val result = try {
            LayoutComposer.compose(request)
        } catch (t: Throwable) {
            CoreEngineBridge.recordPaginate(
                "ChapterPlanBridge",
                t.message ?: t.javaClass.simpleName,
                "AppPagination",
            )
            return null
        }
        if (result.degradedAt != null) {
            CoreEngineBridge.recordPaginate(
                "ChapterPlanBridge",
                result.degradeReason ?: "engine degraded at ${result.degradedAt}",
                "AppPagination",
            )
            return null
        }
        val pages = result.plan.pages
        if (!isValid(pages, chapterText)) {
            CoreEngineBridge.recordPaginate(
                "ChapterPlanBridge",
                "chapter plan coverage invalid: pages=${pages.size}",
                "AppPagination",
            )
            return null
        }
        val snapshots = pages.map { page ->
            PlanPage(
                pageIndex = page.pageIndex,
                anchorStart = page.anchorRange.first,
                anchorEnd = page.anchorRange.last,
                lineRanges = page.lines.map { it.start..it.end },
                notes = page.footnotes.map { it.ref },
            )
        }
        return ChapterPlan(snapshots, chapterText)
    }

    /** 字符下标落在哪一计划页；越界 / 计划为空返回 null。 */
    fun pageIndexForChar(plan: ChapterPlan, charPos: Int): Int? {
        plan.pages.firstOrNull { charPos in it.anchorStart..it.anchorEnd }?.let { return it.pageIndex }
        // 越界夹取：落在末页之后归末页，落在首页之前归首页，不让位置丢页。
        return when {
            plan.pages.isEmpty() -> null
            charPos > plan.pages.last().anchorEnd -> plan.pages.last().pageIndex
            charPos < plan.pages.first().anchorStart -> plan.pages.first().pageIndex
            else -> null
        }
    }

    /** 版面覆盖校验：行序列非空、区间在原文界内、单调不回退、行文本与区间一致、页序连续。 */
    private fun isValid(pages: List<PagePlan>, text: String): Boolean {
        if (pages.isEmpty()) return false
        if (pages.first().pageIndex != 0) return false
        var prevEnd = 0
        pages.forEachIndexed { index, page ->
            if (page.lines.isEmpty()) return false
            if (page.anchorRange.isEmpty()) return false
            if (index > 0 && page.pageIndex != pages[index - 1].pageIndex + 1) return false
            page.lines.forEach { line ->
                if (line.start < 0 || line.end <= line.start || line.end > text.length) return false
                if (line.start < prevEnd) return false
                if (text.substring(line.start, line.end) != line.text) return false
                prevEnd = line.end
            }
        }
        val leading = text.takeWhile { it == ' ' || it == '\t' || it == '\n' }.length
        val trailing = text.substring(leading)
            .takeLastWhile { it == ' ' || it == '\t' || it == '\n' }.length
        if (pages.first().lines.first().start > leading) return false
        if (pages.last().lines.last().end < text.length - trailing) return false
        return true
    }
}
