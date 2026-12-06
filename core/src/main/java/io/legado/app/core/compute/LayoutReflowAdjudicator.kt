package io.legado.app.core.compute

// 阶段枚举与排版快照为 [LayoutPipelineDirector] 的嵌套类型；本件同包复用，类型别名收回裸名。
private typealias PipelineStage = LayoutPipelineDirector.PipelineStage
private typealias TypographySnapshot = LayoutPipelineDirector.TypographySnapshot

/**
 * 增量重排裁决（LayoutReflowAdjudicator，纯 JVM 内核，零平台依赖）。
 *
 * 〔定位〕排版总调度 [LayoutPipelineDirector] 的配套裁决件：对一次增量变化裁决重排级别
 * （整书 / 本章 / 本页 / 仅重绘）、给出可复算的最小重排阶段集与作用域，并短路「不得
 * 重排」的相等输入。本件不做度量、不读时钟 / 网络 / 文件、不绑界面框架；几何与主题
 * 快照复用 [TypographySnapshot]，阶段枚举复用 [PipelineStage]。
 *
 * 〔裁决口径〕
 * - 主题变化不碰几何 → [ReflowLevel.REDRAW_ONLY]；
 * - 字号 / 行距 / 屏宽变化只影响当前章折行与分页，其余章靠缓存键漂移惰性失效 →
 *   [ReflowLevel.CURRENT_CHAPTER]；
 * - 插图插入只后移本章后续内容 → [ReflowLevel.CURRENT_CHAPTER]，段阶段一并回炉；
 * - 跳章是换可视窗口，旧章不重排 → [ReflowLevel.REDRAW_ONLY]；
 * - 正文版本变化 → [ReflowLevel.WHOLE_BOOK]。
 */
object LayoutReflowAdjudicator {

    /** 增量触发类型；前后两份快照逐字段比对，命中哪几个变化由裁决函数自行判定。 */
    enum class ReflowTrigger {
        /** 字号变化：字身占格与每行字数改变。 */
        FONT_SIZE,

        /** 行距变化：每页行数改变，每行字数不变。 */
        LINE_SPACING,

        /** 屏宽变化：版心宽 / 列流改变。 */
        SCREEN_WIDTH,

        /** 主题变化：只改配色 / 光影，不动排版几何。 */
        THEME,

        /** 插图插入：图版块进当前章，后续内容在本章内后移。 */
        IMAGE_INSERTION,

        /** 用户跳章：换可视窗口；目标章走缓存 / 预取，不重排旧章。 */
        CHAPTER_JUMP,

        /** 正文版本变化：目录 / 正文已改，整书重排。 */
        CONTENT_VERSION,
    }

    /** 重排级别：整书 / 本章 / 本页 / 仅重绘；级别越高作用域越大、阶段越多。 */
    enum class ReflowLevel {
        /** 整书：目录拓扑到可视页全部重排（正文版本变化 / 目录归并变化）。 */
        WHOLE_BOOK,

        /** 本章：当前章从行到可视页重排；其余章缓存按键漂移惰性失效。 */
        CURRENT_CHAPTER,

        /** 本页：只重算当前页分页与可视窗口（页内局部修正）。 */
        CURRENT_PAGE,

        /** 仅重绘：几何与正文不变，只刷新配色 / 光影 / 氛围层。 */
        REDRAW_ONLY,
    }

    /**
     * 重排请求（不可变）。
     *
     * @param trigger 触发类型。
     * @param before 变化前快照。
     * @param after 变化后快照。
     * @param currentChapterId 当前章标识。
     * @param currentPageIndex 当前页下标。
     * @param insertedChapterId 插图插入所在章；[trigger] 为 [ReflowTrigger.IMAGE_INSERTION] 时定位作用域。
     * @param jumpedChapterId 跳转目标章；[trigger] 为 [ReflowTrigger.CHAPTER_JUMP] 时判定是否同章短路。
     * @param scopeChapterIds 调用方给定的候选作用域章清单；整书级裁决在此清单内取集，空则按级别兜底。
     */
    data class ReflowRequest(
        val trigger: ReflowTrigger,
        val before: TypographySnapshot,
        val after: TypographySnapshot,
        val currentChapterId: String,
        val currentPageIndex: Int,
        val insertedChapterId: String? = null,
        val jumpedChapterId: String? = null,
        val scopeChapterIds: List<String> = emptyList(),
    )

