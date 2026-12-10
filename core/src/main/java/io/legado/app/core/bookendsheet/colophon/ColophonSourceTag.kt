package io.legado.app.core.bookendsheet.colophon

object ColophonSourceTag {

    // 来源别名表：展示名归一到内部短标签；未知来源回 custom，避免脏字符串直接上流。
    private val ALIASES = mapOf(
        "local file" to "local",
        "local" to "local",
        "web" to "web",
        "online" to "web",
        "network" to "web",
        "source" to "source",
        "custom" to "custom"
    )

    // 未知来源的兜底标签：与别名表分离，便于上层统计非标准来源。
    private const val FALLBACK = "custom"

    /** 归一化来源标签：去首尾空白、转小写后查别名表，未命中回 custom。 */
    fun tag(raw: String): String {
        val normalized = raw.trim().lowercase()
        return ALIASES[normalized] ?: FALLBACK
    }
}
