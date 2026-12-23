package io.legado.app.ui.main.library

import io.legado.app.help.allusion.AllusionEntry
import io.legado.app.help.allusion.buildAllusionSeedHistory
import io.legado.app.help.allusion.buildAllusionSeedLiterature
import io.legado.app.help.allusion.buildAllusionSeedPhilosophy
import io.legado.app.help.allusion.buildAllusionSeedRecords
import io.legado.app.help.dict.ChineseDict
import io.legado.app.help.dict.CharEntry
import io.legado.app.help.dict.DictLegacyBridge
import io.legado.app.help.dict.DictSeedData
import io.legado.app.help.place.PlaceDict
import io.legado.app.help.place.PlaceEntry
import io.legado.app.help.place.PlaceKind
import io.legado.app.help.place.PlaceTier

/**
 * 馆藏目录收口：三类内核的枚举、分类树、检索与关联折形全部经本对象出页。
 *
 * 数据口径（数据可信 = 命）：
 * - 字典：D1 字典新栈 [ChineseDict]（单字种子 + 复词种子表）；旧扁平字典栈经 [DictLegacyBridge] 甄别后以合规子集并入单字浏览区；
 * - 地名：D3 地名新栈 [PlaceDict]（两表索引 + 18 朝代图层 + Tier 分层 + 同名消歧）；
 * - 典故：D4 典故栈 [AllusionEntry]（种子四块 + 已注册条目）；
 * - 查无候选返回空列表，不塞假数据；检索只做归一化包含匹配，不做拼音 / 繁简放宽。
 *
 * 本层纯 JVM：不持有 Android Context、不碰 Compose 状态；异常由调用方兜底。
 */
object LibraryCatalog {

    // ─────────────────────────── 分类树 ───────────────────────────

    /** 给定模式的全部分类节点（含在册条目数）。 */
    fun categories(mode: LibraryMode): List<LibraryCategory> = when (mode) {
        LibraryMode.DICT -> listOf(
            LibraryCategory("char", "单字", dictChars().size),
            LibraryCategory("word", "复词", dictWords().size),
        )
        LibraryMode.PLACE -> placeCategories()
        LibraryMode.ALLUSION -> allusionCategories()
    }

    /** 地名类目按坐标层级 + 今址参考层归并；层级键与 [placeTierKey] 对齐。 */
    private fun placeCategories(): List<LibraryCategory> {
        val entries = PlaceDict.all()
        fun count(key: String) = entries.count { placeTierKey(it) == key }
        return listOf(
            LibraryCategory("t1", "遗址实测", count("t1")),
            LibraryCategory("t2", "谭图·CHGIS 考证", count("t2")),
            LibraryCategory("t3", "文献推定·精确到县", count("t3")),
            LibraryCategory("reference", "今址参考层", count("reference")),
        )
    }

    /** 典故类目按种子四块出处归并（史籍诸子 / 哲理寓言 / 史传笔记 / 诗文典故）。 */
    private fun allusionCategories(): List<LibraryCategory> {
        fun count(block: List<AllusionEntry>) = block.size
        return listOf(
            LibraryCategory("records", "史籍诸子", count(buildAllusionSeedRecords())),
            LibraryCategory("philosophy", "哲理寓言", count(buildAllusionSeedPhilosophy())),
            LibraryCategory("history", "史传笔记", count(buildAllusionSeedHistory())),
            LibraryCategory("literature", "诗文典故", count(buildAllusionSeedLiterature())),
        )
    }

    // ─────────────────────────── 条目枚举 + 检索 ───────────────────────────

    /**
     * 浏览条目：先按分类节点过滤，再按关键字在标题 / 别称 / 义项 / 释义内做包含匹配。
     *
     * @param categoryKey 空串表示不限分类。
     * @param query 空串表示不检索；归一化后做包含匹配。
     */
    fun entries(mode: LibraryMode, categoryKey: String = "", query: String = ""): List<LibraryEntryRef> {
        val all = when (mode) {
            LibraryMode.DICT -> dictChars() + dictWords()
            LibraryMode.PLACE -> placeEntries()
            LibraryMode.ALLUSION -> allusionEntries()
        }
        val matchedCategory = if (categoryKey.isBlank()) all else all.filter { it.categoryKey == categoryKey }
        val q = query.trim().lowercase()
        if (q.isEmpty()) return matchedCategory
        return matchedCategory.filter { ref ->
            ref.title.lowercase().contains(q) ||
                ref.subtitle.lowercase().contains(q) ||
                ref.aliases.any { it.lowercase().contains(q) } ||
                ref.senses.any { it.lowercase().contains(q) }
        }
    }

    // ─────────────────────────── 关联跳转 ───────────────────────────

    /**
     * 条目关联清单（详情半屏「相关」区）。
     *
     * 口径：
     * - 单字 / 复词 → 相关典故：在 D4 典故种子内做整词 / 包含匹配，不凭字面猜本事；
     * - 地名 → 主树无地名—人物 / 地名—战役关系索引，不挂虚构关联；详情只挂既有地图定位跳转；
     * - 典故 → 暂不反向挂字词（词条关系索引未接通，见回执未接通项）。
     */
    fun related(ref: LibraryEntryRef): List<LibraryEntryRef> = when (ref.kind) {
        LibraryEntryKind.DICT_CHAR -> allusionEntries().filter { it.title.contains(ref.title) }
        LibraryEntryKind.DICT_WORD -> allusionEntries().filter {
            it.title == ref.title || it.title.contains(ref.title)
        }
        LibraryEntryKind.PLACE -> emptyList()
        LibraryEntryKind.ALLUSION -> emptyList()
    }