    /**
     * 重排计划（不可变）。
     *
     * @param trigger 触发类型。
     * @param level 裁决级别。
     * @param reflowStages 最小重排阶段集（按 [PipelineStage.order] 升序，可复算）。
     * @param scopeChapterIds 作用域章清单；仅重绘级为空。
     * @param scopePageIndex 作用页码；仅本页级给出，其余为 null。
     * @param noReflow 短路判定：相关字段前后相等 / 无实际插入 / 同章跳转时为 true，不进入重排。
     * @param reason 裁决依据短句。
     */
    data class ReflowPlan(
        val trigger: ReflowTrigger,
        val level: ReflowLevel,
        val reflowStages: List<PipelineStage>,
        val scopeChapterIds: List<String>,
        val scopePageIndex: Int?,
        val noReflow: Boolean,
        val reason: String,
    )

    /**
     * 裁决一次增量变化该重排到哪一级，并给出可复算的最小重排集。
     *
     * 短路：触发对应的字段前后相等、插入章为空、跳转同章时，[ReflowPlan.noReflow] 为
     * true，重排集为空，仅重绘可视窗口。正文版本号变化时，级别上提整书，覆盖触发默认档。
     */
    fun planReflow(request: ReflowRequest): ReflowPlan {
        val shortCircuit = detectShortCircuit(request)
        if (shortCircuit != null) {
            return ReflowPlan(
                trigger = request.trigger,
                level = ReflowLevel.REDRAW_ONLY,
                reflowStages = emptyList(),
                scopeChapterIds = emptyList(),
                scopePageIndex = null,
                noReflow = true,
                reason = shortCircuit,
            )
        }

        val versionChanged = request.after.contentVersion != request.before.contentVersion
        val level = when (request.trigger) {
            ReflowTrigger.CONTENT_VERSION -> ReflowLevel.WHOLE_BOOK
            ReflowTrigger.FONT_SIZE,
            ReflowTrigger.LINE_SPACING,
            ReflowTrigger.SCREEN_WIDTH -> ReflowLevel.CURRENT_CHAPTER
            ReflowTrigger.THEME -> ReflowLevel.REDRAW_ONLY
            ReflowTrigger.IMAGE_INSERTION -> ReflowLevel.CURRENT_CHAPTER
            ReflowTrigger.CHAPTER_JUMP -> ReflowLevel.REDRAW_ONLY
        }
        val effectiveLevel = if (versionChanged) ReflowLevel.WHOLE_BOOK else level

        val stages = stagesFor(effectiveLevel).toMutableList()
        if (request.trigger == ReflowTrigger.IMAGE_INSERTION &&
            effectiveLevel == ReflowLevel.CURRENT_CHAPTER &&
            PipelineStage.PARAGRAPH !in stages
        ) {
            stages.add(PipelineStage.PARAGRAPH)
            stages.sortBy { it.order }
        }

        val scope = resolveScope(request, effectiveLevel)
        val pageIndex = if (effectiveLevel == ReflowLevel.CURRENT_PAGE) request.currentPageIndex else null
        return ReflowPlan(
            trigger = request.trigger,
            level = effectiveLevel,
            reflowStages = stages,
            scopeChapterIds = scope,
            scopePageIndex = pageIndex,
            noReflow = false,
            reason = reasonFor(request.trigger, effectiveLevel, versionChanged),
        )
    }

