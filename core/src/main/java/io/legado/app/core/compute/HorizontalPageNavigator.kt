package io.legado.app.core.compute

/**
 * 横排翻页导航器（纯 JVM 内核，零 Android 依赖）。
 *
 * 为什么存在：[HorizontalPaginationPlan] 只给出章内页表与字符区间，翻页手势 / 动画链路需要一个
 * 持有「当前页序号 + 按页表相邻项取页」状态的对象；此前编排结果绑定到 delegate 后无人消费，
 * 翻页仍走旧 pageFactory。本件把页表消费与序号状态收口在纯内核：章内翻页取相邻 [PlanPage]，
 * 章首 / 章末边界返回 null，由壳层交跨章链路；重绑非横排 / 空章时清空页表与序号，禁残留上一章页码。
 *
 * 边界口径：
 * - 绑定 [HorizontalPaginationPlan.PlanResult.Horizontal] 才持有页表，序号回到首页；
 * - 绑定 [HorizontalPaginationPlan.PlanResult.NonHorizontal] /
 *   [HorizontalPaginationPlan.PlanResult.EmptyChapter] / null 时页表清空，
 *   [canPrev] [canNext] 均为 false；
 * - 边界翻页返回 null 且不改动序号，不允许越界前进 / 回退。
 */
class HorizontalPageNavigator {

    private var pages: List<HorizontalPaginationPlan.PlanPage> = emptyList()
    private var index: Int = 0

    /** 是否持有可翻的横排页表。 */
    val isHorizontal: Boolean get() = pages.isNotEmpty()

    /** 页表页数；非横排 / 空章为 0。 */
    val pageCount: Int get() = pages.size

    /** 当前页序号；无页表时为 -1。 */
    val currentIndex: Int get() = if (pages.isEmpty()) -1 else index

    /**
     * 回绑编排结果：横排取页表并回到首页；其余态清空页表与序号，
     * 避免横竖切换或换章后沿用上一章页码造成串页。
     */
    fun bind(result: HorizontalPaginationPlan.PlanResult?) {
        when (result) {
            is HorizontalPaginationPlan.PlanResult.Horizontal -> {
                pages = result.pages
                index = 0
            }

            else -> {
                pages = emptyList()
                index = 0
            }
        }
    }

    /** 当前页；无页表返回 null。 */
    fun current(): HorizontalPaginationPlan.PlanPage? = pages.getOrNull(index)

    /** 是否可向前翻页。 */
    fun canPrev(): Boolean = pages.isNotEmpty() && index > 0

    /** 是否可向后翻页。 */
    fun canNext(): Boolean = pages.isNotEmpty() && index < pages.lastIndex

    /** 翻到上一页；已是首页返回 null，序号不动，交由壳层加载上一章。 */
    fun prev(): HorizontalPaginationPlan.PlanPage? {
        if (!canPrev()) return null
        index--
        return current()
    }

    /** 翻到下一页；已是末页返回 null，序号不动，交由壳层加载下一章。 */
    fun next(): HorizontalPaginationPlan.PlanPage? {
        if (!canNext()) return null
        index++
        return current()
    }

    /**
     * 取页在平铺正文流上的文本切片；区间越界按正文长度收口，不抛越界异常。
     * 拼接口径与 [HorizontalPaginationPlan] 的平铺流一致：段落原文直接相连，不插换行占位。
     */
    fun sliceText(body: String, page: HorizontalPaginationPlan.PlanPage): String {
        val end = page.endOffset.coerceIn(0, body.length)
        val start = page.startOffset.coerceIn(0, end)
        return body.substring(start, end)
    }
}
