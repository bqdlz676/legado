package io.legado.app.core.compute

import io.legado.app.core.host.hmark.HmarkHost
import io.legado.app.core.host.hmark.MarkInput
import io.legado.app.core.host.hmark.MarkResult
import io.legado.app.core.host.hpreset.HpresetHost
import io.legado.app.core.host.hpreset.PresetInput
import io.legado.app.core.host.hpreset.PresetResult
import io.legado.app.core.host.htheme.HthemeHost
import io.legado.app.core.host.htheme.ThemeInput
import io.legado.app.core.host.htheme.ThemeResult

/**
 * 横排分页编排层（纯 JVM 内核，零 Android 依赖）。
 *
 * 为什么存在：[HorizontalLayoutPolicy] 只给横 / 竖 / 混合 / 待定的方向决策，三个宿主
 * （hpreset 容量、htheme 主题、hmark 高亮几何）各自出参数快照，此前没有一层把「方向决策
 * → 版面容量 → 页表 → 主题 / 高亮快照」串成可分页的结果。本件就是这条编排闭环：
 * 上游把章标题、段落原文与版面 / 主题标量传入，本件先判方向，横排才按容量切出页表，
 * 非横排与空章各自落显式分支，禁默认竖排兜底、禁静默出空白页。
 *
 * 边界口径：
 * - 非横排（竖排 / 按段混合 / 待定）走 [PlanResult.NonHorizontal]，交回既有竖排或待定分支；
 * - 无有效正文段落走 [PlanResult.EmptyChapter]，不生成页表；
 * - 预设 / 主题 / 高亮宿主的 Empty / Failed 仍把原始快照带回，供壳层引导处置，本件不抛异常；
 * - 容量折算为 0 时按最小容量 1 兜底切页，避免除零与空转，缩字号标记由预设快照承载。
 *
 * 〔与 [HorizontalPaginationBudget] 的分工边界〕本件是产品入口，只吃 app 侧轻量入参
 * （标题 + 段落字符串 + 预设 / 主题 / 高亮快照），出 PlanPage 页表，由 ReadView 回绑渲染；
 * Budget 是预算演算器，吃完整版心规格与图文块序列，出插图绕排 / 挤压 / 不可解的细粒度决策。
 * 本件不处理插图绕排、不做挤压降级；两者类型互不复用，单向依赖为零，改一处不会牵连另一处。
 * 若产品需要图文混排分页，改法是让本件委托 Budget，而不是在 Budget 里再长一条 app 入参分支。
 */
object HorizontalPaginationPlan {

    /** 句读标点集：用于标点密度统计；与策略层「，。！？、；：」口径一致并补西文句读。 */
    private val PUNCTUATION_CHARS = charArrayOf('，', '。', '！', '？', '、', '；', '：', '!', '?', ';', ':', ',', '.')

    /**
     * 分页请求（不可变；时间一律走 [nowMs] 入参，本件不取系统时钟）。
     *
     * @property title 章标题；用于标题形态判定。
     * @property paragraphs 章内段落原文；空列表 / 全空白落空章态。
     * @property fontSizePx 字号 px；传入 hpreset 折算每行字数。
     * @property lineRatioPerMille 行距倍率千分比，1000 为单倍行距。
     * @property segmentGapPx 段距 px；传入 hpreset 记账。
     * @property pageWidthPx 版心宽 px；容量与主题纸面共用。
     * @property paperHeightPx 纸面高 px；传入 htheme。
     * @property themeIndex 主题序号 0..3（宣纸 / 绢帛 / 靛青 / 墨夜）；越界由 htheme 落 Failed。
     * @property markType 高亮类型 0..4；越界由 hmark 落 Failed。
     * @property glyphHeightPx 字高 px；hmark 几何折算用。
     * @property strokeWidthPx 笔画宽 px；hmark 几何折算用。
     * @property nowMs 调用方传入毫秒时间戳，便于离线复算。
     */
    data class PlanInput(
        val title: String,
        val paragraphs: List<String>,
        val fontSizePx: Int,
        val lineRatioPerMille: Int,
        val segmentGapPx: Int,
        val pageWidthPx: Int,
        val paperHeightPx: Int,
        val themeIndex: Int,
        val markType: Int,
        val glyphHeightPx: Int,
        val strokeWidthPx: Int,
        val nowMs: Long,
    )

