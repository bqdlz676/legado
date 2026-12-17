package io.legado.app.port

/**
 * [io.legado.app.core.port.NameGroupPort] 调用方改造点登记。
 *
 * 本件不改既有文件，只登记未来接线位置、消费端口与改造前直连的具体件，供主控逐路径
 * 复核（R7）。验收口径（R4）：接线完成后，调用方目录 `grep` 不到适配器类与旧消歧件
 * 类名；消费方只认 [NameGroupPort]，不确定时先展示候选列表，不默认进首条详情。
 */
object NameGroupPortCallSite {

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
            location = "书详情页人物入口同名列表（待接线）",
            consumes = "io.legado.app.core.port.NameGroupPort",
            legacyConcrete = "Disambiguator.Result / AmbiguityPolicy",
            note = "ambiguous=true 时必须先列全部同名候选；禁止静默取第一个进详情。",
        ),
        Site(
            location = "阅读页同名气泡切换（待接线）",
            consumes = "io.legado.app.core.port.NameGroupPort",
            legacyConcrete = "PersonCandidate / PersonDirectory",
            note = "候选顺序稳定；唯一归属与无候选都标 ambiguous=false。",
        ),
    )
}
