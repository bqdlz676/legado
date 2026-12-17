package io.legado.app.port

/**
 * [io.legado.app.core.port.PersonLifePort] 调用方改造点登记（FU-119）。
 *
 * 口径（R3）：本件不改既有文件，只登记「当前直连档案生卒查询、日后应改走端口」的位置，
 * 供主控逐路径复核（R7）。登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 * 验收（R4）：接线完成后调用方目录 grep 不到适配器类名与旧档案查询件名；消费方只经端口取生卒。
 */
object PersonLifePortCallSite {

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
            location = "app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt:104",
            consumes = "io.legado.app.core.port.PersonLifePort",
            legacyConcrete = "PersonProfile.lifeSpan(name) / PersonProfile.birthYear / deathYear",
            note = "人物卡生卒展示；任一年份无载对应位置为 null，页面如实标「?」，不补约数。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/help/chrono/Chronology.kt:318",
            consumes = "io.legado.app.core.port.PersonLifePort",
            legacyConcrete = "PersonProfile.lifeSpan(name)",
            note = "上下文年份命中生卒区间的在位标注；无生卒返回 null，不猜区间。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/help/person/graph/PersonGraphExtractor.kt:187",
            consumes = "io.legado.app.core.port.PersonLifePort",
            legacyConcrete = "PersonProfile.lifeSpan(name)",
            note = "关系图节点生卒格式化；区间口径与 FU-120 起讫区间共用。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:67",
            consumes = "io.legado.app.core.port.PersonLifePort",
            legacyConcrete = "PersonDirectory.lifeSpan(raw)",
            note = "档案目录生卒对查询；端口装配的 lambda 最终桥到此处，返回口径保持 Pair(birth, death)。",
        ),
    )
}