    /** 各级别对应的最小阶段集（纯函数，同级别两次调用逐位相等）。 */
    fun stagesFor(level: ReflowLevel): List<PipelineStage> = when (level) {
        ReflowLevel.WHOLE_BOOK -> LayoutPipelineDirector.stageSequence()
        ReflowLevel.CURRENT_CHAPTER -> listOf(
            PipelineStage.LINE,
            PipelineStage.PAGE,
            PipelineStage.VISIBLE_WINDOW,
        )
        ReflowLevel.CURRENT_PAGE -> listOf(
            PipelineStage.PAGE,
            PipelineStage.VISIBLE_WINDOW,
        )
        ReflowLevel.REDRAW_ONLY -> listOf(PipelineStage.VISIBLE_WINDOW)
    }

    /** 短路判定：返回非空原因即不重排；null 表示确有变化、进入级别裁决。 */
    private fun detectShortCircuit(request: ReflowRequest): String? {
        val b = request.before
        val a = request.after
        return when (request.trigger) {
            ReflowTrigger.FONT_SIZE ->
                if (a.fontSizePx == b.fontSizePx) "字号前后相等（${a.fontSizePx}px），字形占格未变，不重排" else null

            ReflowTrigger.LINE_SPACING ->
                if (a.lineSpacingRatio == b.lineSpacingRatio) "行距前后相等（×${a.lineSpacingRatio}），每页行数未变，不重排" else null

            ReflowTrigger.SCREEN_WIDTH ->
                if (a.contentWidthPx == b.contentWidthPx) "版心宽前后相等（${a.contentWidthPx}px），列流与每行字数未变，不重排" else null

            ReflowTrigger.THEME ->
                if (a.themeKey == b.themeKey) "主题标识前后相等（${a.themeKey}），配色光影未变，不重排" else null

            ReflowTrigger.IMAGE_INSERTION ->
                if (request.insertedChapterId.isNullOrBlank()) "未指明插入章（插图缺失），无块可入流，不重排" else null

            ReflowTrigger.CHAPTER_JUMP ->
                if (request.jumpedChapterId == null || request.jumpedChapterId == request.currentChapterId)
                    "跳转同章：目标与当前章相同（${request.currentChapterId}），仅原地挂载，不重排"
                else null

            ReflowTrigger.CONTENT_VERSION ->
                if (a.contentVersion == b.contentVersion) "正文版本号前后相等（v${a.contentVersion}），目录与正文未改，不重排" else null
        }
    }

    /** 作用域解析：整书取调用方清单（空则不臆造章号）；本章取定位章；本页取当前章；仅重绘为空。 */
    private fun resolveScope(request: ReflowRequest, level: ReflowLevel): List<String> = when (level) {
        ReflowLevel.WHOLE_BOOK -> request.scopeChapterIds.toList()
        ReflowLevel.CURRENT_CHAPTER -> listOfNotNull(request.insertedChapterId ?: request.currentChapterId)
        ReflowLevel.CURRENT_PAGE -> listOfNotNull(request.currentChapterId.takeIf { it.isNotBlank() })
        ReflowLevel.REDRAW_ONLY -> emptyList()
    }

    /** 裁决依据短句：级别 + 触发口径；版本覆盖时注明整书回炉。 */
    private fun reasonFor(trigger: ReflowTrigger, level: ReflowLevel, versionChanged: Boolean): String {
        val levelLabel = when (level) {
            ReflowLevel.WHOLE_BOOK -> "整书重排"
            ReflowLevel.CURRENT_CHAPTER -> "本章重排"
            ReflowLevel.CURRENT_PAGE -> "本页重排"
            ReflowLevel.REDRAW_ONLY -> "仅重绘"
        }
        val triggerLabel = when (trigger) {
            ReflowTrigger.FONT_SIZE -> "字号变化"
            ReflowTrigger.LINE_SPACING -> "行距变化"
            ReflowTrigger.SCREEN_WIDTH -> "屏宽变化"
            ReflowTrigger.THEME -> "主题变化"
            ReflowTrigger.IMAGE_INSERTION -> "插图插入"
            ReflowTrigger.CHAPTER_JUMP -> "用户跳章"
            ReflowTrigger.CONTENT_VERSION -> "正文版本变化"
        }
        val versionNote = if (versionChanged) "；正文版本已改，级别上提整书" else ""
        return "$triggerLabel → $levelLabel$versionNote"
    }
}
