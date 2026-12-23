package io.legado.app.core.topics

/**
 * FU-402 名物目录与索引（Compute，纯 JVM，确定性，零平台依赖；不读盘、不联网、不取时钟随机）。
 *
 * 〔干什么〕定义名物条目（类别 / 正名 / 别名 / 释义 / 出处 / 首见章），并由条目清单纯函数
 * 构建「正名与每个别名都指向同一 id」的名称索引；索引是构建期快照，不缓存到全局、
 * 不提供建表后回写。
 *
 * 〔与既有 TopicCatalog 的分工〕`topics/catalog/TopicCatalog` 管专题打包目录（manifest /
 * 子目录装配）；本件管名物词条本身的称谓索引，两者数据面不重叠。
 *
 * 〔冲突口径〕同一称谓（正名或别名）挂到两条不同目时，抛 [IllegalArgumentException]
 * 并点名冲突称谓与双方 id；禁止后者覆盖前者，也不静默丢弃。同一条目内别名与正名同名
 * 属合法，映射回同一 id。
 *
 * 〔匹配口径〕键归一仅做首尾空白裁剪；不做繁简 / 异体 / 拼音 / 大小写折叠，归一折叠归
 * 检索扩展层。
 */

/** 名物条目：器物 / 草木 / 鸟兽 / 乐曲 / 官职等可索引物件的一条记录。 */
data class MingwuItem(
    /** 稳定标识：由供给方给定，索引按 id 回指条目。 */
    val id: String,
    /** 类别：器物 / 草木 / 鸟兽 / 乐曲 / 官职等，按原值保留。 */
    val category: String,
    /** 正名：条目主称谓。 */
    val canonical: String,
    /** 别名列表：同义别称；顺序即供给顺序，空列表为合法。 */
    val aliases: List<String>,
    /** 释义：名物训释简述。 */
    val gloss: String,
    /** 出处：文献来源标记。 */
    val source: String,
    /** 首见章次；缺省记 null。 */
    val firstChapter: Int?,
)

/**
 * 名物目录：条目清单 + 名称 → 条目 id 索引快照。
 * 〔不可变〕[byName] 为构建期一次性算定的 Map 副本，外部拿不到写入句柄。
 */
data class Catalog(
    val items: List<MingwuItem>,
    val byName: Map<String, String>,
) {
    /** 按称谓（正名或别名）查条目；未命中返 null，不做模糊兜底。 */
    fun lookup(name: String): MingwuItem? {
        val id = byName[name.trim()] ?: return null
        return items.firstOrNull { it.id == id }
    }
}

/** 名物目录构建器：纯函数，无全局可变状态。 */
object MingwuCatalog {

    /**
     * 由条目清单构建目录：正名 + 全部别名归一后指向所属条目 id。
     *
     * 〔边界〕空清单 → 空目录；同条目内别名与正名同名合法；跨条目称谓冲突抛
     * [IllegalArgumentException]，消息点名冲突称谓与先 / 后条目 id。
     */
    fun build(items: List<MingwuItem>): Catalog {
        val byName = LinkedHashMap<String, String>()
        for (item in items) {
            val names = listOf(item.canonical) + item.aliases
            for (rawName in names) {
                val key = rawName.trim()
                if (key.isEmpty()) continue
                val owner = byName[key]
                when {
                    owner == null -> byName[key] = item.id
                    owner != item.id -> throw IllegalArgumentException(
                        "名物别名冲突：「$key」先挂条目 $owner，后挂条目 ${item.id}，禁止后者覆盖前者",
                    )
                }
            }
        }
        return Catalog(items.toList(), byName.toMap())
    }
}
