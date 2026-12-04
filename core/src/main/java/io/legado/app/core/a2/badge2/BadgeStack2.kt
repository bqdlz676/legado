package io.legado.app.core.a2.badge2

/**
 * 一张书叠加后的角标栈：主角标 + 次级角标列表。
 *
 * @param primary 主角标；无任何可读状态时为 null
 * @param secondary 次级角标（出版维度等），按优先级降序
 */
data class BadgeStack2(
    val primary: Badge2?,
    val secondary: List<Badge2>,
) {
    /** 全部角标按主角标在前、次级在后展平；空栈返空表。 */
    fun all(): List<Badge2> =
        listOfNotNull(primary) + secondary

    /** 是否含次级叠加角标。 */
    fun isStacked(): Boolean = secondary.isNotEmpty()

    /** 主角标展示文案；空栈返空串，避免下游拆 null。 */
    fun primaryLabel(): String = primary?.label.orEmpty()

    companion object {
        /** 空栈：主角标 null、次级空表，避免下游对 null 拆字段。 */
        val Empty: BadgeStack2 = BadgeStack2(null, emptyList())
    }
}

/**
 * 角标叠加规则：阅读态居主角标位，出版维度作次级；同状态去重，次级按优先级降序。
 *
 * 为什么叠加与判定分离：判定只看单维输入，叠加要处理共存与排序，
 * 分开后新增一类叠加维度不动判定口径。
 */
object BadgeStacker2 {

    /**
     * 叠加阅读态与出版态。
     *
     * @param reading 阅读态判定结果
     * @param publishing 出版态判定结果，可空
     */
    fun stack(reading: BookState2?, publishing: BookState2?): BadgeStack2 {
        val primary = reading?.let { BadgeResolver2.badge(it) }
        val secondary = listOfNotNull(publishing)
            .filter { it != reading }
            .distinct()
            .sortedByDescending { it.priority }
            .map { BadgeResolver2.badge(it) }
        return BadgeStack2(primary, secondary)
    }

    /** 批量叠加多枚角标：主角标取最高优先级，其余入次级并去重。 */
    fun stackAll(states: List<BookState2>): BadgeStack2 {
        if (states.isEmpty()) return BadgeStack2.Empty
        val ordered = states.distinct().sortedByDescending { it.priority }
        val primary = BadgeResolver2.badge(ordered.first())
        val secondary = ordered.drop(1).map { BadgeResolver2.badge(it) }
        return BadgeStack2(primary, secondary)
    }
}
