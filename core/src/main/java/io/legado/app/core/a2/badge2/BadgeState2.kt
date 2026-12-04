package io.legado.app.core.a2.badge2

/**
 * 书籍阅读状态：未读 / 在读 / 已读，另加连载 / 完结两个出版维度。
 *
 * 为什么连载与完结单列：它们与阅读进度正交——一本在读的书可以同时连载；
 * 主角标取阅读态，出版维度作为次级叠加，不互相覆盖。
 *
 * @param label 中文角色名，供朗读与展示取用
 * @param priority 叠加优先级，数值大者在主角标位
 */
enum class BookState2(val label: String, val priority: Int) {
    UNREAD("未读", 0),
    READING("在读", 1),
    READ("已读", 2),
    SERIALIZING("连载", 3),
    COMPLETED("完结", 4),
}

/**
 * 一枚角标的只读快照：状态定型后的展示标签。
 *
 * @param state 角标对应状态
 * @param label 定型后的展示文案
 */
data class Badge2(val state: BookState2, val label: String)

/**
 * 阅读状态判定器：按进度与出版状态归到主角标状态。
 *
 * 为什么判定收口在本层：进度边界（0、1、越界夹取）只此一处实现，
 * 避免不同出口把「读到一半」判成不同状态。
 */
object BadgeResolver2 {

    /**
     * 按阅读进度判定阅读态。
     *
     * @param progress 阅读进度，约定 [0,1]；越界先夹取再判，不抛
     * @return 未读 / 在读 / 已读；连载完结不在本判定内，归叠加层
     */
    fun resolveReading(progress: Double): BookState2 {
        val clamped = progress.coerceIn(0.0, 1.0)
        return when {
            clamped <= 0.0 -> BookState2.UNREAD
            clamped >= 1.0 -> BookState2.READ
            else -> BookState2.READING
        }
    }

    /**
     * 按出版标记判定出版维度；连载优先于完结，二者同真时取连载。
     */
    fun resolvePublishing(serializing: Boolean, completed: Boolean): BookState2? =
        when {
            serializing -> BookState2.SERIALIZING
            completed -> BookState2.COMPLETED
            else -> null
        }

    /** 由状态生成角标；标签直接取状态中文名。 */
    fun badge(state: BookState2): Badge2 = Badge2(state, state.label)

    /** 批量生成角标；保持入参顺序。 */
    fun badges(states: List<BookState2>): List<Badge2> = states.map { badge(it) }

    /** 出版维度是否可与阅读态叠加；阅读态彼此互斥，出版态可居次级。 */
    fun isOverlayable(state: BookState2): Boolean =
        state == BookState2.SERIALIZING || state == BookState2.COMPLETED
}
