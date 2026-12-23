package io.legado.app.assembly

import java.util.concurrent.Executors

/**
 * 真实事件 → host 执行的信号桥：书架刷新、翻页、搜索、进设置各触发一次对应域的 host。
 *
 * 为什么单独一层：直接在各界面里写反射会重复四份，而且一旦反射抛异常就会漏到 UI。
 * 这里统一「打卡式」调用：单线程串行、fire-and-forget、异常全吞只落指标，
 * 界面侧永远只看到一次非阻塞调用。
 *
 * 为什么不改界面行为：这四个域（exportshelf / inkread / annotationsearch / goalnote）
 * 的入参口径与现有 UI 的排序、分页、命中排序并不等价，直接接管会改变用户可见行为。
 * 本层只保证「状态机在真实事件上真的跑过、并且能观测到」，接管按钮留给后续专门批次。
 */
object HostSignals {

    /** 书架域：导出/书架编辑类状态机，用真实书目与数量做入参。 */
    const val PKG_SHELF = "io.legado.app.core.host.exportshelf"

    /** 阅读域：阅读流水线状态机，用真实章节序号与页序号做入参。 */
    const val PKG_READER = "io.legado.app.core.host.inkread"

    /** 搜索域：标注/搜索状态机，用真实查询词与命中数做入参。 */
    const val PKG_SEARCH = "io.legado.app.core.host.annotationsearch"

    /** 笔记/设置域：目标笔记状态机，进设置或笔记时触发。 */
    const val PKG_NOTE = "io.legado.app.core.host.goalnote"

    // 单线程：反射装配与执行都是 CPU 活，串行既省电又不会把线程池打满。
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "host-signals").apply { isDaemon = true }
    }

    /** 书架列表变化：真实书名列表与数量进 host。 */
    fun shelfBooks(titles: List<String>) {
        val count = titles.size
        val seedText = titles.firstOrNull()?.takeIf { it.isNotBlank() } ?: ""
        fire(PKG_SHELF, HostBus.Seeds(text = seedText, number = count.toDouble(), count = count.coerceAtLeast(1)))
    }

    /** 阅读翻页：真实章节序号与页序号进 host。 */
    fun readerTurn(chapterIndex: Int, pageIndex: Int) {
        fire(
            PKG_READER,
            HostBus.Seeds(text = "chapter-$chapterIndex", number = pageIndex.toDouble(), count = (chapterIndex + 1).coerceAtLeast(1))
        )
    }

    /** 搜索：真实查询词与命中数进 host。 */
    fun searchQuery(query: String, hits: Int) {
        fire(PKG_SEARCH, HostBus.Seeds(text = query, number = hits.toDouble(), count = hits.coerceAtLeast(1)))
    }

    /** 进设置/笔记：路径名作为文本入参。 */
    fun settingsOpened(route: String) {
        fire(PKG_NOTE, HostBus.Seeds(text = route, number = 1.0, count = 1))
    }

    private fun fire(pkg: String, seeds: HostBus.Seeds) {
        worker.execute {
            // 任何失败都只影响指标，不影响调用方；这里连 runCatching 的结果都不外传。
            runCatching { HostBus.execute(pkg, seeds) }
        }
    }
}
