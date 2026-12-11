package io.legado.app.ui.book.read.ink

import io.legado.app.core.chronicle.calendar.CalendarFacade
import io.legado.app.core.chronicle.calendar.GanzhiYearQuery
import io.legado.app.core.chronicle.calendar.GanzhiYearResult
import io.legado.app.help.artifact.entry.ArtifactEntry
import io.legado.app.help.artifact.seed.ArtifactSeedTable
import java.time.LocalDate

/**
 * X50 名物年代桥接：从名物条目可回源字段派生年代区间，并按年代顺序聚合进纪年时间轴。
 *
 * 口径边界（每条结论回源到具体字段 / 短语，不在本层另立名物年表、不编年份）：
 * - 可解析字段优先级：`body`/`detail` 期相短语（商代晚期 / 西周早期 …）> 年号纪年短语
 *   （唐开元 / 明洪武 …）> `source`/`originCitation` 文献出处成书宽区间 > 待考。
 * - 年代区间为公历年（公元前为负整数，天文纪年口径与 `Chronology.yearGanzhi` 一致）；
 *   取不到年代的条目不落时间轴节点，显式标注「年代待考」，不猜、不补。
 * - 本件纯 JVM：不读系统时钟、不联网、不抛穿透到页面；年表查表件由装配层注入。
 */

/** 年代置信分层：正文明言期相 > 年号纪年短语 > 文献出处成书宽区间 > 待考。 */
internal enum class EraConfidence { DIRECT, REIGN, DOCUMENT, PENDING }

/**
 * 一条名物的派生年代结论。
 *
 * @param startYear 区间起年（公元前为负）；待考为 null。
 * @param endYear 区间止年；待考为 null。
 * @param eraLabel 展示标签（西周早期 / 唐 / 文献出处·《诗经》宽区间 …）。
 * @param sourceField 命中字段名：body / detail / source / originCitation / sourceAnchor。
 * @param sourceRef 命中短语或文献名，供回源核对。
 * @param anchorYear 可互校的单一年锚点；区间跨度条目为 null。
 * @param pending  true = 年代待考，不落时间轴节点。
 */
internal data class ArtifactEraItem(
    val id: String,
    val name: String,
    val type: String,
    val startYear: Int?,
    val endYear: Int?,
    val eraLabel: String,
    val sourceField: String,
    val sourceRef: String,
    val confidence: EraConfidence,
    val pending: Boolean,
    val notes: List<String>,
    val anchorYear: Int?,
    val crossCheck: EraCrossCheck?,
)

/** 年表查表互校结论：年表 / facade 年柱 vs 算术推算；不一致时以史实年表为准、算术结果留痕。 */
internal data class EraCrossCheck(
    val anchorYear: Int,
    val tableGanzhi: String?,
    val facadeGanzhi: String?,
    val arithmeticGanzhi: String,
    val match: Boolean?,
    val note: String?,
)

/** 时间轴一个年代组：同年代（标签 + 起止年）成组；待考条目单独成尾组。 */
internal data class EraTimelineGroup(
    val label: String,
    val startYear: Int?,
    val endYear: Int?,
    val items: List<ArtifactEraItem>,
    val pending: Boolean,
)

/** 派生区间的中间结论：不含条目身份，由 [InkArtifactEraBridge.derive] 填全名物字段。 */
private data class EraSpan(
    val start: Int,
    val end: Int,
    val label: String,
    val sourceField: String,
    val sourceRef: String,
    val confidence: EraConfidence,
    val notes: List<String>,
)

internal object InkArtifactEraBridge {

    /** 期相 / 年号短语表：短语 → 公历年区间 + 展示标签 + 置信分层。区间取自标准通史年表。 */
    private data class Phrase(
        val phrase: String,
        val start: Int,
        val end: Int,
        val label: String,
        val confidence: EraConfidence,
    )

