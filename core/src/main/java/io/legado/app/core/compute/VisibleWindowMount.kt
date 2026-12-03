package io.legado.app.core.compute

/**
 * 长列表可见窗口挂载与回收纯 JVM 决策内核（零平台依赖，只出窗口区间，不持有视图状态）。
 *
 * 为什么归 core：给定总条目数、可变行高数组、滚动偏移与视口高度后，算「哪些行该挂载、
 * 哪些行可回收、上下各预挂多少、快速滚动时预挂如何加大、停下如何回落、行高变动后锚行如何
 * 保持、跳转到某行的目标偏移」都是纯几何规则，可在纯 JVM 下单测；本件不读时钟、不读全局
 * 状态、不触发布局容器，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。真正的 ViewHolder 挂载 / 回收、手势
 * 滚动监听、列表容器接线归接线层另单，本件只回传区间与决策数据。
 *
 * 〔与 W46 目录树 / W102 折叠态的分工〕
 * - W46 [CatalogTreeContract]：吃扁平行表，出层级树快照、可见行序列与分页窗口，管「建树
 *   与分页」；本件不建树、不做层级归一、不展平过滤后的可见序列。
 * - W102 [CatalogFoldState]：管「哪些节点折、哪些节点展」的持久化与恢复；本件不管折叠，
 *   输入行高数组由接线层按当前折叠态映射好后传入；折叠状态变更触发的行高重算，本件只提供
 *   [rebase] 锚行保持分支。
 * - 本件唯一职责：窗口区间决策 —— 视口命中行、预挂边距外扩、快速滚动预挂放大、回收差集、
 *   锚行重算偏移、跳转目标偏移。
 *
 * 〔口径冻结〕
 * - 行下标 0 起始；坐标原点为内容顶，y 向下；偏移单位与行高同口径（格 / px 由上层统一，
 *   本件不做换算）。
 * - 预挂边距上下对称，按视口高度比例折算；快速滚动（|速度| ≥ [FAST_SCROLL_VELOCITY]）时
 *   边距乘 [FAST_SCROLL_MULTIPLIER]，速度回落至阈值以下后边距回落到基准值（回落由调用方
 *   把速度回传为 0 触发，本件不记滚动历史）。
 * - 行高变动重算（[rebase]）：锚行在屏幕上的位置不动，新偏移 = 新累计偏移[锚行] − 锚行距
 *   视口顶的屏幕偏移；偏移越界一律夹取到合法区间，不抛异常、不静默按 0 兜底。
 * - 残缺 / 非法输入一律落封闭 sealed 分支：[WindowMountResult] 四态互斥，禁 `null` 兜底、
 *   禁静默降级、禁空白态。阈值 / 系数集中在本对象常量区，函数体内不散落魔法数。
 */
object VisibleWindowMount {

    // ---- 常量区：阈值与系数集中一处，调参只动本区 ----

    /** 默认预挂边距占视口高度比例：上下各预留约四分之一屏，滑动一屏内不出现空白行。 */
    const val DEFAULT_PREFETCH_RATIO: Float = 0.25f

    /** 预挂比例合法上界：比例 ≥ 1 时预挂边距超过整屏，失去「边距」语义，入口闸拒绝。 */
    private const val PREFETCH_RATIO_MAX: Float = 1.0f

    /** 浮点比较容差（同口径单位）：累计求和误差约 1e-6，留此容差避免恰好贴边被误判越界。 */
    private const val EPSILON: Float = 1e-6f

    /** 快速滚动速度阈值：|速度| ≥ 此值（单位与上层滚动速度同口径）判定为快速滚动，预挂放大。 */
    const val FAST_SCROLL_VELOCITY: Float = 1.0f

    /** 快速滚动预挂倍率：快速滑动时上下预挂边距乘此倍数，覆盖即将滑入的更远区段。 */
    const val FAST_SCROLL_MULTIPLIER: Float = 2.0f

