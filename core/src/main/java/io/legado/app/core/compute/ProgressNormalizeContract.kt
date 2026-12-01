package io.legado.app.core.compute

import kotlin.math.abs
import kotlin.math.floor

/**
 * 阅读进度归一与续读定位契约（功能侧冻结项，纯规则收口在 core）。
 *
 * 为什么归 core：章节序号 / 页序号 / 百分比三口径互转、旧进度在拓扑变化后的重定位，
 * 都是零平台依赖的算术规则，可在纯 JVM 下单测；本件不持有 `Paint`、不读时钟、
 * 不读全局状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔口径冻结〕
 * - 章节序号、页序号均为 **0 起始**；页内偏移为该页内字符下标，0 起始。
 * - 百分比为闭区间 [0f, 1f]：0f = 首章首页页首，1f = 末章末页末位。
 * - 所有异常进度（负数、越界、NaN、旧版仅存百分比、章节数变化后的旧进度）一律落
 *   [ProgressResolveResult] 封闭分支；禁静默取 0、禁 `null` 兜底、禁猜最近条目。
 * - 章节数变化后的重定位只能按旧百分比近似回退，结果必须带 [Resolved.approximate] = true，
 *   不许把近似落点伪装成精确位置。
 */
object ProgressNormalizeContract {

    /** 百分比合法闭区间下限：0f = 开篇。依据：归一化比例的下界即全书起点。 */
    const val PERCENT_MIN: Float = 0f

    /** 百分比合法闭区间上限：1f = 全书末尾。依据：归一化比例的上界即末章末页。 */
    const val PERCENT_MAX: Float = 1f

    /**
     * 近似重定位允许的章节偏差（章）。
     *
     * 依据：新旧拓扑章节标题无法一一对应时，只能按全书百分比回退；阅读场景下用户对
     * 「落点偏差在 ±1 章以内」可接受，超出该容差的跨章跳跃须由上层显式提示人工选章。
     * 容差集中此处定义，不在分支里散落魔法数。
     */
    const val RELOCATE_CHAPTER_TOLERANCE: Int = 1

    /** 旧口径无章节序号时的占位标记（仅用于 [Clamped] 回源核对，不参与计算）。 */
    private const val NO_CHAPTER: Int = Int.MIN_VALUE

    /** 旧口径无页序号时的占位标记（仅用于 [Clamped] 回源核对，不参与计算）。 */
    private const val NO_PAGE: Int = Int.MIN_VALUE

    /**
     * 当前书籍分页拓扑（不可变纯数据；判定函数只读它，不就地改任何字段）。
     *
     * @param chapterCount 章节总数；必须 ≥ 1，0 或负数属拓扑缺失
     * @param pagesPerChapter 每章页数列表；长度必须等于 [chapterCount]，每项 ≥ 0
     */
    data class ReadingProfile(
        val chapterCount: Int,
        val pagesPerChapter: List<Int>,
    ) {
        /** 全书总页数；拓扑不全时可能为 0，调用方须按 [InsufficientData] 分支处理。 */
        val totalPages: Int get() = pagesPerChapter.sum()
    }

    /** 被夹取到的边界方向：供上层回源展示「原值被夹到哪一头」，不许只给夹后落点。 */
    enum class ClampBoundary {
        /** 章节序号低于下界，夹到首章。 */
        ChapterBelow,

        /** 章节序号高于上界，夹到末章。 */
        ChapterAbove,

        /** 页序号低于下界，夹到本章首页。 */
        PageBelow,

        /** 页序号高于上界，夹到本章末页。 */
        PageAbove,

        /** 页内偏移低于下界，夹到页首。 */
        OffsetBelow,

        /** 百分比低于下界，夹到开篇。 */
        PercentBelow,

        /** 百分比高于上界，夹到全书末尾。 */
        PercentAbove,
    }

    /**
     * 续读定位封闭结果：精确解析 / 越界夹取 / 无法解析 / 数据不足 四态互斥，禁 `null`。
     */
    sealed interface ProgressResolveResult {

        /**
         * 精确（或已标注近似）落点。
         *
         * @param chapterIndex 0 起始章节序号
         * @param pageIndex 0 起始页序号（章内）
         * @param offset 页内字符下标（0 起始）；百分比口径无法恢复页内偏移时为 0
         * @param percent 该落点对应的全书百分比 [0f, 1f]（页级口径，不含页内偏移）
         * @param approximate true = 章节数变化后按百分比近似回退；false = 口径内精确解析
         * @param note 落点口径说明（中文短句，可直接展示给用户核对）
         */
        data class Resolved(
            val chapterIndex: Int,
            val pageIndex: Int,
            val offset: Int,
            val percent: Float,
            val approximate: Boolean,
            val note: String,
        ) : ProgressResolveResult