    private val PERIOD_PHRASES: List<Phrase> = listOf(
        Phrase("商代晚期", -1300, -1046, "商晚期", EraConfidence.DIRECT),
        Phrase("商代", -1600, -1046, "商", EraConfidence.DIRECT),
        Phrase("西周早期", -1046, -977, "西周早期", EraConfidence.DIRECT),
        Phrase("西周中期", -976, -878, "西周中期", EraConfidence.DIRECT),
        Phrase("西周晚期", -877, -771, "西周晚期", EraConfidence.DIRECT),
        Phrase("西周", -1046, -771, "西周", EraConfidence.DIRECT),
        Phrase("春秋中期", -620, -550, "春秋中期", EraConfidence.DIRECT),
        Phrase("春秋", -770, -476, "春秋", EraConfidence.DIRECT),
        Phrase("战国", -475, -221, "战国", EraConfidence.DIRECT),
        Phrase("东汉末", 180, 220, "东汉末", EraConfidence.DIRECT),
        Phrase("东汉", 25, 220, "东汉", EraConfidence.DIRECT),
        Phrase("西汉", -202, 8, "西汉", EraConfidence.DIRECT),
        Phrase("汉代", -202, 220, "汉", EraConfidence.DIRECT),
        Phrase("三国吴黄武", 222, 280, "三国吴", EraConfidence.REIGN),
        Phrase("三国吴", 222, 280, "三国吴", EraConfidence.REIGN),
        Phrase("三国", 220, 280, "三国", EraConfidence.DIRECT),
        Phrase("北周", 557, 581, "北周", EraConfidence.DIRECT),
        Phrase("北齐", 550, 577, "北齐", EraConfidence.DIRECT),
        Phrase("西晋", 266, 316, "西晋", EraConfidence.DIRECT),
        Phrase("元代", 1271, 1368, "元", EraConfidence.DIRECT),
        Phrase("唐代", 618, 907, "唐", EraConfidence.DIRECT),
        Phrase("宋代", 960, 1279, "宋", EraConfidence.DIRECT),
        Phrase("明代", 1368, 1644, "明", EraConfidence.DIRECT),
        Phrase("清代", 1644, 1912, "清", EraConfidence.DIRECT),
        Phrase("唐开元", 618, 907, "唐", EraConfidence.REIGN),
        Phrase("唐永徽", 618, 907, "唐", EraConfidence.REIGN),
        Phrase("唐太宗", 618, 907, "唐", EraConfidence.REIGN),
        Phrase("唐高宗", 618, 907, "唐", EraConfidence.REIGN),
        Phrase("宋嘉祐", 960, 1279, "宋", EraConfidence.REIGN),
        Phrase("清康熙", 1644, 1912, "清", EraConfidence.REIGN),
        Phrase("明洪武", 1368, 1644, "明", EraConfidence.REIGN),
        Phrase("明万历", 1368, 1644, "明", EraConfidence.REIGN),
        Phrase("东汉永平", 25, 220, "东汉", EraConfidence.REIGN),
        Phrase("东汉初", 25, 220, "东汉", EraConfidence.REIGN),
        Phrase("明潞王", 1368, 1644, "明", EraConfidence.REIGN),
        Phrase("明清", 1368, 1912, "明清", EraConfidence.DIRECT),
    )