    /**
     * 常规挂载决策：校验输入 → 累计行高 → 定位视口命中行 → 按预挂比例外扩挂载区间 → 与上次
     * 挂载区间求差集得存活 / 回收行。偏移越界夹取后落 [WindowMountResult.Degraded]；
     * 输入残缺落 [WindowMountResult.InsufficientData]。
     *
     * @param rows 总条目数；≤ 0 落数据不足分支。
     * @param heights 每行高度；长度须与 [rows] 一致，含 0 / 负值落数据不足分支。
     * @param offset 当前滚动偏移（视口顶在内容坐标中的位置）；越界夹取到 [0, maxScroll]。
     * @param viewportHeight 视口高度；≤ 0 落数据不足分支。
     * @param prefetchRatio 上下预挂边距占视口高比例；合法区间 [0, 1)，越界落数据不足分支。
     * @param velocity 当前滚动速度（带符号，取绝对值判快速滚动）；非有限值落数据不足分支。
     * @param previousInterval 上次挂载区间；`null` 表示首次挂载，存活 / 回收集均为空。
     */
    fun mount(
        rows: Int,
        heights: List<Float>,
        offset: Float,
        viewportHeight: Float,
        prefetchRatio: Float = DEFAULT_PREFETCH_RATIO,
        velocity: Float = 0f,
        previousInterval: RowInterval? = null,
    ): WindowMountResult {
        val invalid = validate(rows, heights, viewportHeight, prefetchRatio, velocity)
        if (invalid != null) return invalid

        val prefix = prefixSums(heights)
        val contentHeight = prefix[rows]
        val maxScroll = maxOf(0f, contentHeight - viewportHeight)

        // 偏移越界：夹取到 [0, maxScroll]，Degraded 态注明夹取成因；不静默按 0 或尾屏兜底。
        val clamped = clampOffset(offset, maxScroll)
        val window = buildWindow(
            rows = rows,
            prefix = prefix,
            offset = clamped.value,
            viewportHeight = viewportHeight,
            prefetchRatio = prefetchRatio,
            velocity = velocity,
            contentHeight = contentHeight,
            previousInterval = previousInterval,
            targetOffset = null,
        )
        return if (clamped.reason != null) {
            WindowMountResult.Degraded(window.interval, clamped.reason, window)
        } else {
            WindowMountResult.Mounted(window.interval, window.resident, window)
        }
    }

    /**
     * 行高变动后的锚行保持重算：新旧行高数组换版后，指定锚行在屏幕上的位置不动，按新累计
     * 偏移反推新滚动偏移，再出挂载区间。锚行越界 / 屏幕偏移为负落数据不足分支。
     *
     * @param rows 总条目数；口径同 [mount]。
     * @param heights 新行高数组；口径同 [mount]。
     * @param anchorRow 锚行下标（重算前后保持其屏幕位置不变）；须在 [0, rows) 内。
     * @param anchorScreenOffset 锚行顶距视口顶的屏幕偏移（旧布局下测得）；须 ≥ 0。
     * @param viewportHeight 视口高度；口径同 [mount]。
     * @param prefetchRatio 预挂比例；口径同 [mount]。
     * @param previousInterval 上次挂载区间；口径同 [mount]。
     */
    fun rebase(
        rows: Int,
        heights: List<Float>,
        anchorRow: Int,
        anchorScreenOffset: Float,
        viewportHeight: Float,
        prefetchRatio: Float = DEFAULT_PREFETCH_RATIO,
        previousInterval: RowInterval? = null,
    ): WindowMountResult {
        val invalid = validate(rows, heights, viewportHeight, prefetchRatio, velocity = 0f)
        if (invalid != null) return invalid
        if (anchorRow < 0 || anchorRow >= rows) {
            return WindowMountResult.InsufficientData(
                "锚行越界：第 $anchorRow 行不在 [0, $rows) 内，锚行保持重算无锚点",
            )
        }
        if (anchorScreenOffset < -EPSILON) {
            return WindowMountResult.InsufficientData(
                "锚行屏幕偏移为负：$anchorScreenOffset（须 ≥ 0），无法保持锚行位置",
            )
        }
        if (!anchorScreenOffset.isFinite()) {
            return WindowMountResult.InsufficientData(
                "锚行屏幕偏移非有限值：$anchorScreenOffset（须为有限数）",
            )
        }

        val prefix = prefixSums(heights)
        val contentHeight = prefix[rows]
        val maxScroll = maxOf(0f, contentHeight - viewportHeight)
        // 锚行不动：新偏移 = 新累计偏移[锚行] − 锚行距视口顶的屏幕偏移；越界再夹取一次。
        val rawOffset = prefix[anchorRow] - anchorScreenOffset
        val clamped = clampOffset(rawOffset, maxScroll)

        val window = buildWindow(
            rows = rows,
            prefix = prefix,
            offset = clamped.value,
            viewportHeight = viewportHeight,
            prefetchRatio = prefetchRatio,
            velocity = 0f,
            contentHeight = contentHeight,
            previousInterval = previousInterval,
            targetOffset = null,
        )
        val reason = "行高变动累计偏移重算，锚行第 $anchorRow 行保持屏幕位置" +
            (if (clamped.reason != null) "；偏移越界已夹取：${clamped.reason}" else "")
        return WindowMountResult.Rebased(window.interval, anchorRow, reason, window)
    }

