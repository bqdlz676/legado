package io.legado.app.port

/**
 * [io.legado.app.core.port.FactionSettlePort] 调用方改造点登记（FU-228）。
 *
 * 口径（R3）：本件不改既有文件，只登记「当前直连势力多边形 / 角色裁决、日后应改走端口」的
 * 位置，供主控逐路径复核（R7）。登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 * 验收（R4）：接线完成后调用方目录 grep 不到适配器类名与旧势力件名；消费方只经端口取回执。
 */
object FactionSettlePortCallSite {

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
            location = "app/src/main/java/io/legado/app/ui/map/globe/replay/campaign/CampaignSide.kt:7",
            consumes = "io.legado.app.core.port.FactionSettlePort",
            legacyConcrete = "CampaignSide(id, name)",
            note = "战役一方登记；阵营 id 与名称是结算回执的归属口径。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/map/globe/replay/FactionPalette.kt:43",
            consumes = "io.legado.app.core.port.FactionSettlePort",
            legacyConcrete = "FactionPalette.tokenOf(factionId)",
            note = "阵营配色 token；结算回执不掺色值，配色归既有 token 表。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/map/sandbox/PowerSector.kt:19",
            consumes = "io.legado.app.core.port.FactionSettlePort",
            legacyConcrete = "PowerPolygon(id, name, role, fromYear, toYear, pts)",
            note = "势力多边形；结算前后领地 / 强弱指标对照以本件字段为口径。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/map/crossing/model/Enums.kt:209",
            consumes = "io.legado.app.core.port.FactionSettlePort",
            legacyConcrete = "FactionRole / FactionRole.fromSideIds(...)",
            note = "阵营角色裁决；角色口径不复制第二套，结算回执只带指标变更。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/map/crossing/engine/CampaignController.kt:204",
            consumes = "io.legado.app.core.port.FactionSettlePort",
            legacyConcrete = "FactionRole.fromSideIds(def.sideId, ownSideId, allySides)",
            note = "战役控制器内角色裁决调用点；日后改经端口取阵营结算结论。",
        ),
    )
}
