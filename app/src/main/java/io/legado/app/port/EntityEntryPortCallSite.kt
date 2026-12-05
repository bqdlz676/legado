package io.legado.app.port

/**
 * [io.legado.app.core.port.EntityEntryPort] 调用方改造点登记（FU-266）。
 *
 * 本件不改既有文件，只登记未来接线位置、消费端口与改造前直连的具体件，供主控逐路径复核
 * （R7）。验收口径（R4）：接线完成后，调用方目录 `grep` 不到适配器类名与旧直连 Provider
 * 类名；消费方只经端口取入口决策，缺释义时入口仍可点，详情显式显示「释义缺失」。
 *
 * 清单来源：2026-12-05 基线 `grep -n "OpenArtifact\\|onClick"
 * app/src/main/java/io/legado/app/ui --include=*.kt`；条目路径相对仓库根，行号为基线命中行。
 */
object EntityEntryPortCallSite {

    /** 一条调用点登记。 */
    data class Site(
        val location: String,
        val consumes: String,
        val legacyConcrete: String,
        val note: String,
    )

    /** 本端口待接线调用点清单；按阅读页动作分发 → 名物行卡顺序登记。 */
    val sites: List<Site> = listOf(
        Site(
            location = "app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt:79",
            consumes = "io.legado.app.core.port.EntityEntryPort",
            legacyConcrete = "Action.OpenArtifact -> null（名物动作无消费方路由，chip 置灰）",
            note = "现状未接通即置灰；接线后缺释义也保留可点，详情出「释义缺失」占位，禁回退为禁用入口。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/card/EntityRowCard.kt:50",
            consumes = "io.legado.app.core.port.EntityEntryPort",
            legacyConcrete = "EntityRowCard(onClick) 宿主拉起半屏 Sheet 展开完整描述",
            note = "名物行卡点击回调；释义经 FU-127 EntityProvider.query 桥接，查无走缺释义态而非禁用态。",
        ),
    )
}