    /**
     * 一页：平铺字符流上的半开区间 [startOffset, endOffset) 与本页行数。
     *
     * @property index 页序号，从 0 起。
     * @property startOffset 本页首字在平铺流中的下标（含）。
     * @property endOffset 本页末字在平铺流中的下标（不含）。
     * @property lineCount 本页行数；末页可为不足 [linesPerPage] 的残页。
     */
    data class PlanPage(
        val index: Int,
        val startOffset: Int,
        val endOffset: Int,
        val lineCount: Int,
    )

    /** 分页结果四态，禁 null。 */
    sealed class PlanResult {

        /** 横排可分页：页表 + 策略理由 + 三宿主原始快照（Ready / Degraded / Empty / Failed 原样带回）。 */
        data class Horizontal(
            val pages: List<PlanPage>,
            val decisionReason: String,
            val preset: PresetResult,
            val theme: ThemeResult,
            val mark: MarkResult,
        ) : PlanResult()

        /** 非横排：方向决策原样带回，交回既有竖排 / 混合 / 待定分支，本件不出横排页表。 */
        data class NonHorizontal(val decision: LayoutDecision) : PlanResult()

        /** 空章：无有效正文段落，给出非空理由，禁空白页兜底。 */
        data class EmptyChapter(val reason: String) : PlanResult()
    }

    /**
     * 编排入口：先判空章，再交策略判方向，横排才调三宿主并切页表。
     */
    fun plan(input: PlanInput): PlanResult {
        val body = input.paragraphs.filter { it.isNotBlank() }
        if (body.isEmpty()) {
            return PlanResult.EmptyChapter("章节无有效正文段落，横排不生成页表")
        }

        val profile = profileFrom(input.title, input.paragraphs)
        val decision = HorizontalLayoutPolicy.decide(profile)
        if (decision !is LayoutDecision.Horizontal) {
            return PlanResult.NonHorizontal(decision)
        }

        val preset = HpresetHost().evaluate(
            PresetInput(
                fontSizePx = input.fontSizePx,
                lineRatioPerMille = input.lineRatioPerMille,
                segmentGapPx = input.segmentGapPx,
                pageWidthPx = input.pageWidthPx,
                nowMs = input.nowMs,
            ),
        )
        val theme = HthemeHost().evaluate(
            ThemeInput(
                themeIndex = input.themeIndex,
                paperWidthPx = input.pageWidthPx,
                paperHeightPx = input.paperHeightPx,
                nowMs = input.nowMs,
            ),
        )
        val mark = HmarkHost().evaluate(
            MarkInput(
                markType = input.markType,
                glyphHeightPx = input.glyphHeightPx,
                strokeWidthPx = input.strokeWidthPx,
                nowMs = input.nowMs,
            ),
        )

        val charsPerLine = presetCharsPerLine(preset).coerceAtLeast(1)
        val linesPerPage = presetLinesPerPage(preset).coerceAtLeast(1)
        val pages = paginate(body, charsPerLine, linesPerPage)

        return PlanResult.Horizontal(
            pages = pages,
            decisionReason = decision.reason,
            preset = preset,
            theme = theme,
            mark = mark,
        )
    }

