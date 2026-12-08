package io.legado.app.help.config

import android.content.Context.MODE_PRIVATE
import androidx.core.content.edit
import io.legado.app.data.appDb
import splitties.init.appCtx

object SourceConfig {
    private val sp = appCtx.getSharedPreferences("SourceConfig", MODE_PRIVATE)
    /**
     * 写单条评分；origin 累计分按新旧差额叠加，单条值直接覆盖。
     * 为什么走差额：重复改评不重复累加，累计分反映当前评分而非投票次数。
     */
    fun setBookScore(origin: String, name: String, author: String, score: Int) {
        sp.edit {
            val preScore = getBookScore(origin, name, author)
            var newScore = score
            if (preScore != 0) {
                newScore = score - preScore
            }

            putInt(origin, getSourceScore(origin) + newScore)

            putInt("${origin}_${name}_${author}", score)
        }
    }

    /** 按书名+作者复合键取单条评分，缺省 0；同人异书靠作者与书名区分。 */
    fun getBookScore(origin: String, name: String, author: String): Int {
        return sp.getInt("${origin}_${name}_${author}", 0)
    }

    /** 取 origin 维度累计分；与单条评分分键存放，避免累计值被单条覆盖。 */
    fun getSourceScore(origin: String): Int {
        return sp.getInt(origin, 0)
    }


    fun removeSource(origin: String) {
        removeSources(listOf(origin))
    }

    /**
     * 批量删源配置；只删该源精确及派生键，仍在册/备份等受保护源的键不动。
     * 为什么带受保护清单：相邻源 URL 互为前缀或派生时，不能把别人的配置一起清掉。
     */
    fun removeSources(origins: Collection<String>) {
        if (origins.isEmpty()) return
        val protectedOrigins = appDb.bookSourceDao.allPart.map { it.bookSourceUrl }
        sourceConfigKeysToRemove(sp.all.keys, origins, protectedOrigins).let {
            sp.edit {
                it.forEach {
                    remove(it)
                }
            }
        }
    }


}

/** 判断某配置键是否归属某个待删源；供清理前置单键判定。 */
internal fun belongsToSource(
    key: String,
    origin: String,
    protectedOrigins: Collection<String>,
): Boolean = key in sourceConfigKeysToRemove(
    listOf(key),
    listOf(origin),
    protectedOrigins,
)

/**
     * 一次扫全部键算出待删集合；重叠在册源的设置保留。
     * 为什么先合已知源：被删源与受保护源都算已知归属，只把归属被删源的键挑出，避免误删相邻源配置。
     */
internal fun sourceConfigKeysToRemove(
    keys: Collection<String>,
    removedOrigins: Collection<String>,
    protectedOrigins: Collection<String>,
): Set<String> {
    val removed = removedOrigins.toHashSet()
    val knownOrigins = protectedOrigins.toHashSet().apply { addAll(removed) }
    return keys.filterTo(HashSet()) { sourceOwner(it, knownOrigins) in removed }
}

private fun sourceOwner(key: String, origins: Set<String>): String? {
    if (key in origins) return key
    var separator = key.lastIndexOf('_')
    while (separator >= 0) {
        key.substring(0, separator).takeIf { it in origins }?.let { return it }
        separator = key.lastIndexOf('_', separator - 1)
    }
    return null
}