        /**
         * 越界夹取：原值非法但可定向夹到某条边界；保留原值、边界方向与原因，
         * 不静默把非法值当合法值入账。
         *
         * @param rawChapter 原始章节序号；旧口径无章节时为 [NO_CHAPTER]
         * @param rawPage 原始页序号；旧口径无页序号时为 [NO_PAGE]
         * @param boundary 被夹到的边界方向
         * @param reason 夹取原因（中文短句，含原值与边界依据）
         * @param target 夹取后的落点
         */
        data class Clamped(
            val rawChapter: Int,
            val rawPage: Int,
            val boundary: ClampBoundary,
            val reason: String,
            val target: Resolved,
        ) : ProgressResolveResult

        /**
         * 无法解析：输入语义矛盾或完全不可用（NaN、旧序号越出旧拓扑等）；
         * 上层必须走提示 / 重选分支，不得把本态解释为「已定位到某处」。
         */
        data class Unresolvable(val reason: String) : ProgressResolveResult

        /**
         * 数据不足：当前拓扑缺失（章节数为 0、页数清单长度不符、全书页数为 0）；
         * 待拓扑补齐后可重试，本态不猜默认位置。
         */
        data class InsufficientData(val reason: String) : ProgressResolveResult
    }

    /**
     * 按章节序号 + 页序号 + 页内偏移解析续读位置。
     *
     * 校验顺序：拓扑完整性 → 章节边界 → 页边界 → 偏移边界；任一前置边界命中即落对应
     * [ProgressResolveResult.Clamped]，不继续向下折算。本函数纯：不读时钟、不抛运行时异常。
     */
    fun resolveChapterPage(
        chapterIndex: Int,
        pageIndex: Int,
        offset: Int,
        profile: ReadingProfile,
    ): ProgressResolveResult {
        validateProfile(profile)?.let { return it }

        if (chapterIndex < 0) {
            val target = openingPosition(profile)
            return ProgressResolveResult.Clamped(
                rawChapter = chapterIndex,
                rawPage = pageIndex,
                boundary = ClampBoundary.ChapterBelow,
                reason = "章节序号为负（${chapterIndex}），夹到首章首页",
                target = target,
            )
        }
        if (chapterIndex >= profile.chapterCount) {
            val target = endingPosition(profile)
            return ProgressResolveResult.Clamped(
                rawChapter = chapterIndex,
                rawPage = pageIndex,
                boundary = ClampBoundary.ChapterAbove,
                reason = "章节序号 ${chapterIndex} 越出章节数 ${profile.chapterCount}，夹到末章末页",
                target = target,
            )
        }

        val chapterPages = profile.pagesPerChapter[chapterIndex]
        if (chapterPages <= 0) {
            return ProgressResolveResult.InsufficientData("第 $chapterIndex 章页数为 0，无可定位页")
        }
        if (pageIndex < 0) {
            val target = resolvedAt(profile, chapterIndex, 0, 0, "页码为负，夹到本章首页")
            return ProgressResolveResult.Clamped(
                rawChapter = chapterIndex,
                rawPage = pageIndex,
                boundary = ClampBoundary.PageBelow,
                reason = "页码为负（${pageIndex}），夹到本章首页",
                target = target,
            )
        }
        if (pageIndex >= chapterPages) {
            val lastPage = chapterPages - 1
            val target = resolvedAt(profile, chapterIndex, lastPage, 0, "页码越出本章页数，夹到本章末页")
            return ProgressResolveResult.Clamped(
                rawChapter = chapterIndex,
                rawPage = pageIndex,
                boundary = ClampBoundary.PageAbove,
                reason = "页码 ${pageIndex} 超过本章 ${chapterPages} 页，夹到本章末页",
                target = target,
            )
        }
        if (offset < 0) {
            val target = resolvedAt(profile, chapterIndex, pageIndex, 0, "页内偏移为负，夹到页首")
            return ProgressResolveResult.Clamped(
                rawChapter = chapterIndex,
                rawPage = pageIndex,
                boundary = ClampBoundary.OffsetBelow,
                reason = "页内偏移为负（${offset}），夹到页首",
                target = target,
            )
        }

        return resolvedAt(profile, chapterIndex, pageIndex, offset, "章节页序号精确解析")
    }