    /** 文献名 → 成书宽区间 + 标签；低置信，仅作出处年代回推，不署名物本身年代。 */
    private val DOCUMENT_ERAS: List<Triple<String, IntRange, String>> = listOf(
        Triple("诗经", -1046..-550, "《诗经》成书宽区间"),
        Triple("周礼", -475..8, "《周礼》成书宽区间"),
        Triple("礼记", -202..220, "《礼记》成书宽区间"),
        Triple("楚辞", -300..8, "《楚辞》成书宽区间"),
        Triple("离骚", -300..8, "《离骚》成书宽区间"),
        Triple("九歌", -300..8, "《九歌》成书宽区间"),
        Triple("尔雅", -475..8, "《尔雅》成书宽区间"),
        Triple("山海经", -475..8, "《山海经》成书宽区间"),
        Triple("毛诗草木鸟兽虫鱼疏", 200..280, "《毛诗草木鸟兽虫鱼疏》成书宽区间"),
        Triple("神农本草经", 100..220, "《神农本草经》成书宽区间"),
        Triple("本草纲目", 1578..1596, "《本草纲目》成书区间"),
        Triple("伤寒论", 200..280, "《伤寒论》成书宽区间"),
        Triple("史记", -100..8, "《史记》成书宽区间"),
        Triple("三国志", 280..366, "《三国志》成书宽区间"),
        Triple("越绝书", 25..280, "《越绝书》成书宽区间"),
        Triple("吴越春秋", 25..280, "《吴越春秋》成书宽区间"),
        Triple("古今刀剑录", 500..557, "《古今刀剑录》成书宽区间"),
        Triple("西京杂记", -202..300, "《西京杂记》成书宽区间"),
        Triple("世说新语", 420..479, "《世说新语》成书宽区间"),
        Triple("洛阳伽蓝记", 530..550, "《洛阳伽蓝记》成书宽区间"),
        Triple("高僧传", 500..550, "《高僧传》成书宽区间"),
        Triple("后汉书", 420..479, "《后汉书》成书宽区间"),
        Triple("琴史", 1000..1080, "《琴史》成书宽区间"),
        Triple("唐国史补", 800..900, "《唐国史补》成书宽区间"),
        Triple("元和郡县图志", 806..820, "《元和郡县图志》成书区间"),
        Triple("岳阳楼记", 1046..1046, "《岳阳楼记》作年"),
        Triple("滕王阁序", 675..675, "《滕王阁序》作年"),
        Triple("云笈七签", 1020..1080, "《云笈七签》成书宽区间"),
        Triple("禹贡", -1046..-550, "《禹贡》成书宽区间"),
        Triple("齐民要术", 533..544, "《齐民要术》成书区间"),
        Triple("东京梦华录", 1127..1160, "《东京梦华录》成书宽区间"),
        Triple("武林旧事", 1268..1290, "《武林旧事》成书宽区间"),
        Triple("穆天子传", -300..280, "《穆天子传》成书宽区间"),
        Triple("旧唐书", 940..945, "《旧唐书》成书宽区间"),
        Triple("蜀锦谱", 1271..1368, "《蜀锦谱》成书宽区间"),
        Triple("天工开物", 1637..1637, "《天工开物》刊年"),
        Triple("北山酒经", 1000..1100, "《北山酒经》成书宽区间"),
        Triple("短歌行", 180..265, "《短歌行》作年宽区间"),
        Triple("荆楚岁时记", 550..600, "《荆楚岁时记》成书宽区间"),
        Triple("大慈恩寺三藏法师传", 650..700, "《大慈恩寺三藏法师传》成书宽区间"),
        Triple("庄子", -300..-200, "《庄子》成书宽区间"),
        Triple("周易", -1046..-200, "《周易》成书宽区间"),
        Triple("说文解字", 100..121, "《说文解字》成书区间"),
        Triple("晋书", 648..648, "《晋书》成书年"),
        Triple("步天歌", 600..900, "《步天歌》成书宽区间"),
        Triple("淮南子", -180..-122, "《淮南子》成书区间"),
        Triple("尚书", -1046..-550, "《尚书》成书宽区间"),
        Triple("搜神记", 317..420, "《搜神记》成书宽区间"),
        Triple("望庐山瀑布", 700..760, "李白《望庐山瀑布》作年宽区间"),
        Triple("客中行", 700..760, "李白《客中行》作年宽区间"),
        Triple("战国策", -475..-221, "《战国策》成书宽区间"),
        Triple("道德经", -300..-200, "《道德经》成书宽区间"),
    )

    private val YEAR_RE = Regex("(\\d{4})年")

