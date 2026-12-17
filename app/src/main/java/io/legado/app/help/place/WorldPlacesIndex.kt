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
        val en = byName[key]
        val zh = byNameZh[key]
        // 性能：常见命中只在单侧表（纯英文名或纯汉名）——直接返回，不再建 LinkedHashMap
        // 并逐条拼 identityKey 字符串去重；只有两侧都命中时才走合流去重。
        if (en.isNullOrEmpty()) return singleSide(zh)
        if (zh.isNullOrEmpty()) return singleSide(en)
        val hits = LinkedHashMap<String, WorldPlace>()
        en.forEach { hits[identityKey(it)] = it }
        zh.forEach { hits[identityKey(it)] = it }
        return hits.values.toList()
    }

    fun findByName(raw: String): List<WorldPlace> = byName[PlaceDirectory.normalize(raw)].orEmpty()

    fun findByNameZh(raw: String): List<WorldPlace> = byNameZh[PlaceDirectory.normalize(raw)].orEmpty()

    /** 单侧表命中结果按实体去重保序（与合流口径一致）；空表返回空列表。 */
    private fun singleSide(list: List<WorldPlace>?): List<WorldPlace> {
        if (list.isNullOrEmpty()) return emptyList()
        if (list.size == 1) return list.toList()
        val seen = LinkedHashSet<String>(list.size * 2)
        val out = ArrayList<WorldPlace>(list.size)
        for (p in list) {
            if (seen.add(identityKey(p))) out.add(p)
        }
        return out
    }

    private fun identityKey(p: WorldPlace): String =
        "${p.name}|${p.nameZh}|${p.lon}|${p.lat}"
}