    /**
     * 跳转到指定行：目标偏移 = 该行顶累计偏移；立即挂载区间按目标偏移 + 预挂边距给出，
     * 供接线层先挂载再平滑滚过去。目标行越界落数据不足分支。
     *
     * @param targetRow 目标行下标；须在 [0, rows) 内。
     * @param rows 总条目数；口径同 [mount]。
     * @param heights 行高数组；口径同 [mount]。
     * @param viewportHeight 视口高度；口径同 [mount]。
     * @param prefetchRatio 预挂比例；口径同 [mount]。
     * @param velocity 跳转瞬间速度；口径同 [mount]，默认为静止。
     * @param previousInterval 上次挂载区间；口径同 [mount]。
     */
    fun jumpTo(
        targetRow: Int,
        rows: Int,
        heights: List<Float>,
        viewportHeight: Float,
        prefetchRatio: Float = DEFAULT_PREFETCH_RATIO,
        velocity: Float = 0f,
        previousInterval: RowInterval? = null,
    ): WindowMountResult {
        val invalid = validate(rows, heights, viewportHeight, prefetchRatio, velocity)
        if (invalid != null) return invalid
        if (targetRow < 0 || targetRow >= rows) {
            return WindowMountResult.InsufficientData(
                "目标行越界：第 $targetRow 行不在 [0, $rows) 内，跳转无落点",
            )
        }

        val prefix = prefixSums(heights)
        val contentHeight = prefix[rows]
        val maxScroll = maxOf(0f, contentHeight - viewportHeight)
        val targetOffset = prefix[targetRow]
        val clamped = clampOffset(targetOffset, maxScroll)

        val window = buildWindow(
            rows = rows,
            prefix = prefix,
            offset = clamped.value,
            viewportHeight = viewportHeight,
            prefetchRatio = prefetchRatio,
            velocity = velocity,
            contentHeight = contentHeight,
            previousInterval = previousInterval,
            targetOffset = targetOffset,
        )
        return WindowMountResult.Mounted(window.interval, window.resident, window)
    }

    // ---- 内部实现 ----

    /** 入口公共校验：返回首个非法分支原因；合法返回 `null`。校验顺序即分支顺序，不可调换。 */
    private fun validate(
        rows: Int,
        heights: List<Float>,
        viewportHeight: Float,
        prefetchRatio: Float,
        velocity: Float,
    ): WindowMountResult.InsufficientData? {
        if (rows <= 0) {
            return WindowMountResult.InsufficientData(
                "总条目数非法：$rows（须 ≥ 1），无行可挂窗口",
            )
        }
        if (heights.size != rows) {
            return WindowMountResult.InsufficientData(
                "行高数组长度不符：${heights.size} ≠ 条目数 $rows，累计偏移无法对齐",
            )
        }
        val badHeight = heights.indexOfFirst { !it.isFinite() || it <= EPSILON }
        if (badHeight >= 0) {
            return WindowMountResult.InsufficientData(
                "第 $badHeight 行行高非法：${heights[badHeight]}（须为正数有限值），行高含 0 / 负 / 非有限值",
            )
        }
        if (viewportHeight <= EPSILON) {
            return WindowMountResult.InsufficientData(
                "视口高度非法：$viewportHeight（须 > 0），无可见窗口可算",
            )
        }
        if (!prefetchRatio.isFinite() || prefetchRatio < -EPSILON || prefetchRatio >= PREFETCH_RATIO_MAX - EPSILON) {
            return WindowMountResult.InsufficientData(
                "预挂比例越界：$prefetchRatio（须落在 [0, 1) 内），边距折算无意义",
            )
        }
        if (!velocity.isFinite()) {
            return WindowMountResult.InsufficientData(
                "滚动速度非有限值：$velocity（须为有限数），快速滚动判定不可用",
            )
        }
        return null
    }

