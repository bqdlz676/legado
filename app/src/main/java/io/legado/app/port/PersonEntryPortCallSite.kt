package io.legado.app.port

/**
 * [io.legado.app.core.port.PersonEntryPort] 调用方改造点登记（FU-264）。
 *
 * 本件不改既有文件，只登记未来接线位置、消费端口与改造前直连的具体件，供主控逐路径复核
 * （R7）。验收口径（R4）：接线完成后，调用方目录 `grep` 不到适配器类名与旧直连档案类名；
 * 消费方只经端口取入口决策，歧义 / 同名多人先走列表分支，不默认进首条详情。
 *
 * 清单来源：2026-12-05 基线 `grep -n "PersonDetailActivity::class.java\\|candidatesOf"
 * app/src/main/java --include=*.kt`；条目路径相对仓库根，行号为基线命中行。
 */
object PersonEntryPortCallSite {

    /** 一条调用点登记。 */
    data class Site(
        val location: String,
        val consumes: String,
        val legacyConcrete: String,
        val note: String,
    )

    /** 本端口待接线调用点清单。 */
    val sites: List<Site> = listOf(
        Site(
            location = "app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt:129",
            consumes = "io.legado.app.core.port.PersonEntryPort",
            legacyConcrete = "InkRoute.Person -> PersonDetailActivity Intent",
            note = "现状人物动作直拉详情；ambiguous / 多人时必须先列候选，列表分支无先例槽位（TODO(R3)）。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:72",
            consumes = "io.legado.app.core.port.PersonEntryPort",
            legacyConcrete = "PersonDirectory.candidatesOf(raw)",
            note = "同名候选目录；端口分组结论桥 NameGroupPort(FU-121)，候选全量保留不截断。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/main/RelationActivity.kt:204",
            consumes = "io.legado.app.core.port.PersonEntryPort",
            legacyConcrete = "Intent(PersonDetailActivity) + profileOf(node.name).personId",
            note = "关系图节点按单 profileOf 直跳详情；同名未消歧时应改走列表分支。",
        ),
        Site(
            location = "app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt:602",
            consumes = "io.legado.app.core.port.PersonEntryPort",
            legacyConcrete = "同 Activity Intent(name, personId) 列表行进详情",
            note = "列表行进详情的既有通道；DETAIL 分支生卒经 PersonLifePort(FU-119) 取，无载为 null。",
        ),
    )
}
