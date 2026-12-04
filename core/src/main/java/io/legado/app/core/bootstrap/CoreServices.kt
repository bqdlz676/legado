package io.legado.app.core.bootstrap

import io.legado.app.core.book.catalog.BookCatalog
import io.legado.app.core.chronicle.ganzhi.GanzhiConverter
import io.legado.app.core.dict.char.CharLookup
import io.legado.app.core.dict.ci.CiLookup
import io.legado.app.core.lexicon.allusion.AllusionLookup
import io.legado.app.core.lexicon.ref.RefQuery
import io.legado.app.core.lexicon.skeleton.SkeletonLookup
import io.legado.app.core.person.disambiguate.Disambiguator
import io.legado.app.core.person.events.EventsIndex
import io.legado.app.core.pack.wire.PackAssetResolver
import io.legado.app.core.reading.notes.NoteLookup
import io.legado.app.core.reading.position.PositionRestore
import io.legado.app.core.session.SessionSnapshotStore
import io.legado.app.core.search.suggest.SuggestionMerger
import io.legado.app.core.text.glossary.GlossaryScanner
import io.legado.app.core.text.normalize.TextNormalizer
import io.legado.app.core.text.sentence.SentenceSplitter
import io.legado.app.core.text.sortkey.SortKeys
import io.legado.app.core.topics.catalog.TopicCatalog

/**
 * core 侧统一只读门面：UI 层拿到本对象即可按域取能力，不直接 new 任何内核器官。
 *
 * 接线口径：每个字段可空；某域没接上就是 null，由 [CoreBootstrap] 逐域 try/catch 收口，
 * 禁止在门面里放假实现 / 空壳兜底——上层见 null 走自己的降级出口，不把空壳当成可用能力。
 *
 * 分组注释按业务域排列；字段类型回源各域真实构造签名，装配依据见交付报告。
 */
class CoreServices internal constructor(
    // ── 字典层 ──
    val dictChar: CharLookup?,
    val dictCi: CiLookup?,

    // ── 文本基础层 ──
    val normalize: TextNormalizer?,
    val sortkey: SortKeys?,
    val sentence: SentenceSplitter?,

    // ── 词条 / 典故 / 引用层 ──
    val glossary: GlossaryScanner?,
    val skeleton: SkeletonLookup?,
    val allusion: AllusionLookup?,
    val ref: RefQuery?,
    val notes: NoteLookup?,

    // ── 阅读与人物层 ──
    val position: PositionRestore?,
    val sessionSnapshot: SessionSnapshotStore?,
    val events: EventsIndex?,
    val disambiguate: Disambiguator?,

    // ── 书目 / 专题层 ──
    val bookCatalog: BookCatalog?,
    val topics: TopicCatalog?,

    // ── 占位槽：对应 core 包未落盘，无类型可引，保留空槽位 ──
    val deity: Any?,

    // ── 检索 / 数据包 / 纪年层 ──
    val suggest: SuggestionMerger?,
    val packResolver: PackAssetResolver?,
    val ganzhi: GanzhiConverter?,
) {
    /**
     * 按域标识取门面字段；自检与报告层用这一个口子遍历，避免逐域写 when 散落各处。
     * 未登记域返回 null。
     */
    fun fieldOf(domain: String): Any? = when (domain) {
        CoreWiringTable.DICT_CHAR -> dictChar
        CoreWiringTable.DICT_CI -> dictCi
        CoreWiringTable.NORMALIZE -> normalize
        CoreWiringTable.SORTKEY -> sortkey
        CoreWiringTable.SENTENCE -> sentence
        CoreWiringTable.GLOSSARY -> glossary
        CoreWiringTable.SKELETON -> skeleton
        CoreWiringTable.ALLUSION -> allusion
        CoreWiringTable.REF -> ref
        CoreWiringTable.NOTES -> notes
        CoreWiringTable.POSITION -> position
        CoreWiringTable.SESSION_SNAPSHOT -> sessionSnapshot
        CoreWiringTable.EVENTS -> events
        CoreWiringTable.DISAMBIGUATE -> disambiguate
        CoreWiringTable.BOOK_CATALOG -> bookCatalog
        CoreWiringTable.TOPICS -> topics
        CoreWiringTable.DEITY -> deity
        CoreWiringTable.SUGGEST -> suggest
        CoreWiringTable.PACK_RESOLVER -> packResolver
        CoreWiringTable.GANZHI -> ganzhi
        else -> null
    }
}
