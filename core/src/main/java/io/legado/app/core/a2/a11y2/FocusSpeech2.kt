package io.legado.app.core.a2.a11y2

/**
 * 按朗读角色归组后的一组焦点项。
 *
 * @param kind 组内元素类型；同组只含同一角色
 * @param items 组内条目，坐标升序
 */
data class FocusGroup2(val kind: FocusKind2, val items: List<FocusElement2>)

/**
 * 朗读文案拼装与角色分组：按元素类型补前缀，再接元素文本。
 *
 * 为什么前缀收口在本层：朗读话术属于内核口径，展示层与端口适配器不应各自拼前缀，
 * 避免同一元素在不同出口报出不一致话术。
 */
object FocusSpeech2 {

    /** 角色固定播报次序：标题领起，正文承后，批注脚注随正文，媒体与操作收尾。 */
    private val broadcastOrder: List<FocusKind2> = listOf(
        FocusKind2.HEADING,
        FocusKind2.PARAGRAPH,
        FocusKind2.ANNOTATION,
        FocusKind2.FOOTNOTE,
        FocusKind2.IMAGE,
        FocusKind2.ACTION,
        FocusKind2.PAGER,
    )

    /**
     * 拼一条朗读文案。
     *
     * 文本为空白时给兜底占位，不向上层吐空串；空串在屏幕阅读器上会被跳过。
     */
    fun compose(element: FocusElement2): String {
        val prefix = when (element.kind) {
            FocusKind2.HEADING -> "标题"
            FocusKind2.PARAGRAPH -> "正文"
            FocusKind2.ANNOTATION -> "批注"
            FocusKind2.FOOTNOTE -> "脚注"
            FocusKind2.IMAGE -> "图片"
            FocusKind2.ACTION -> "操作"
            FocusKind2.PAGER -> "翻页"
        }
        val body = element.text.ifBlank { "（无文本）" }
        return "$prefix：$body"
    }

    /** 带序号文案：进入长序先报「第 N 项」，序号 0 基转 1 基。 */
    fun composeWithOrdinal(element: FocusElement2, ordinal: Int): String =
        "第 ${ordinal + 1} 项 · ${compose(element)}"

    /**
     * 把可读元素按角色归组，组间按 [broadcastOrder] 固定次序，组内按坐标升序。
     * 装饰元素在归组前剔除；空组不出现。
     */
    fun group(elements: List<FocusElement2>, axis: ReadingAxis2): List<FocusGroup2> {
        val readable = elements.filterNot { it.decorative }
        return broadcastOrder.mapNotNull { kind ->
            val inGroup = readable.filter { it.kind == kind }.sortedWith(comparator(axis))
            if (inGroup.isEmpty()) null else FocusGroup2(kind, inGroup)
        }
    }

    /** 拼一组的播报引导语：先报组角色与条数，便于听读预判本组规模。 */
    fun groupSpeech(group: FocusGroup2): String {
        val label = when (group.kind) {
            FocusKind2.HEADING -> "标题组"
            FocusKind2.PARAGRAPH -> "正文组"
            FocusKind2.ANNOTATION -> "批注组"
            FocusKind2.FOOTNOTE -> "脚注组"
            FocusKind2.IMAGE -> "图片组"
            FocusKind2.ACTION -> "操作组"
            FocusKind2.PAGER -> "翻页组"
        }
        return "$label，共 ${group.items.size} 项"
    }

    private fun comparator(axis: ReadingAxis2): Comparator<FocusElement2> =
        when (axis) {
            ReadingAxis2.VERTICAL -> compareBy({ it.row }, { it.col }, { it.id })
            ReadingAxis2.HORIZONTAL -> compareBy({ it.col }, { it.row }, { it.id })
        }
}
