package io.legado.app.core.astro.deity

/**
 * 神祇 ↔ 星官对应反查：在条目表上建两张只读索引。
 *
 * 口径：对应关系只取自条目自带的 [Deity.asterismId]；本表不读星官表、不据神祇名与星官名
 * 做同名猜配。无对应关系时返空表 / null，绝不编造星官归属。
 */
class DeityAsterism(deities: List<Deity>) {
    private val byAsterism: Map<String, List<Deity>> =
        deities.filter { it.asterismId != null }
            .groupBy { it.asterismId!! }
    private val deityToAsterism: Map<String, String> =
        deities.mapNotNull { d -> d.asterismId?.let { d.id to it } }.toMap()

    /** 挂在某星官下的全部神祇；该星官无对应神祇返空表。 */
    fun byAsterism(asterismId: String): List<Deity> =
        byAsterism[asterismId].orEmpty()

    /** 某神祇对应的星官键；未对应返 null，不就近猜测。 */
    fun asterismOf(deityId: String): String? =
        deityToAsterism[deityId]
}