    // ─────────────────────────── 内核折形 ───────────────────────────

    /** 字典单字条目：D1 种子枚举 + 旧扁平字典栈甄别子集（经 [DictLegacyBridge] 流式并入）。 */
    private fun dictChars(): List<LibraryEntryRef> {
        val seed = ChineseDict.seededEntries().map { foldChar(it) }
        val legacy = DictLegacyBridge.entries().map { foldChar(it) }
        return seed + legacy
    }

    /** 单字条目折形；旧栈甄别子集未入种子索引，说文 / 用例查无返空，不猜。 */
    private fun foldChar(entry: CharEntry): LibraryEntryRef {
        val senses = entry.senses.filter { it.isNotBlank() }
        val head = senses.firstOrNull() ?: ""
        val sub = listOfNotNull(entry.pinyin, entry.radical?.let { "部首 $it" }, head)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
        return LibraryEntryRef(
            id = entry.char,
            title = entry.char,
            subtitle = sub,
            kind = LibraryEntryKind.DICT_CHAR,
            categoryKey = "char",
            pinyin = entry.pinyin,
            radical = entry.radical,
            strokes = entry.strokes,
            senses = senses,
            shuowen = ChineseDict.getShuowen(entry.char),
            usage = ChineseDict.getUsage(entry.char),
            sourceLabel = entry.source,
        )
    }

    /** 字典复词条目（D1 复词种子表；行格式：词目 \t 训释 \t 来源标签）。 */
    private fun dictWords(): List<LibraryEntryRef> {
        val out = ArrayList<LibraryEntryRef>()
        DictSeedData.WORD_TSV.lineSequence()
            .map { it.trimEnd() }
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .forEach { line ->
                val p = line.split('\t')
                if (p.size < 2) return@forEach
                val word = p[0].trim()
                val meaning = p[1].trim()
                if (word.isEmpty() || meaning.isBlank()) return@forEach
                val tag = p.getOrElse(2) { "" }.trim()
                val source = if (tag == "classic") {
                    "词目见公版先秦两汉典籍；训释为本模块种子"
                } else {
                    "文言常用词种子（公版典籍词目；训释为本模块）"
                }
                out.add(
                    LibraryEntryRef(
                        id = word,
                        title = word,
                        subtitle = meaning,
                        kind = LibraryEntryKind.DICT_WORD,
                        categoryKey = "word",
                        senses = listOf(meaning),
                        sourceLabel = source,
                    ),
                )
            }
        return out
    }

    /** 地名条目（D3 两表全量枚举）。 */
    private fun placeEntries(): List<LibraryEntryRef> = PlaceDict.all().map { e ->
        val yearLabel = formatSpan(e.fromYear, e.toYear)
        val sub = listOfNotNull(e.era, yearLabel, e.tier.label)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
        val confidence = e.confidence.label.ifBlank { "—" }
        LibraryEntryRef(
            id = e.placeId,
            title = e.name,
            subtitle = sub,
            kind = LibraryEntryKind.PLACE,
            categoryKey = placeTierKey(e),
            aliases = e.aliases,
            superior = e.superior,
            note = e.note,
            fromYear = e.fromYear,
            toYear = e.toYear,
            era = e.era,
            tierLabel = e.tier.label,
            kindLabel = if (e.kind == PlaceKind.POINT) "点" else "面",
            confidenceLabel = confidence,
            sourceLabel = e.source.label,
        )
    }

    /** 典故条目（D4 种子四块；类目键与 [allusionCategories] 对齐）。 */
    private fun allusionEntries(): List<LibraryEntryRef> {
        val blocks = listOf(
            "records" to buildAllusionSeedRecords(),
            "philosophy" to buildAllusionSeedPhilosophy(),
            "history" to buildAllusionSeedHistory(),
            "literature" to buildAllusionSeedLiterature(),
        )
        return blocks.flatMap { (key, entries) ->
            entries.map { e ->
                LibraryEntryRef(
                    id = e.id,
                    title = e.word,
                    subtitle = e.body,
                    kind = LibraryEntryKind.ALLUSION,
                    categoryKey = key,
                    pinyin = e.phonetic,
                    senses = listOf(e.body),
                    detail = e.detail,
                    sourceLabel = e.source,
                )
            }
        }
    }

    // ─────────────────────────── 内部口径 ───────────────────────────

    /** 地名层级键：今址参考层独立成层，恒 low，不进默认命中。 */
    private fun placeTierKey(e: PlaceEntry): String = when {
        e.refLayer -> "reference"
        e.tier == PlaceTier.T1_SITE -> "t1"
        e.tier == PlaceTier.T2_ATLAS -> "t2"
        else -> "t3"
    }

    /** 年代区间展示：负数为公元前；缺年以「—」兜底，不补约数。 */
    private fun formatSpan(from: Int?, to: Int?): String {
        if (from == null && to == null) return ""
        val f = from?.let { formatYear(it) } ?: "—"
        val t = to?.let { formatYear(it) } ?: "—"
        return if (f == t) f else "$f–$t"
    }

    private fun formatYear(year: Int): String = if (year < 0) "前${-year}" else "$year"
}
