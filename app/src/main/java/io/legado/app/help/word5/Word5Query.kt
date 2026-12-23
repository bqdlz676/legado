package io.legado.app.help.word5

import io.legado.app.help.allusion.AllusionDict
import io.legado.app.help.dict.ChineseDict
import io.legado.app.help.person.PersonProfile
import io.legado.app.help.place.PlaceDict

/**
 * 字词五表统一查询口（规格 §2.1 person / §2.2 person_alias / §2.3 person_chapter_event /
 * §2.4 字词（char · word · allusion）/ §2.5 place · place_name）。
 *
 * 职责：给定一个词，依次查既有五张表的冻结查询口，返回命中表 + 对应实体；不另建人物 /
 * 地名 / 字词数据源，只复用各表既有 facade：
 * - 人物主表 / 别名表：[PersonProfile.profileOf]（别名归并在目录层完成）；
 * - 逐章出场表：[PersonProfile.appearancesOf]；
 * - 字词：[ChineseDict.getChar] / [ChineseDict.wordAt] / [AllusionDict.find]；
 * - 地名表：[PlaceDict.find]。
 *
 * 容错口径：每一段查表都包 [runCatching]，表空、查不到、入参异常一律返回空结果，
 * 不把异常抛进调用链；空串直接返回空列表。命中多条时按 人物 → 出场 → 字词 → 地名 顺序排列。
 */
enum class Word5Table {
    /** person 人物主表：按本名命中。 */
    PERSON,

    /** person_alias 别名表：按字 / 号 / 封号 / 别称归并命中。 */
    PERSON_ALIAS,

    /** person_chapter_event 逐章出场表。 */
    APPEARANCE,

    /** char_dict 字表。 */
    CHAR,

    /** ci 词表。 */
    WORD,

    /** allusion 典故词表。 */
    ALLUSION,

    /** place / place_name 地名表。 */
    PLACE,
}

/**
 * 一次命中。[entityId] 回指各表主键（personId / 字 / 词 / placeId / 典故 id）；
 * [source] 为条目出处标注，缺出处时为 null，不编造。
 */
data class Word5Hit(
    val table: Word5Table,
    val query: String,
    val entityId: String?,
    val label: String,
    val detail: String,
    val source: String?,
)

object Word5Query {

    /** 给一个词，返回五表全部命中；查不到 / 表空 / 异常均返回空列表，不抛。 */
    fun lookup(raw: String): List<Word5Hit> {
        val q = raw.trim()
        if (q.isEmpty()) return emptyList()
        val out = mutableListOf<Word5Hit>()
        runCatching { personHits(q) }.getOrNull()?.let(out::addAll)
        runCatching { appearanceHits(q) }.getOrNull()?.let(out::addAll)
        runCatching { dictHits(q) }.getOrNull()?.let(out::addAll)
        runCatching { placeHits(q) }.getOrNull()?.let(out::addAll)
        return out
    }

    // ---- 人物：主表 + 别名表 ----

    private fun personHits(q: String): List<Word5Hit> {
        val p = PersonProfile.profileOf(q) ?: return emptyList()
        // 本名直命中记主表；经字 / 号 / 封号 / 别称归并命中记别名表。
        val viaAlias = q != p.name && p.allCallNames.contains(q)
        val detail = listOfNotNull(p.dynasty, p.identity).filter { it.isNotBlank() }
            .joinToString(" · ")
        return listOf(
            Word5Hit(
                table = if (viaAlias) Word5Table.PERSON_ALIAS else Word5Table.PERSON,
                query = q,
                entityId = p.personId,
                label = p.name,
                detail = detail,
                source = p.source.label,
            ),
        )
    }

    // ---- 逐章出场表 ----

    private fun appearanceHits(q: String): List<Word5Hit> =
        PersonProfile.appearancesOf(q).map { r ->
            Word5Hit(
                table = Word5Table.APPEARANCE,
                query = q,
                entityId = r.personId,
                label = "${r.bookId}·${r.chapterTitle}",
                detail = r.line,
                source = null,
            )
        }

    // ---- 字词：字 / 词 / 典故 ----

    private fun dictHits(q: String): List<Word5Hit> {
        val out = mutableListOf<Word5Hit>()
        if (q.length == 1) {
            ChineseDict.getChar(q)?.let { c ->
                out += Word5Hit(
                    table = Word5Table.CHAR,
                    query = q,
                    entityId = c.char,
                    label = c.char,
                    detail = c.senses.firstOrNull().orEmpty(),
                    source = c.source,
                )
            }
        }
        ChineseDict.wordAt(q, q.length / 2)?.let { w ->
            out += Word5Hit(
                table = Word5Table.WORD,
                query = q,
                entityId = w.word,
                label = w.word,
                detail = w.meaning,
                source = w.source,
            )
        }
        AllusionDict.find(q)?.let { a ->
            out += Word5Hit(
                table = Word5Table.ALLUSION,
                query = q,
                entityId = a.id,
                label = a.word,
                detail = a.body,
                source = a.source,
            )
        }
        return out
    }

    // ---- 地名：place / place_name ----

    private fun placeHits(q: String): List<Word5Hit> =
        PlaceDict.find(q).map { e ->
            Word5Hit(
                table = Word5Table.PLACE,
                query = q,
                entityId = e.placeId,
                label = e.name,
                detail = listOfNotNull(e.tier.label, e.note.takeIf { it.isNotBlank() })
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                source = e.source.label,
            )
        }
}
