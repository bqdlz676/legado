package io.legado.app.port

/**
 * [io.legado.app.core.port.AppearanceStore2Port] 调用方改造点登记（FU-122）。
 *
 * 口径（R3）：本件不改既有文件，只登记「当前直连既有出场持久化件、日后应改走端口」的位置，
 * 供主控逐路径复核（R7）。登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 * 验收（R4）：接线完成后调用方目录 grep 不到适配器类名与旧出场表类名；消费方只经端口存取出场表。
 */
object AppearanceStore2CallSite {

    /** 一条待改造点。 */
    data class Site(
        val location: String,
        val consumes: String,
        val legacyConcrete: String,
        val note: String,
    )

    /** 待接线调用点清单。 */
    val sites: List<Site> = listOf(
        Site(
            location = "app/src/main/java/io/legado/app/ui/book/read/ink/AppearanceStore.kt:31",
            consumes = "io.legado.app.core.port.AppearanceStore2Port",
            legacyConcrete = "AppearanceStore.restore(context) / PersonDirectory.restoreAppearances(file)",
            note = "进入阅读上下文回填出场表；文件不存在 / 读失败保持空表，不抛。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/book/read/ink/AppearanceStore.kt:36",
            consumes = "io.legado.app.core.port.AppearanceStore2Port",
            legacyConcrete = "AppearanceStore.persist(context) / PersonDirectory.persistAppearances(file)",
            note = "离开阅读上下文压实全量写主表；IO 异常静默兜底，不阻塞退出链路。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/book/read/ink/AppearanceStore.kt:52",
            consumes = "io.legado.app.core.port.AppearanceStore2Port",
            legacyConcrete = "AppearanceStore.record(personId, bookId, chapterId, order, chapterTitle, line)",
            note = "只登记已命中档案的记录；同书同章覆盖语义归既有出场表层，本层不另写去重表。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/help/person/AppearanceTable.kt:324",
            consumes = "io.legado.app.core.port.AppearanceStore2Port",
            legacyConcrete = "AppearanceTable.recordAppearance(record)",
            note = "单条出场登记；端口装配的 lambda 最终桥到此处，记录结构沿用既有 AppearanceRecord。",
        ),
    )
}
