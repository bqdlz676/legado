package io.legado.app.ui.book.read.ink

import io.legado.app.core.lexicon.allusion.AllusionIndex
import io.legado.app.core.lexicon.ref.RefDomain
import io.legado.app.core.lexicon.ref.RefIndex
import io.legado.app.core.lexicon.ref.RefQuery
import io.legado.app.core.quote.LocatorResult
import io.legado.app.core.quote.QuoteSourceLocatorResolver
import io.legado.app.help.allusion.AllusionDict
import io.legado.app.help.bubble.BubbleEnv
import io.legado.app.help.dict.ChineseDict
import java.nio.charset.StandardCharsets

/**
 * X67 查典 / 引文出处桥接：阅读页气泡与发现页「字典」页面共用的唯一数据访问层。
 *
 * 数据分层（命中顺序即优先级；任一层失败只落该层留痕，不向上抛、不伪造结论）：
 * 1. 典故种子表 [AllusionDict]（help/allusion，逐条核校、读音 / 出处齐备）；
 * 2. 单字种子 [ChineseDict]（义项 / 说文 / 用例）；
 * 3. 多字词种子 [ChineseDict.wordAt]；
 * 4. core/lexicon 典章 / 类书索引（[RefIndex] + [RefQuery]，资产 TSV 由装配层注入文本）；
 * 5. core/lexicon 典故典面索引（[AllusionIndex]，资产 TSV 注入文本）。
 *
 * 边界口径：
 * - 本层只读纯内存索引与 assets 文本，不联网、不写库、不持有 Context 之外的全局状态；
 * - 资产缺件 / 解析异常：对应层落空表兜底，未收录原因如实进 [LexiconOutcome.NotFound.reasons]；
 * - 不补造释义、不造出处、不把近似命中冒充命中；种子表无读音 / 无义项的槽位留 null / 空表。
 *
 * 引文出处：本地仅登记典故 resolved 台账（lemma / allusion / book / volume / line / evidence），
 * 无全典籍全文语料；句段命中台账后，出处串交 [QuoteSourceLocatorResolver] 拆成书名 / 卷次 /
 * 回章 / 章题；台账未登记即 [QuoteOutcome.Unattributed]，不硬标名句。
 */
internal object InkLexiconBridge {

    /** 可判定引文的最短汉字数；短串无法唯一定位，直接落不可考。 */
    private const val MIN_QUOTE_CHARS = 4

    @Volatile
    private var refQuery: RefQuery? = null

    @Volatile
    private var allusionIndex: AllusionIndex? = null

    @Volatile
    private var resolvedRows: List<ResolvedQuoteRow>? = null

    @Volatile
    private var indexesTried = false

    // ------------------------------------------------------------------
    // 对外查询
    // ------------------------------------------------------------------