    /** 累计行高前缀和：prefix[i] = 第 i 行顶偏移；prefix[rows] = 内容总高。纯函数，不就地改入参。 */
    private fun prefixSums(heights: List<Float>): FloatArray {
        val prefix = FloatArray(heights.size + 1)
        heights.forEachIndexed { index, height ->
            prefix[index + 1] = prefix[index] + height
        }
        return prefix
    }

    /** 偏移夹取：负值 / 超尾屏压到合法区间；[reason] 非空说明发生过夹取。 */
    private fun clampOffset(offset: Float, maxScroll: Float): ClampedOffset {
        if (!offset.isFinite()) {
            return ClampedOffset(0f, "滚动偏移非有限值：$offset，已夹取至 0")
        }
        if (offset < -EPSILON) {
            return ClampedOffset(0f, "滚动偏移 ${offset} < 0，已夹取至内容顶（0）")
        }
        if (offset > maxScroll + EPSILON) {
            return ClampedOffset(maxScroll, "滚动偏移 ${offset} > 尾屏上限 $maxScroll，已夹取至尾屏")
        }
        return ClampedOffset(offset, null)
    }

    /** 窗口快照构建：视口命中区间 → 预挂外扩 → 与上次区间求差集。 */
    private fun buildWindow(
        rows: Int,
        prefix: FloatArray,
        offset: Float,
        viewportHeight: Float,
        prefetchRatio: Float,
        velocity: Float,
        contentHeight: Float,
        previousInterval: RowInterval?,
        targetOffset: Float?,
    ): WindowMount {
        val viewportBottom = offset + viewportHeight
        val visibleStart = firstRowCrossing(prefix, offset)
        val visibleEnd = firstRowAbove(prefix, viewportBottom)

        val speedActive = kotlin.math.abs(velocity) >= FAST_SCROLL_VELOCITY
        val baseMargin = viewportHeight * prefetchRatio
        val margin = if (speedActive) baseMargin * FAST_SCROLL_MULTIPLIER else baseMargin

        val mountedStart = firstRowCrossing(prefix, offset - margin)
        val mountedEnd = firstRowAbove(prefix, viewportBottom + margin)
        val interval = RowInterval(start = mountedStart, endExclusive = mountedEnd)
        val visible = RowInterval(start = visibleStart, endExclusive = visibleEnd)

        val resident = previousInterval?.let { interval.intersect(it).toList() } ?: emptyList()
        val recycled = previousInterval?.let { it.minus(interval) } ?: emptyList()

        return WindowMount(
            visible = visible,
            interval = interval,
            resident = resident,
            recycled = recycled,
            offset = offset,
            contentHeight = contentHeight,
            prefetchTopCells = margin,
            prefetchBottomCells = margin,
            targetOffset = targetOffset,
            velocityActive = speedActive,
        )
    }

    /**
     * 首行判定：返回第一行满足「行底 > 给定坐标」的下标（行顶在坐标之上、行底跨过坐标的
     * 跨边行计入）；坐标 ≤ 0 时返回 0，坐标 ≥ 内容高时返回 rows（空区间）。
     */
    private fun firstRowCrossing(prefix: FloatArray, coordinate: Float): Int {
        val rows = prefix.size - 1
        if (coordinate <= EPSILON) return 0
        for (index in 0 until rows) {
            if (prefix[index + 1] > coordinate + EPSILON) return index
        }
        return rows
    }

    /**
     * 末行判定：返回第一行满足「行顶 ≥ 给定坐标」的下标（行底在坐标之下的跨边行不计入）；
     * 坐标 ≤ 0 时返回 0，坐标 ≥ 内容高时返回 rows。半开区间上界与此口径一致。
     */
    private fun firstRowAbove(prefix: FloatArray, coordinate: Float): Int {
        val rows = prefix.size - 1
        if (coordinate <= EPSILON) return 0
        for (index in 0 until rows) {
            if (prefix[index] >= coordinate - EPSILON) return index
        }
        return rows
    }

    /** 夹取结果载体：[value] 为合法偏移，[reason] 非空表示发生过夹取。 */
    private data class ClampedOffset(val value: Float, val reason: String?)
}

