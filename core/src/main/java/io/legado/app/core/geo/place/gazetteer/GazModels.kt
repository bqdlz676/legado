package io.legado.app.core.geo.place.gazetteer

/**
 * 地名词条（gazetteer）子包纯数据模型：规范词条、消歧键、别名归并关系与封闭查询结论。
 *
 * 为什么单列模型件：模型只承载不可变值与穷尽分类；规范化 / 归并 / 门面分件后，
 * 单测可直接构造模型断言消歧归属与别名归并结果。本包类型 FQN 落在
 * `core.geo.place.gazetteer` 下，与既有 `core.globe.PlaceNameHistory.PlaceEntry` 隔离。
 */

/**
 * 规范地名词条（只读快照，本包不回写库表、不读网络）。
 *
 * @param id 条目稳定标识；别名归并与消歧排序只认此 id。
 * @param canonical 规范化后的主名（去古今后缀、全角折半角、大小写折叠）。
 * @param raw 原文名（留痕，不参与归并比较）。
 * @param region 地区 / 方位注记；同名异地凭此消歧，空白表示无注记。
 * @param aliases 已归并到本条的别名（规范形态，去重保序）。
 * @param latDeg 可选纬度（度）；缺省 null，距离计算不在本包。
 * @param lngDeg 可选经度（度）；缺省 null。
 * @param note 口径注记（样本来源 / 考订范围），便于回源核对。
 */
data class GazEntry(
    val id: String,
    val canonical: String,
    val raw: String,
    val region: String,
    val aliases: List<String>,
    val latDeg: Double?,
    val lngDeg: Double?,
    val note: String,
)

/**
 * 消歧键：规范名 + 地区注记。
 *
 * 为什么不用裸名做键：古地名 / 简称常一名异地（如“苏州”在江苏与旧称不在同一处），
 * 裸名必然撞车；带上 region 注记后，同名不同地才是两条不同词条。
 */
data class GazKey(
    val canonical: String,
    val region: String,
) {
    companion object {
        /** 由词条组装消歧键；region 空白时键退化到裸名，仍与有注记词条区分。 */
        fun of(entry: GazEntry): GazKey = GazKey(entry.canonical, entry.region)
    }
}

/**
 * 别名归并关系：[alias] 指向 [canonicalId] 所指规范词条。
 *
 * 为什么别名单列关系件而不是塞进词条：别名表可由外部多源补入，归并时再挂到主条目，
 * 避免词条本体与别名清单互相循环引用。
 */
data class GazAlias(
    val alias: String,
    val canonicalId: String,
)

/**
 * 命中条目回执：标明本次是直查命中还是经别名归并命中。
 *
 * @param entry 归并后的规范词条；别名命中时主条目别名表已含该别名。
 * @param viaAlias true 表示由别名表间接归并到主条目；false 为规范名直查。
 */
data class GazHit(
    val entry: GazEntry,
    val viaAlias: Boolean,
)

/**
 * 地名词条封闭查询结论：命中 / 同名歧义 / 空名兜底 / 查无，四态互斥，禁 null 兜底。
 */
sealed interface GazLookupResult {

    /** 唯一命中：[hit] 带主条目与命中途径。 */
    data class Hit(val hit: GazHit) : GazLookupResult

    /** 同名歧义：规范名下有两条及以上异地词条，调用方需按 region 二次消歧。 */
    data class Ambiguous(val candidates: List<GazEntry>, val reason: String) : GazLookupResult

    /** 空名兜底：原文规范化后为空，不进入查表，原样留痕供上层提示。 */
    data class EmptyName(val raw: String, val reason: String) : GazLookupResult

    /** 查无：规范名与别名表均未命中；[raw] 为原文留痕。 */
    data class NotFound(val raw: String, val reason: String) : GazLookupResult
}