    /**
     * 查典：按典故种子 → 单字种子 → 词种子 → 典章 / 类书索引 → 典故典面索引顺序命中。
     * 全部未收录返回 [LexiconOutcome.NotFound]，携带各层未命中原因清单。
     */
    fun lookup(raw: String): LexiconOutcome {
        val token = normalize(raw)
        if (token.isEmpty()) {
            return LexiconOutcome.NotFound(raw.trim(), listOf("查询词为空或纯标点，无法查典"))
        }
        val reasons = mutableListOf<String>()

        // 1. 典故种子
        AllusionDict.find(token)?.let { entry ->
            return LexiconOutcome.Found(
                LexiconEntry(
                    word = entry.word,
                    phonetic = entry.phonetic,
                    senses = listOfNotNull(entry.body.ifBlank { null }),
                    detail = entry.detail,
                    source = entry.source,
                    kind = "典故",
                ),
            )
        }
        reasons += "典故词表未收录「$token」"

        // 2. 单字种子（字 / 说文 / 用例）
        if (token.length == 1) {
            ChineseDict.getChar(token)?.let { char ->
                val shuowen = ChineseDict.getShuowen(token)
                val usage = ChineseDict.getUsage(token)
                // 显式指定 String：K2 在 buildList 的嵌套 lambda 里推不出元素类型，
                // 会退化成 List<Any>，连带 detail 参数（String）报类型不符。
                val detailLines = buildList<String> {
                    shuowen?.let { add("说文：$it") }
                    usage.forEach { add("用例：$it") }
                }
                return LexiconOutcome.Found(
                    LexiconEntry(
                        word = char.char,
                        phonetic = char.pinyin,
                        senses = char.senses,
                        // 先并成串再按 String.ifEmpty 兜底：List.ifEmpty 的 lambda 必须返回列表，
                        // 直接写 joinToString 会报「actual Any but String expected」。
                        detail = detailLines.joinToString("／").ifEmpty { char.senses.joinToString("；") },
                        source = char.source,
                        kind = "字",
                    ),
                )
            }
            reasons += "字书种子未收录「$token」"
        }

        // 3. 多字词种子
        if (token.length in 2..5) {
            ChineseDict.wordAt(token, token.length / 2)?.let { hit ->
                return LexiconOutcome.Found(
                    LexiconEntry(
                        word = hit.word,
                        phonetic = null,
                        senses = listOf(hit.meaning),
                        detail = hit.meaning,
                        source = hit.source,
                        kind = "词",
                    ),
                )
            }
            reasons += "词表种子未收录「$token」"
        }

        // 4. core/lexicon 典章 / 类书索引
        ensureIndexes()
        refQuery?.let { query ->
            val hits = listOf(RefDomain.DIANZHANG, RefDomain.LEISHU).flatMap { domain ->
                query.search(domain, token, limit = 5)
            }
            if (hits.isNotEmpty()) {
                val hit = hits.first()
                val kind = if (hit.domain == RefDomain.DIANZHANG) "典章" else "类书"
                return LexiconOutcome.Found(
                    LexiconEntry(
                        word = hit.title,
                        phonetic = null,
                        senses = listOfNotNull(hit.quote?.ifBlank { null }),
                        detail = hit.quote.orEmpty(),
                        source = "$kind · ${hit.book}",
                        kind = kind,
                        book = hit.book,
                        line = hit.line,
                        quote = hit.quote,
                    ),
                )
            }
        }
        reasons += "典章 / 类书索引未收录「$token」"

        // 5. core/lexicon 典故典面索引（内核层无释义 / 出典列，槽位如实留 null）
        allusionIndex?.let { index ->
            val allusions = index.allusionsOf(token)
            if (allusions.isNotEmpty()) {
                val allusion = allusions.first()
                return LexiconOutcome.Found(
                    LexiconEntry(
                        word = allusion.name,
                        phonetic = null,
                        senses = listOfNotNull(allusion.meaning),
                        detail = allusion.tags.joinToString(" / "),
                        source = "典故索引 · ${allusion.tags.firstOrNull().orEmpty()}".trimEnd('·', ' '),
                        kind = "典故",
                        book = allusion.sourceBook,
                        line = allusion.sourceLine,
                        quote = allusion.sourceQuote,
                    ),
                )
            }
        }
        reasons += "典故典面索引未收录「$token」"

        return LexiconOutcome.NotFound(token, reasons)
    }

    /**
     * 引文出处判定：句段与本地 resolved 台账逐条比对；命中后拆解结构化定位。
     * 台账缺件 / 未命中 / 拆解拒绝均落 [QuoteOutcome.Unattributed]，不硬标。
     */
    fun attribute(raw: String): QuoteOutcome {
        val text = normalize(raw)
        if (text.length < MIN_QUOTE_CHARS) {
            return QuoteOutcome.Unattributed("句段不足 $MIN_QUOTE_CHARS 字，不判引文出处")
        }
        val rows = ensureResolved()
            ?: return QuoteOutcome.Unattributed("本地无引文出处登记表，不硬标出处")

        val hit = rows.firstOrNull { row ->
            val evidence = hanOnly(row.evidence)
            val allusion = hanOnly(row.allusion)
            evidence.isNotEmpty() && (text.contains(evidence) || (allusion.isNotEmpty() && text.contains(allusion)))
        } ?: return QuoteOutcome.Unattributed("库内未登记该句段出处，不硬标")

        val rawSource = buildString {
            if (hit.book.isNotBlank()) append("《${hit.book}》")
            if (hit.volume.isNotBlank()) append(" ${hit.volume}")
        }.trim()
        val resolveInput = rawSource.ifBlank { hit.book }

        return when (val result = QuoteSourceLocatorResolver.resolve(resolveInput)) {
            is LocatorResult.Resolved -> QuoteOutcome.Located(
                QuoteAttribution(
                    bookTitle = result.locator.bookTitle,
                    volume = result.locator.volume,
                    chapterLabel = result.locator.chapterLabel,
                    chapterTitle = result.locator.chapterTitle,
                    matchedText = hit.evidence.ifBlank { hit.allusion },
                    rawSource = rawSource.ifBlank { hit.book },
                ),
            )
            is LocatorResult.Rejected -> QuoteOutcome.Unattributed("出处不可定位：${result.reason}")
        }
    }

