package io.legado.app.core.host.bookdetail.compose

/**
 * 详情页段顺序策略：简介与阅读进度的先后两档。
 *
 * 为什么只调简介 / 进度的相对位置：书籍信息段恒居中，两档策略都不动它，
 * 避免顺序策略牵连信息段造成二次排版抖动。
 */
enum class DetailOrder {
    /** 简介排在阅读进度之前：先了解书，再看读到哪。 */
    INTRO_BEFORE_PROGRESS,

    /** 简介排在阅读进度之后：进度优先，简介兜底在后。 */
    INTRO_AFTER_PROGRESS,
    ;

    /**
     * 按策略重排段列表。
     *
     * 判据：
     * ① 按段标题摘出简介段、信息段、进度段；缺哪段不补不空段。
     * ② [INTRO_BEFORE_PROGRESS] → 简介、信息、进度。
     * ③ [INTRO_AFTER_PROGRESS] → 信息、进度、简介。
     * ④ 标题不在三类内的段原样附在末尾，不丢段。
     */
    fun place(sections: List<DetailSection>): List<DetailSection> {
        val intro = sections.firstOrNull { it.title == DetailSection.TITLE_INTRO }
        val info = sections.firstOrNull { it.title == DetailSection.TITLE_INFO }
        val progress = sections.firstOrNull { it.title == DetailSection.TITLE_PROGRESS }
        val rest = sections.filter {
            it.title != DetailSection.TITLE_INTRO &&
                it.title != DetailSection.TITLE_INFO &&
                it.title != DetailSection.TITLE_PROGRESS
        }
        val ordered = when (this) {
            INTRO_BEFORE_PROGRESS -> listOfNotNull(intro, info, progress)
            INTRO_AFTER_PROGRESS -> listOfNotNull(info, progress, intro)
        }
        return ordered + rest
    }
}
