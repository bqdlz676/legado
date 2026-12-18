package io.legado.app.ui.map.sandbox

/**
 * 名著书景目录（纯 JVM）：bookKey ↔ 书名 的唯一登记表。
 *
 * 为什么独立成表：沙盘壳、舆图入口、阅读页后续书景入口都要回答「这本书对应哪份书景资产」，
 * 三处各写一份 when 就会漂移；本表只做静态登记与归一，不读 assets、不碰 Android，单测可直接断言。
 *
 * 登记不等于完成度：四部书共用 [SandboxSkeleton] 的 schemaVersion 1 资产，
 * 其中西游记的资源与事件覆盖由 `LiteratureBookCatalogTest` 盯口，未覆盖到的人物/地点会判红。
 */
data class LiteratureBook(val key: String, val title: String) {
    /** 场景资产相对 assets 的路径（与 [LiteratureSceneAdapter.sceneAssetPath] 同源）。 */
    val assetPath: String get() = LiteratureSceneAdapter.sceneAssetPath(key)
}

object LiteratureBookCatalog {

    const val KEY_HONGLOU: String = "honglou"
    const val KEY_XIYOU: String = "xiyou"
    const val KEY_SANGUO: String = "sanguo"
    const val KEY_SHUJHU: String = "shuihu"

    /** 登记顺序即沙盘顶栏书景 chip 顺序：红楼起家，西游接棒。 */
    val ALL: List<LiteratureBook> = listOf(
        LiteratureBook(KEY_HONGLOU, "红楼梦"),
        LiteratureBook(KEY_XIYOU, "西游记"),
        LiteratureBook(KEY_SANGUO, "三国演义"),
        LiteratureBook(KEY_SHUJHU, "水浒传"),
    )

    /** 按 key 查书（容忍空白与大小写）；未登记返回 null。 */
    fun byKey(key: String?): LiteratureBook? {
        val k = key?.trim()?.lowercase() ?: return null
        if (k.isEmpty()) return null
        return ALL.firstOrNull { it.key == k }
    }

    /**
     * 书名反查 key：容忍书名号与后缀（如「《西游记》」「西游记·上」「西游记（明）吴承恩」）。
     * 完全相等优先于前缀匹配，避免短书名误吞长书名。
     */
    fun keyForTitle(title: String?): String? {
        val raw = title?.trim() ?: return null
        if (raw.isEmpty()) return null
        val cleaned = raw.removeSurrounding("《", "》").trim()
        if (cleaned.isEmpty()) return null
        return ALL.firstOrNull { it.title == cleaned }?.key
            ?: ALL.firstOrNull { cleaned.startsWith(it.title) }?.key
    }

    /**
     * 入口归一：bookKey 既接受 key（xiyou / XIYOU），也接受书名（西游记 / 《西游记》）。
     * 未登记 / 空 / null 一律返回 null，由调用方回落默认书景，不把脏值带进壳。
     */
    fun normalizeKey(raw: String?): String? = byKey(raw)?.key ?: keyForTitle(raw)
}
