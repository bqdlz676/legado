package io.legado.app.ui.book.read.ink

import io.legado.app.core.text.layout.compose.ComposeRequest
import io.legado.app.core.text.layout.compose.LayoutComposer
import io.legado.app.core.text.layout.compose.Orientation
import io.legado.app.core.text.layout.compose.PageSpec
import io.legado.app.core.text.layout.compose.RenderPlan
import io.legado.app.core.text.layout.compose.TextStyle
import io.legado.app.core.text.layout.justify.Justifier
import io.legado.app.constant.AppLog
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.book.read.vertical.CharCell
import io.legado.app.ui.book.read.vertical.Column
import io.legado.app.ui.book.read.vertical.VerticalPage
import io.legado.app.ui.book.read.vertical.VerticalTokens

/**
 * 竖排支线分派旁路件（X6 接线）。
 *
 * 〔职责边界〕
 * - 闸口只读阅读配置 [ReadBookConfig.verticalEnabled]；持久化不在本件，回写由控制器交配置层。
 * - 支线开启时把正文段落提交 core 排版引擎 [LayoutComposer] 的竖排取向分支
 *   （LINEBREAK → JUSTIFY → ORIENT([VerticalLayout]) → PAGINATOR），产出竖排版面计划。
 * - 前置条件不满足 / 引擎分层掉线 / 版面校验不过，一律回 [RenderOutcome.Unavailable] 并带回
 *   用户可读提示；由控制器回退既有渲染路径。本件不直接碰 View、不向外抛异常炸阅读页。
 *
 * 〔不在本件做〕HTML 富文本、图文绕排、脚注落版（见回执「未接通项」）。
 * X16：core 版面计划产出的全部页均适配成支线页序列，prev/next 走支线自有页序，不再借旧引擎分页。
 *
 * 〔方向口径〕竖排列自右向左：列 0 在最右，列号递增向左；列内字自上而下。
 * 横排为默认主路径，竖排只是可选支线；支线掉线安全回退，不留只能点开却不出竖排的空开关。
 */
object VerticalRenderBranch {

    /** 支线不可用回退原因（供留痕与回执回源，不向用户暴露内部栈）。 */
    enum class FallbackReason {
        /** 正文为空 / 纯空白。 */
        EMPTY_BODY,

        /** 视口宽 / 高未就绪（<=0）。 */
        INVALID_VIEWPORT,

        /** 引擎分层降级（`ComposeResult.degradedAt` 非空）。 */
        ENGINE_DEGRADED,

        /** 合成入口抛未预期异常。 */
        ENGINE_EXCEPTION,

        /** 版面计划没有任何行。 */
        EMPTY_PLAN,

        /** 版面覆盖区间与原文长度对不上。 */
        COVERAGE_MISMATCH,
    }

    /** 支线分派结果。 */
    sealed interface RenderOutcome {
        /** 支线可用：竖排版面计划已出，可适配上屏。 */
        data class Ready(val plan: RenderPlan) : RenderOutcome

        /** 支线不可用：回退既有路径；[hint] 为阅读设置面可读提示。 */
        data class Unavailable(val reason: FallbackReason, val hint: String) : RenderOutcome
    }

    /** 回退提示文案：竖排支线掉线时在阅读设置面展示。 */
    const val HINT_FALLBACK = "竖排暂不可用，已按横排显示"

    /** 支线闸口：读阅读配置持久化开关，默认 false（横排主路径）。 */
    fun isEnabled(): Boolean = ReadBookConfig.verticalEnabled

