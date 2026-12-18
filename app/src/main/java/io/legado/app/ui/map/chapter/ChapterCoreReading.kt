package io.legado.app.ui.map.chapter

/**
 * 核心阅读状态容器。
 *
 * 隔离口径：章节包挂载表与本容器是两个互不共享的可变容器。卸载包只动挂载表，
 * 从不读写本容器；宿主侧据此证明「卸载不影响核心阅读」——翻页、章节进度、阅读入口的
 * 可用性都不随任何剧本包的挂载 / 卸载改变。
 *
 * 为什么独立成件而不是塞进 Host：让核心阅读状态不经过包挂载状态机，
 * 包层的任何失败回滚都拿不到、也改不到阅读入口的可变字段。
 */
class ChapterCoreReadingState(initialChapter: String? = null) {

    private var currentChapter: String? = initialChapter
    private var available: Boolean = true

    /** 核心阅读是否可用：卸载任何剧本包后仍应为 true。 */
    fun readingAvailable(): Boolean = available

    /** 当前阅读章节 id；未进入章节返回 null。 */
    fun currentChapterId(): String? = currentChapter

    /** 进入一章：阅读入口置为可用。阅读侧调用，包挂载层不调用。 */
    fun enterChapter(chapter: String) {
        currentChapter = chapter
        available = true
    }

    /** 标记阅读不可用；仅阅读侧异常路径调用，包层卸载不触发。 */
    fun markUnavailable() {
        available = false
    }
}