/**
 * 行区间（半开：[start, endExclusive)）；下标 0 起始，纯数据不可变。
 *
 * @param start 区间首行下标（含）。
 * @param endExclusive 区间末行下标（不含）；`start == endExclusive` 表示空区间。
 */
data class RowInterval(
    val start: Int,
    val endExclusive: Int,
) {
    /** 区间内行数；空区间为 0。 */
    val size: Int
        get() = endExclusive - start

    /** 行是否落在区间内。 */
    fun contains(row: Int): Boolean = row in start until endExclusive

    /** 与另一区间求交集；无重叠返回空区间。 */
    fun intersect(other: RowInterval): RowInterval {
        val lo = maxOf(start, other.start)
        val hi = minOf(endExclusive, other.endExclusive)
        return if (lo >= hi) RowInterval(lo, lo) else RowInterval(lo, hi)
    }

    /** 本区间内、但不在 [other] 区间内的行（按升序列出）；供回收差集使用。 */
    fun minus(other: RowInterval): List<Int> {
        if (endExclusive <= start) return emptyList()
        return (start until endExclusive).filter { it !in other }
    }

    /** 行是否落在本区间内；供差集 `!in` 判定使用。 */
    operator fun contains(row: Int): Boolean = row in start until endExclusive

    /** 展开为升序行号表；空区间为空表。 */
    fun toList(): List<Int> = (start until endExclusive).toList()
}

/**
 * 窗口挂载决策快照（不可变纯数据；四态结果的载荷）。容器接线、ViewHolder 复用与绘制不在
 * 本件：归接线层另单。
 *
 * @param visible 视口命中行区间（不含预挂边距）。
 * @param interval 应挂载区间（视口命中 + 上下预挂边距外扩）。
 * @param resident 相对上次挂载保留存活的行号表（区间交集）。
 * @param recycled 相对上次挂载应回收的行号表（上次区间与本次区间的差集）。
 * @param offset 生效滚动偏移（越界已夹取到合法区间）。
 * @param contentHeight 内容总高（全部行高累计）。
 * @param prefetchTopCells 上预挂边距（与行高同口径）；快速滚动时已乘倍率。
 * @param prefetchBottomCells 下预挂边距；口径同上，上下对称。
 * @param targetOffset 跳转目标偏移；非跳转场景为 `null`。
 * @param velocityActive 当前是否按快速滚动放大预挂边距。
 */
data class WindowMount(
    val visible: RowInterval,
    val interval: RowInterval,
    val resident: List<Int>,
    val recycled: List<Int>,
    val offset: Float,
    val contentHeight: Float,
    val prefetchTopCells: Float,
    val prefetchBottomCells: Float,
    val targetOffset: Float?,
    val velocityActive: Boolean,
)

/**
 * 窗口挂载封闭结果：正常挂载 / 锚行重算 / 越界夹取降级 / 数据不足 四态互斥，禁 `null`。
 * 列表容器接线、滚动监听与绘制归接线层另单，本件只回传区间决策。
 */
sealed interface WindowMountResult {

    /**
     * 正常挂载：输入合法，偏移在合法区间内。[interval] 为应挂载区间，[resident] 为保留存活行，
     * 完整决策数据见 [window]。
     */
    data class Mounted(
        val interval: RowInterval,
        val resident: List<Int>,
        val window: WindowMount,
    ) : WindowMountResult

    /**
     * 锚行重算挂载：行高换版后按锚行保持反推偏移；[anchorRow] 为锚行下标，[reason] 注明
     * 重算与夹取成因。本态不得被解释为「行高未变动」的常规挂载。
     */
    data class Rebased(
        val interval: RowInterval,
        val anchorRow: Int,
        val reason: String,
        val window: WindowMount,
    ) : WindowMountResult

    /**
     * 降级挂载：输入可解但滚动偏移越界，已夹取到合法区间后出窗口；[reason] 注明夹取边界。
     * 调用方不得把本态解释为「偏移原本合法」。
     */
    data class Degraded(
        val interval: RowInterval,
        val reason: String,
        val window: WindowMount,
    ) : WindowMountResult

    /**
     * 数据不足 / 输入非法：总条目 ≤ 0、行高含 0 / 负 / 非有限值、数组长度不符、视口高 ≤ 0、
     * 预挂比例越界、速度或锚行参数非法；上层须先补数据再决策，不得猜默认位置兜底。
     */
    data class InsufficientData(val reason: String) : WindowMountResult
}