    /**
     * 从标题与段落原文统计出文本画像（本件是策略层约定的「上游特征统计侧」）。
     *
     * 口径：均长取非空段落长度均值；标点密度 = 句读标点数 / 总字数，夹回 [0, 1]；
     * 含拉丁字母记西文混排；汉与拉丁并存记 MixedScript，仅汉记 ModernChinese，仅拉丁记 LatinScript，
     * 其余落 Undetermined。
     */
    fun profileFrom(title: String, paragraphs: List<String>): TextProfile {
        val nonBlank = paragraphs.filter { it.isNotBlank() }
        val averageChars = if (nonBlank.isEmpty()) {
            0
        } else {
            nonBlank.sumOf { it.trim().length } / nonBlank.size
        }
        val joined = nonBlank.joinToString("")
        val punctuationCount = joined.count { it in PUNCTUATION_CHARS }
        val density = if (joined.isEmpty()) {
            0f
        } else {
            (punctuationCount.toFloat() / joined.length).coerceIn(0f, 1f)
        }
        val western = joined.any { it in 'a'..'z' || it in 'A'..'Z' }
        val hasHan = joined.any { it.code in HAN_RANGE_START..HAN_RANGE_END }
        val language = when {
            joined.isEmpty() -> TextLanguage.Undetermined
            hasHan && western -> TextLanguage.MixedScript
            hasHan -> TextLanguage.ModernChinese
            western -> TextLanguage.LatinScript
            else -> TextLanguage.Undetermined
        }
        return TextProfile(
            language = language,
            averageParagraphChars = averageChars,
            punctuationDensity = density,
            containsWesternMixed = western,
            chapterTitleShape = titleShape(title),
        )
    }

    /** 每行字数：Ready / Degraded 带回；Empty / Failed 落 0，由编排层按 1 兜底。 */
    private fun presetCharsPerLine(preset: PresetResult): Int = when (preset) {
        is PresetResult.Ready -> preset.charsPerLine
        is PresetResult.Degraded -> preset.charsPerLine
        is PresetResult.Empty -> 0
        is PresetResult.Failed -> 0
    }

    /** 每页行数：Ready / Degraded 带回；Empty / Failed 落 0，由编排层按 1 兜底。 */
    private fun presetLinesPerPage(preset: PresetResult): Int = when (preset) {
        is PresetResult.Ready -> preset.linesPerPage
        is PresetResult.Degraded -> preset.linesPerPage
        is PresetResult.Empty -> 0
        is PresetResult.Failed -> 0
    }

    /** 标题形态：含阿拉伯数字记现代序号式；含「回 / 卷」记传统章回式；其余待定。 */
    private fun titleShape(title: String): ChapterTitleShape {
        if (title.isBlank()) return ChapterTitleShape.Undetermined
        if (title.any { it.isDigit() }) return ChapterTitleShape.ModernNumeric
        if (title.contains("回") || title.contains("卷")) return ChapterTitleShape.ClassicalChapter
        return ChapterTitleShape.Undetermined
    }

    /**
     * 切页：先把每段按每行字数折成行，再按每页行数装箱；页区间基于平铺流累计下标。
     * 段落边界自成一行，不额外插入换行符占位。
     */
    private fun paginate(paragraphs: List<String>, charsPerLine: Int, linesPerPage: Int): List<PlanPage> {
        val lines = mutableListOf<String>()
        for (paragraph in paragraphs) {
            var rest = paragraph.trim()
            while (rest.isNotEmpty()) {
                val take = charsPerLine.coerceAtMost(rest.length)
                lines.add(rest.substring(0, take))
                rest = rest.substring(take)
            }
        }

        val pages = mutableListOf<PlanPage>()
        var offset = 0
        var pageStart = 0
        var linesInPage = 0
        var pageIndex = 0
        for (line in lines) {
            if (linesInPage == linesPerPage) {
                pages.add(PlanPage(pageIndex, pageStart, offset, linesPerPage))
                pageIndex++
                pageStart = offset
                linesInPage = 0
            }
            offset += line.length
            linesInPage++
        }
        if (linesInPage > 0) {
            pages.add(PlanPage(pageIndex, pageStart, offset, linesInPage))
        }
        return pages
    }

    /** 汉字码位区间（基本区）：用于汉 / 拉丁语种粗分，纯 JVM 码位判定。 */
    private const val HAN_RANGE_START: Int = 0x4E00
    private const val HAN_RANGE_END: Int = 0x9FFF
}
