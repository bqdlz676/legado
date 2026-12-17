package io.legado.app.help.place

/**
 * 世界地名内存索引（纯 JVM）。按 [WorldPlace.name] / [WorldPlace.nameZh] 双键建归一化索引，
 * 查询两表合流、按实体去重保序；归一化复用 [PlaceDirectory.normalize]，与 D3 目录键形一致。
 * 同名异地保留为多个候选，消歧排序仍归 [PlaceDirectory] / ChronoPlaces。
 */
class WorldPlacesIndex(places: List<WorldPlace>) {

    /** 全量在册条目（保序）。 */
    val all: List<WorldPlace> = places.toList()

    private val byName = HashMap<String, MutableList<WorldPlace>>()
    private val byNameZh = HashMap<String, MutableList<WorldPlace>>()

    init {
        places.forEach { p ->
            byName.getOrPut(PlaceDirectory.normalize(p.name)) { mutableListOf() }.add(p)
            byNameZh.getOrPut(PlaceDirectory.normalize(p.nameZh)) { mutableListOf() }.add(p)
        }
    }

    val size: Int get() = all.size

    /** 英名/汉名双键合流查询；查无返回空列表，不抛。 */
    fun find(raw: String): List<WorldPlace> {
        val key = PlaceDirectory.normalize(raw)
        if (key.isEmpty()) return emptyList()
        val hits = LinkedHashMap<String, WorldPlace>()
        byName[key]?.forEach { hits[identityKey(it)] = it }
        byNameZh[key]?.forEach { hits[identityKey(it)] = it }
        return hits.values.toList()
    }

    fun findByName(raw: String): List<WorldPlace> = byName[PlaceDirectory.normalize(raw)].orEmpty()

    fun findByNameZh(raw: String): List<WorldPlace> = byNameZh[PlaceDirectory.normalize(raw)].orEmpty()

    private fun identityKey(p: WorldPlace): String =
        "${p.name}|${p.nameZh}|${p.lon}|${p.lat}"
}