    /**
     * 按全书百分比解析续读位置（旧版只存百分比的进度走本入口）。
     *
     * 百分比无法恢复页内偏移，落点 [Resolved.offset] 固定为 0；页级位置按总页数
     * 均匀切分，不假设各章等长。
     */
    fun resolvePercent(percent: Float, profile: ReadingProfile): ProgressResolveResult {
        validateProfile(profile)?.let { return it }

        if (percent.isNaN()) {
            return ProgressResolveResult.Unresolvable("百分比为 NaN，无法归一到章节页序号")
        }
        if (percent < PERCENT_MIN) {
            val target = locateByPercent(PERCENT_MIN, profile, approximate = false, note = "百分比低于 0，夹到开篇")
            return ProgressResolveResult.Clamped(
                rawChapter = NO_CHAPTER,
                rawPage = NO_PAGE,
                boundary = ClampBoundary.PercentBelow,
                reason = "百分比 $percent 低于 $PERCENT_MIN，夹到开篇",
                target = target,
            )
        }
        if (percent > PERCENT_MAX) {
            val target = locateByPercent(PERCENT_MAX, profile, approximate = false, note = "百分比高于 1，夹到全书末尾")
            return ProgressResolveResult.Clamped(
                rawChapter = NO_CHAPTER,
                rawPage = NO_PAGE,
                boundary = ClampBoundary.PercentAbove,
                reason = "百分比 $percent 高于 $PERCENT_MAX，夹到全书末尾",
                target = target,
            )
        }
        return locateByPercent(percent, profile, approximate = false, note = "旧版仅存百分比，按全书拓扑换算到页级位置")
    }

    /**
     * 章节数变化后的旧进度重定位。
     *
     * 口径：优先采用旧进度里存下的百分比；旧版只有章节页序号时，按旧拓扑章节占比
     * 回算一个近似百分比。落点一律带 [Resolved.approximate] = true，并在 [Resolved.note]
     * 中标注「近似回退、非精确位置」；新旧章节偏差超过 [RELOCATE_CHAPTER_TOLERANCE] 时，
     * 上层须提示用户人工选章，本函数不替用户决定精确落点。
     *
     * @param oldChapterIndex 旧拓扑 0 起始章节序号；[oldPercent] 为 null 时用于回算占比
     * @param oldPageIndex 旧拓扑页序号；仅回源保留，不参与百分比回算
     * @param oldChapterCount 旧拓扑章节总数；≤ 0 属旧数据缺失
     * @param oldPercent 旧进度存下的百分比；null = 旧版只有章节页序号
     */
    fun relocateStale(
        oldChapterIndex: Int,
        oldPageIndex: Int,
        oldChapterCount: Int,
        oldPercent: Float?,
        profile: ReadingProfile,
    ): ProgressResolveResult {
        validateProfile(profile)?.let { return it }

        if (oldChapterCount <= 0) {
            return ProgressResolveResult.Unresolvable(
                "旧拓扑章节数为 $oldChapterCount，无法回算旧进度百分比",
            )
        }

        val fallbackPercent = when {
            oldPercent != null && !oldPercent.isNaN() -> oldPercent.coerceIn(PERCENT_MIN, PERCENT_MAX)
            oldChapterIndex < 0 || oldChapterIndex >= oldChapterCount ->
                return ProgressResolveResult.Unresolvable(
                    "旧章节序号 $oldChapterIndex 越出旧章节数 $oldChapterCount，无法回算百分比",
                )
            else -> oldChapterIndex.toFloat() / oldChapterCount.toFloat()
        }

        val located = locateByPercent(
            percent = fallbackPercent,
            profile = profile,
            approximate = true,
            note = "章节数由 $oldChapterCount 变为 ${profile.chapterCount}，按旧百分比近似回退到新拓扑，非精确位置",
        )

        val driftChapter = chapterDrift(oldChapterIndex, oldChapterCount, located.chapterIndex, profile.chapterCount)
        if (driftChapter > RELOCATE_CHAPTER_TOLERANCE) {
            return located.copy(
                note = located.note + "；落点与旧位置偏差 $driftChapter 章，超出 ±$RELOCATE_CHAPTER_TOLERANCE 章容差，须提示人工选章",
            )
        }
        return located
    }