    // ------------------------------------------------------------------
    // 索引懒装配（资产文本由本层从 assets 注入 core 内核；core 不碰文件系统）
    // ------------------------------------------------------------------

    private fun ensureIndexes() {
        if (indexesTried) return
        synchronized(this) {
            if (indexesTried) return
            indexesTried = true
            runCatching {
                val reader: (String) -> Sequence<String>? = { rel ->
                    readAsset(rel)?.lineSequence()
                }
                refQuery = RefQuery.build(RefIndex.build(reader))
                val forward = readAsset(AllusionIndex.FORWARD_PATH)
                val reverse = readAsset(AllusionIndex.REVERSE_PATH)
                allusionIndex = AllusionIndex.build(forward, reverse)
            }.getOrNull()
        }
    }

    private fun ensureResolved(): List<ResolvedQuoteRow>? {
        resolvedRows?.let { return it }
        synchronized(this) {
            resolvedRows?.let { return it }
            val rows = runCatching {
                readAsset(RESOLVED_PATH)?.lineSequence()?.mapNotNull { line ->
                    val trimmed = line.trimEnd('\r')
                    if (trimmed.isBlank() || trimmed.startsWith("#")) return@mapNotNull null
                    val p = trimmed.split('\t')
                    if (p.size < 6) return@mapNotNull null
                    ResolvedQuoteRow(
                        lemma = p[0].trim(),
                        allusion = p[1].trim(),
                        book = p[2].trim(),
                        volume = p[3].trim(),
                        line = p[4].trim().toIntOrNull(),
                        evidence = p[5].trim(),
                    )
                }?.toList()
            }.getOrNull()
            resolvedRows = rows
            return rows
        }
    }

    private fun readAsset(relPath: String): String? {
        val ctx = BubbleEnv.ctx() ?: return null
        return runCatching {
            ctx.assets.open(relPath).use { stream ->
                stream.readBytes().toString(StandardCharsets.UTF_8)
            }
        }.getOrNull()
    }

    // ------------------------------------------------------------------
    // 归一化工具
    // ------------------------------------------------------------------

    /** 剥除两侧包裹标点 / 引号 / 空白；内部字符原样保留，不做繁简转换。 */
    private fun normalize(raw: String): String {
        var s = raw.trim()
        var changed = true
        while (changed && s.isNotEmpty()) {
            changed = false
            if (s.first() in WRAP_CHARS) {
                s = s.substring(1)
                changed = true
            }
            if (s.isEmpty()) break
            if (s.last() in WRAP_CHARS) {
                s = s.substring(0, s.length - 1)
                changed = true
            }
        }
        return s
    }

    /** 只留汉字，用于登记条目与句段的包含比对，标点 / 空白不参与匹配。 */
    private fun hanOnly(raw: String): String =
        raw.filter { it.code in 0x4E00..0x9FFF || it.code in 0x3400..0x4DBF }

    /** resolved 台账扁平台账行（6 列，列序对齐 assets/lexicon/allusion/allusion_resolved.tsv 表头）。 */
    private data class ResolvedQuoteRow(
        val lemma: String,
        val allusion: String,
        val book: String,
        val volume: String,
        val line: Int?,
        val evidence: String,
    )

    private val WRAP_CHARS = setOf(
        '「', '」', '『', '』', '（', '）', '(', ')',
        '“', '”', '‘', '’', '"', '\'',
        '，', '。', '、', '；', '：', ' ', '\t', '　',
    )

    /** 典故 resolved 台账 relPath（assets 根下）。 */
    private const val RESOLVED_PATH = "lexicon/allusion/allusion_resolved.tsv"
}
