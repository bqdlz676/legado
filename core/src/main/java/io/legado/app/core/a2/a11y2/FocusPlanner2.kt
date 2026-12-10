package io.legado.app.core.a2.a11y2

/** 焦点元素类型：与朗读角色对齐，规划层分组与文案前缀都按它取用。 */
enum class FocusKind2 {
    HEADING, PARAGRAPH, ANNOTATION, FOOTNOTE, IMAGE, ACTION, PAGER,
}

/**
 * 一个可聚焦元素的只读快照。
 *
 * @param id 元素稳定标识，规划与反查按它对齐
 * @param kind 元素类型，决定朗读角色前缀
 * @param col 版面列序，0 基
 * @param row 版面行序，0 基
 * @param text 朗读用文本；装饰元素可为空
 * @param decorative 是否纯装饰，纯装饰不进朗读序
 */
data class FocusElement2(
    val id: String,
    val kind: FocusKind2,
    val col: Int,
    val row: Int,
    val text: String,
    val decorative: Boolean = false,
)

/**
 * 朗读序中的一项：回指原元素定型后的朗读文案。
 *
 * @param originIndex 在规划前可读元素序列中的下标，供点字 / 落定反查对齐
 * @param element 来源元素快照
 * @param speech 拼装完成的朗读文案
 */
data class FocusItem2(
    val originIndex: Int,
    val element: FocusElement2,
    val speech: String,
)

/**
 * 规划结果三态：就绪有序 / 空输入 / 全装饰无可读项。
 *
 * 为什么用密封类：三态互斥，上层按分支消费，不会把「空」与「全装饰」混进同一兜底口径。
 */
sealed class FocusOrder2 {
    /** 就绪：定型后的朗读序列。 */
    data class Ready(val items: List<FocusItem2>) : FocusOrder2()

    /** 空输入：规划前未提供任何元素。 */
    object EmptyInput : FocusOrder2()

    /** 全装饰：提供了元素但都不可读，无可投递焦点。 */
    object AllDecorative : FocusOrder2()
}

/** 阅读方向：决定行列排序的主次键。 */
enum class ReadingAxis2 { HORIZONTAL, VERTICAL }

/** 夹取下标结果：夹后下标与请求是否本就越界。 */
data class ClampOutcome2(val index: Int?, val wasOutOfBounds: Boolean)

/**
 * 焦点序规划器：只做可读元素筛选、方向排序与当前项下标收口，不碰端口投递。
 *
 * 为什么排序键只取版面坐标：朗读序必须贴合视线移动方向；类型分组归 [FocusSpeech2]。
 */
object FocusPlanner2 {

    /**
     * 规划朗读焦点序。
     *
     * @param elements 待规划元素；装饰元素在筛选阶段剔除
     * @param axis 阅读方向，决定主次排序键
     * @return 三态规划结果；空输入与全装饰分别收口
     */
    fun plan(
        elements: List<FocusElement2>,
        axis: ReadingAxis2 = ReadingAxis2.VERTICAL,
    ): FocusOrder2 {
        if (elements.isEmpty()) return FocusOrder2.EmptyInput
        val readable = elements.filterNot { it.decorative }
        if (readable.isEmpty()) return FocusOrder2.AllDecorative

        // 先记下可读序列内原始下标，排序后回查点字 / 落定仍能对齐到原元素。
        val indexed = readable.mapIndexed { origin, element -> origin to element }
        val sorted = indexed.sortedWith { left, right -> comparator(axis).compare(left.second, right.second) }
        val items = sorted.map { (origin, element) ->
            FocusItem2(origin, element, FocusSpeech2.compose(element))
        }
        return FocusOrder2.Ready(items)
    }

    /** 越界收口：把请求下标夹到就绪序列合法区间；非就绪态返 null。 */
    fun clampIndex(order: FocusOrder2, index: Int): Int? = clampDetail(order, index).index

    /** 夹取明细：除夹后下标外，另告知请求是否本就越界，供上层播报边界。 */
    fun clampDetail(order: FocusOrder2, index: Int): ClampOutcome2 {
        val items = when (order) {
            is FocusOrder2.Ready -> order.items
            FocusOrder2.EmptyInput, FocusOrder2.AllDecorative -> return ClampOutcome2(null, false)
        }
        if (items.isEmpty()) return ClampOutcome2(null, false)
        val outOfBounds = index < 0 || index > items.lastIndex
        return ClampOutcome2(index.coerceIn(0, items.lastIndex), outOfBounds)
    }

    private fun comparator(axis: ReadingAxis2): Comparator<FocusElement2> =
        when (axis) {
            ReadingAxis2.VERTICAL -> compareBy({ it.row }, { it.col }, { it.id })
            ReadingAxis2.HORIZONTAL -> compareBy({ it.col }, { it.row }, { it.id })
        }
}