    /** 拓扑完整性校验：章节数、页数清单长度、负页数、全书页数四道闸；不全返回 [InsufficientData]。 */
    private fun validateProfile(profile: ReadingProfile): ProgressResolveResult.InsufficientData? {
        if (profile.chapterCount <= 0) {
            return ProgressResolveResult.InsufficientData("章节数为 ${profile.chapterCount}，无章节拓扑可定位")
        }
        if (profile.pagesPerChapter.size != profile.chapterCount) {
            return ProgressResolveResult.InsufficientData(
                "页数清单长度 ${profile.pagesPerChapter.size} 与章节数 ${profile.chapterCount} 不一致",
            )
        }
        if (profile.pagesPerChapter.any { it < 0 }) {
            return ProgressResolveResult.InsufficientData("存在负页数章节，分页拓扑不可用")
        }
        if (profile.totalPages <= 0) {
            return ProgressResolveResult.InsufficientData("全书页数为 0，无分页拓扑可定位")
        }
        return null
    }

    /** 开篇落点：首章首页页首。 */
    private fun openingPosition(profile: ReadingProfile): ProgressResolveResult.Resolved =
        resolvedAt(profile, chapterIndex = 0, pageIndex = 0, offset = 0, note = "夹取到首章首页")

    /** 全书末尾落点：末章末页末位。 */
    private fun endingPosition(profile: ReadingProfile): ProgressResolveResult.Resolved {
        val lastChapter = profile.chapterCount - 1
        val lastPage = profile.pagesPerChapter[lastChapter] - 1
        return resolvedAt(profile, lastChapter, lastPage, offset = 0, note = "夹取到末章末页")
    }

    /** 构造落点并回填页级百分比；[note] 为口径说明，[approximate] 固定 false（章页口径内精确）。 */
    private fun resolvedAt(
        profile: ReadingProfile,
        chapterIndex: Int,
        pageIndex: Int,
        offset: Int,
        note: String,
    ): ProgressResolveResult.Resolved = ProgressResolveResult.Resolved(
        chapterIndex = chapterIndex,
        pageIndex = pageIndex,
        offset = offset,
        percent = percentOf(profile, chapterIndex, pageIndex),
        approximate = false,
        note = note,
    )

    /** 按百分比定位到章内页；页内偏移无法从百分比恢复，固定 0。 */
    private fun locateByPercent(
        percent: Float,
        profile: ReadingProfile,
        approximate: Boolean,
        note: String,
    ): ProgressResolveResult.Resolved {
        val totalPages = profile.totalPages
        val clampedPercent = percent.coerceIn(PERCENT_MIN, PERCENT_MAX)
        val globalPage = floor(clampedPercent * totalPages).toInt().coerceIn(0, totalPages - 1)

        var accumulated = 0
        for (chapter in profile.pagesPerChapter.indices) {
            val pages = profile.pagesPerChapter[chapter]
            if (globalPage < accumulated + pages) {
                return ProgressResolveResult.Resolved(
                    chapterIndex = chapter,
                    pageIndex = globalPage - accumulated,
                    offset = 0,
                    percent = clampedPercent,
                    approximate = approximate,
                    note = note,
                )
            }
            accumulated += pages
        }
        // 理论不可达：globalPage 已 coerceIn 到 [0, totalPages-1]；兜底落末章末页，不抛异常。
        val lastChapter = profile.chapterCount - 1
        return ProgressResolveResult.Resolved(
            chapterIndex = lastChapter,
            pageIndex = profile.pagesPerChapter[lastChapter] - 1,
            offset = 0,
            percent = clampedPercent,
            approximate = approximate,
            note = note,
        )
    }

    /** 页级百分比：全局页序 / 总页数；不含页内偏移，拓扑不全时回落 0f（调用方已过拓扑闸）。 */
    private fun percentOf(profile: ReadingProfile, chapterIndex: Int, pageIndex: Int): Float {
        val total = profile.totalPages
        if (total <= 0) return PERCENT_MIN
        val globalPage = profile.pagesPerChapter.take(chapterIndex).sum() + pageIndex
        return (globalPage.toFloat() / total).coerceIn(PERCENT_MIN, PERCENT_MAX)
    }

    /** 新旧拓扑落点的章节漂移（章）：按章节占比折算后取整；任一拓扑章节数异常按 0 计。 */
    private fun chapterDrift(
        oldChapter: Int,
        oldChapterCount: Int,
        newChapter: Int,
        newChapterCount: Int,
    ): Int {
        if (oldChapterCount <= 1 || newChapterCount <= 1) return 0
        val oldFraction = oldChapter.toFloat() / (oldChapterCount - 1)
        val newFraction = newChapter.toFloat() / (newChapterCount - 1)
        return abs((oldFraction - newFraction) * newChapterCount).toInt()
    }
}