    /** 种子名物池：内存表扁平化；表缺失 / 异常回落空列表，不抛穿透。 */
    fun pool(): List<ArtifactEntry> = runCatching {
        ArtifactSeedTable.entries.values.flatten()
    }.getOrDefault(emptyList())

    /** 由单条条目派生年代结论；无任何可回源年代时落待考。 */
    fun derive(entry: ArtifactEntry): ArtifactEraItem {
        val body = entry.body
        val detail = entry.detail
        val sourceText = entry.source
        val origin = entry.originCitation

        // ① 正文 / 摘要期相短语（先 body 后 detail）；出土语境下的朝代词是出土年代，跳过。
        matchPhrase(body, "body")?.let { return itemOf(entry, it) }
        matchPhrase(detail, "detail")?.let { return itemOf(entry, it) }

        // ② 显式公历年：正文 / 摘要中的「YYYY 年」；出土 / 发掘语境只作注记，不当年锚点。
        explicitYear(body + " " + detail)?.let { (year, discovery, note) ->
            if (!discovery) {
                return ArtifactEraItem(
                    id = entry.id, name = entry.name, type = entry.type,
                    startYear = year, endYear = year, eraLabel = "公元$year 年",
                    sourceField = "body", sourceRef = "${year}年",
                    confidence = EraConfidence.DIRECT, pending = false,
                    notes = listOfNotNull(note), anchorYear = year, crossCheck = null,
                )
            }
            return pendingItem(entry, listOfNotNull(note, anchorNote(entry.sourceAnchor)))
        }

        // ③ 文献出处成书宽区间（先 source 后 originCitation）；低置信，回推文献年代而非名物本身。
        matchDocument(sourceText, "source")?.let { return itemOf(entry, it) }
        matchDocument(origin, "originCitation")?.let { return itemOf(entry, it) }

        return pendingItem(entry, listOfNotNull(anchorNote(entry.sourceAnchor)))
    }

    private fun itemOf(entry: ArtifactEntry, span: EraSpan): ArtifactEraItem = ArtifactEraItem(
        id = entry.id, name = entry.name, type = entry.type,
        startYear = span.start, endYear = span.end, eraLabel = span.label,
        sourceField = span.sourceField, sourceRef = span.sourceRef,
        confidence = span.confidence, pending = false,
        notes = span.notes, anchorYear = null, crossCheck = null,
    )

    private fun matchPhrase(text: String, field: String): EraSpan? {
        if (text.isBlank()) return null
        for (phrase in PERIOD_PHRASES) {
            val index = text.indexOf(phrase.phrase)
            if (index < 0 || isForbidden(phrase.phrase, text, index)) continue
            val before = text.substring(maxOf(0, index - 6), index)
            if ("出土" in before) continue // 出土年代（如「清代出土」）不作名物年代。
            return EraSpan(
                start = phrase.start, end = phrase.end, label = phrase.label,
                sourceField = field, sourceRef = phrase.phrase,
                confidence = phrase.confidence, notes = emptyList(),
            )
        }
        return null
    }

    private fun matchDocument(text: String, field: String): EraSpan? {
        if (text.isBlank()) return null
        for ((doc, range, label) in DOCUMENT_ERAS) {
            if (doc in text) {
                return EraSpan(
                    start = range.first, end = range.last, label = label,
                    sourceField = field, sourceRef = doc,
                    confidence = EraConfidence.DOCUMENT,
                    notes = listOf("文献出处成书宽区间，低置信，不署名物本身年代"),
                )
            }
        }
        return null
    }

    /** 禁用语境：书名号 / 书名内的朝代子串（三国志、战国策），以及跨字误切（陕西周至）。 */
    private fun isForbidden(phrase: String, text: String, index: Int): Boolean {
        val next = text.drop(index + phrase.length).firstOrNull()
        if (phrase == "三国" && next == '志') return true
        if (phrase == "战国" && next == '策') return true
        if (phrase == "西周" && index > 0 && text[index - 1] == '陕') return true
        return false
    }

