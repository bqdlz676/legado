package io.legado.app.core.prefetch.cursor

/** 翻页方向枚举：正向/反向/双向混合，供预取窗口决定向前还是向后铺章 */
enum class Direction {
    /** 向后续章节翻页，预取方向为 ahead */
    FORWARD,

    /** 向先前章节翻页，预取方向为 behind */
    BACKWARD,

    /** 方向不明或来回切换，前后都铺最稳妥 */
    BOTH
}
