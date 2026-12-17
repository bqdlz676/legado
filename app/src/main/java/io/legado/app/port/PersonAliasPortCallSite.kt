package io.legado.app.port

/**
 * [io.legado.app.core.port.PersonAliasPort] 调用方改造点登记。
 *
 * 本件不改既有文件，只登记未来接线位置、消费端口与改造前直连的具体件，供主控逐路径
 * 复核（R7）。验收口径（R4）：接线完成后，调用方目录 `grep` 不到适配器类与旧解析件
 * 类名；消费方只经 [PersonAliasPort] 这一入口拿人物引用。
 */
object PersonAliasPortCallSite {

    /** 一条调用点登记。 */
    data class Site(
        val location: String,
        val consumes: String,
        val legacyConcrete: String,
        val note: String,
    )

    /** 本端口待接线调用点清单；覆盖此前六处直连解析入口（Q-710 零调用收口）。 */
    val sites: List<Site> = listOf(
        Site(
            location = "阅读页人名点击一级解析（待接线）",
            consumes = "io.legado.app.core.port.PersonAliasPort",
            legacyConcrete = "NameResolver.matchAt / personAt",
            note = "人名优先于地名；匹配不到回落到空清单，不在调用方兜底猜名。",
        ),
        Site(
            location = "气泡链人物档案解析（待接线）",
            consumes = "io.legado.app.core.port.PersonAliasPort",
            legacyConcrete = "PersonProvider.anchorCandidates / ContextAnchor.personProvider",
            note = "归一人物引用由本端口出；消歧仍归 Disambiguator，调用方不另做归并。",
        ),
        Site(
            location = "人物目录候选查询（待接线）",
            consumes = "io.legado.app.core.port.PersonAliasPort",
            legacyConcrete = "PersonDirectory.candidatesOf",
            note = "同名多人全部保留；别名顺序稳定返回，不重排。",
        ),
    )
}