    /**
     * 尝试用 core 引擎竖排取向合成一段正文。
     *
     * @param body 章节正文纯文本流（不含 HTML 标签）。
     * @param widthPx 版心宽 px。
     * @param heightPx 版心高 px。
     * @param fontSizePx 正文字号 px（引擎格宽基准：1 格 = 1 字身）。
     * @param chapterIndex 章节序号（回传引擎分页层留痕）。
     * @return [RenderOutcome.Ready] 带版面计划；否则 [RenderOutcome.Unavailable] 带回原因与提示。
     */
    fun composeVertical(
        body: String,
        widthPx: Int,
        heightPx: Int,
        fontSizePx: Float,
        chapterIndex: Int?,
    ): RenderOutcome {
        if (body.isBlank()) return RenderOutcome.Unavailable(FallbackReason.EMPTY_BODY, HINT_FALLBACK)
        if (widthPx <= 0 || heightPx <= 0) {
            return RenderOutcome.Unavailable(FallbackReason.INVALID_VIEWPORT, HINT_FALLBACK)
        }

        val fontSize = fontSizePx.coerceAtLeast(1f).toDouble()
        val request = ComposeRequest(
            text = body,
            chapterIndex = chapterIndex,
            style = TextStyle(
                fontSize = fontSize,
                letterSpacing = 0.0,
                lineGap = 0.0,
                indentChars = 0,
                align = Justifier.AlignMode.LEFT,
                orientation = Orientation.VERTICAL,
            ),
            page = PageSpec(
                width = widthPx.coerceAtLeast(1).toDouble(),
                height = heightPx.coerceAtLeast(1).toDouble(),
            ),
        )

        val composeResult = runCatching { LayoutComposer.compose(request) }
        val result = composeResult.getOrNull() ?: run {
            // 引擎抛异常不再静默吞掉：留痕堆栈便于定位，回退横排路径的兜底不变。
            AppLog.put("竖排排版引擎合成异常，回退横排路径", composeResult.exceptionOrNull())
            return RenderOutcome.Unavailable(FallbackReason.ENGINE_EXCEPTION, HINT_FALLBACK)
        }

        if (result.degradedAt != null) {
            return RenderOutcome.Unavailable(FallbackReason.ENGINE_DEGRADED, HINT_FALLBACK)
        }

        val lines = result.plan.pages.flatMap { it.lines }
        if (lines.isEmpty()) return RenderOutcome.Unavailable(FallbackReason.EMPTY_PLAN, HINT_FALLBACK)

        // 覆盖校验：首字起点必须为 0，末字终点对齐原文长度；任一越界即判版面不可用。
        val firstStart = lines.first().start
        val lastEnd = lines.maxOf { it.end }
        if (firstStart != 0 || lastEnd != body.length) {
            return RenderOutcome.Unavailable(FallbackReason.COVERAGE_MISMATCH, HINT_FALLBACK)
        }

        return RenderOutcome.Ready(result.plan)
    }

    /**
     * 把 core 竖排版面计划全部页适配为既有竖排 View 消费的 [VerticalPage] 序列（X16）。
     *
     * 口径：core 竖排取向里一列即一条 `PlacedLine`；列 0 在最右，列号自右向左递增。
     * 列厚 = 1 em；列距 = 字号 × [VerticalTokens.COLUMN_GAP_RATIO]；列内字自上而下，
     * 字 y = 列顶 + 行号 × 字身。页序即 core 落版页序，支线 prev/next 在该序列内走，
     * 不再回查旧 app 引擎分页与字位表。
     *
     * @param plan core 合成版面计划。
     * @param widthPx 版心宽 px。
     * @param heightPx 版心高 px（预留：逐页取高）。
     * @param body 原文，用于进度归一与覆盖复核。
     * @param fontSizePx 正文字号 px。
     */
    fun toVerticalPages(
        plan: RenderPlan,
        widthPx: Int,
        heightPx: Int,
        body: String,
        fontSizePx: Float,
    ): List<VerticalPage> = plan.pages.mapIndexed { index, _ ->
        adaptPage(plan, widthPx, heightPx, body, fontSizePx, index)
    }

    /**
     * 把 core 竖排版面计划指定页适配为既有竖排 View 消费的 [VerticalPage]。
     *
     * @param pageIndex 待适配页序号（默认首页）；越界回落到首版。
     */
    fun toVerticalPage(
        plan: RenderPlan,
        widthPx: Int,
        heightPx: Int,
        body: String,
        fontSizePx: Float,
        pageIndex: Int = 0,
    ): VerticalPage = adaptPage(plan, widthPx, heightPx, body, fontSizePx, pageIndex)

    /** 单页适配：几何口径同 [toVerticalPage]；抽私供整页序列与单页两条路径复用。 */
    private fun adaptPage(
        plan: RenderPlan,
        widthPx: Int,
        heightPx: Int,
        body: String,
        fontSizePx: Float,
        pageIndex: Int,
    ): VerticalPage {
        val page = plan.pages.getOrNull(pageIndex) ?: plan.pages.first()
        val em = fontSizePx.coerceAtLeast(1f)
        val columnWidth = em
        val columnPitch = columnWidth + em * VerticalTokens.COLUMN_GAP_RATIO

        val columns = page.lines.mapIndexed { columnIndex, line ->
            val columnLeft = widthPx - columnIndex * columnPitch - columnWidth
            val columnTop = (line.y * em).toFloat()
            val cells = line.chars.mapIndexed { rowIndex, placed ->
                CharCell(
                    char = placed.char,
                    offset = line.start + rowIndex,
                    x = (columnLeft + (columnWidth - em) / 2f),
                    y = columnTop + rowIndex * em,
                    width = em,
                    height = em,
                )
            }
            Column(cells = cells, left = columnLeft, top = columnTop)
        }

        val lastEnd = page.lines.maxOf { it.end }
        val progress = if (body.isEmpty()) 0f else {
            (lastEnd.toFloat() / body.length).coerceIn(0f, 1f)
        }
        return VerticalPage(columns = columns, pageIndex = page.pageIndex, progress = progress)
    }
}