    /** 提取显式公历年；返回 (年, 是否出土语境, 注记)。 */
    private fun explicitYear(text: String): Triple<Int, Boolean, String?>? {
        for (match in YEAR_RE.findAll(text)) {
            val year = match.groupValues[1].toIntOrNull() ?: continue
            val ctx = text.substring(maxOf(0, match.range.first - 8), match.range.last + 4)
            val discovery = listOf("出土", "发掘", "发现").any { it in ctx }
            val note = if (discovery) "$year 年为出土 / 发现年份，不作名物年代锚点" else null
            return Triple(year, discovery, note)
        }
        return null
    }

    private fun anchorNote(anchor: String?): String? = anchor?.let { "回源锚点 $it" }

    private fun pendingItem(entry: ArtifactEntry, notes: List<String>): ArtifactEraItem =
        ArtifactEraItem(
            id = entry.id, name = entry.name, type = entry.type,
            startYear = null, endYear = null, eraLabel = "年代待考",
            sourceField = "source", sourceRef = entry.source,
            confidence = EraConfidence.PENDING, pending = true,
            notes = notes, anchorYear = null, crossCheck = null,
        )

    /**
     * 聚合：已落年代条目按起年排序，同标签 + 同起止年成组；待考条目收为尾组「年代待考」。
     * 跨代条目留在其所属区间组内，组间按年代先后折叠展开。
     */
    fun aggregate(items: List<ArtifactEraItem>): List<EraTimelineGroup> {
        val pending = items.filter { it.pending }
        val settled = items.filter { !it.pending }
        val groups = settled
            .groupBy { Triple(it.eraLabel, it.startYear, it.endYear) }
            .map { (key, list) -> EraTimelineGroup(key.first, key.second, key.third, list, false) }
            .sortedBy { it.startYear ?: Int.MAX_VALUE }
        val out = mutableListOf<EraTimelineGroup>()
        out.addAll(groups)
        if (pending.isNotEmpty()) {
            out.add(EraTimelineGroup("年代待考", null, null, pending, true))
        }
        return out
    }

    /**
     * 年表查表互校：年柱表（[GanzhiYearQuery]）+ [CalendarFacade] 年柱对照算术推算。
     * 不一致时以史实年表为准，算术结果在 [EraCrossCheck.note] 留痕；年表未覆盖则登记原因。
     */
    fun crossCheck(
        anchorYear: Int,
        arithmeticGanzhi: String,
        yearQuery: GanzhiYearQuery?,
        facade: CalendarFacade?,
    ): EraCrossCheck {
        var tableGanzhi: String? = null
        var facadeGanzhi: String? = null
        var missingReason: String? = null

        when (val result = yearQuery?.of(anchorYear)) {
            is GanzhiYearResult.Resolved -> tableGanzhi = result.entry.ganzhi
            is GanzhiYearResult.Missing -> missingReason = result.reason
            null -> missingReason = "年表未装载，未查表"
        }

        runCatching {
            facade?.describe(LocalDate.of(anchorYear, 6, 21))?.yearGanzhi?.ganzhi
        }.getOrNull()?.let { facadeGanzhi = it }

        val match = tableGanzhi?.let { it == arithmeticGanzhi }
        val notes = mutableListOf<String>()
        if (tableGanzhi != null && match == false) {
            notes += "年表载 $tableGanzhi；算术推得 $arithmeticGanzhi，留痕；以史实年表为准"
        }
        if (facadeGanzhi != null && tableGanzhi != null && facadeGanzhi != tableGanzhi) {
            notes += "facade 年柱 $facadeGanzhi 与年表 $tableGanzhi 不一致"
        }
        if (missingReason != null) notes += "年表未覆盖：$missingReason"

        return EraCrossCheck(
            anchorYear = anchorYear,
            tableGanzhi = tableGanzhi,
            facadeGanzhi = facadeGanzhi,
            arithmeticGanzhi = arithmeticGanzhi,
            match = match,
            note = notes.ifEmpty { null }?.joinToString("；"),
        )
    }
}
