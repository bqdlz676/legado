package io.legado.app.core.anomaly

/**
 * 天象异象「史源索引与双向检索」内核（纯 JVM、纯函数、确定性，零平台依赖）。
 *
 * ## 职责边界（与 W251 [AnomalyLexiconContract] 的分工）
 *
 * W251 做「词 / 句片段 → 异象事件裁决」；本件做「异象 ↔ 出处条目」的索引层：
 * ① 给异象类型 → 全部出处条目（书名 / 篇名或卷 / 行号 / 原句 + 有源标记）；
 * ② 给一段原文片段 → 反查异象类型列表（最长命中优先，给命中位置区间）；
 * ③ 给书名（可带篇 / 卷）→ 该书出现的异象清单与条数。
 * 本层不重算词表匹配（归 W251）、不排演出关键帧（归演出编排件）、不读文件 /
 * 网络 / 系统时钟、不取随机、不内置中文展示句；原句片段属数据，逐字保留原文。
 *
 * ## 口径回源
 *
 * - 类型枚举与锚点四字段 schema 直接复用 W251 [AnomalyLexiconContract]，
 *   不另造第二套 wire 名与第二套锚点结构（W22：同义实现禁静默并存）。
 * - 锚点四字段缺一即判该条降级：缺失字段名进 [SourceEntry.missingFields]，
 *   禁静默填空串；`sourceResolved=false` 的兜底条目可由 [sourcedOnly] 单独筛出，
 *   供 B 段「只展示有源条目」开关。
 * - 排序确定性：输出一律走显式 List 比较器（书名字典序 → 行号升序 → 原句序），
 *   禁哈希遍历序参与输出；同输入同输出。
 * - 边界（未知异象、空书名、空片段、纯标点片段、超长片段、卷次不存在、重复条目）
 *   全部落 sealed 结论：禁抛运行时异常、禁返 null、禁空白态。
 *
 * 规格依据：切片-27 冲突 7（五表类数据落 Kotlin 常量、不建 assets 目录）；
 * 冲突 9（史相一期不交付，本件只做索引与检索，不做史相事件卡）；
 * 冲突 17（判据可测性：每条断言落到可复现的字段值）。
 */
object AnomalySourceIndex {

    /** 复用 W251 异象类型枚举；本层不复制枚举条目。 */
    typealias AnomalyType = AnomalyLexiconContract.AnomalyType

    /** 输入片段字数上限；沿用 W251 契约常量，单一来源。 */
    const val MAX_QUOTE_LENGTH: Int = AnomalyLexiconContract.Contract.MAX_INPUT_CHARS

    /** 不可受理理由键（与 W251 同词表，便于宿主层统一文案）。 */
    const val REASON_EMPTY: String = AnomalyLexiconContract.Contract.REASON_EMPTY
    const val REASON_PUNCT_ONLY: String = AnomalyLexiconContract.Contract.REASON_PUNCT_ONLY
    const val REASON_TOO_LONG: String = AnomalyLexiconContract.Contract.REASON_TOO_LONG

    /** 锚点缺失字段键（取值与 W251 契约一致）。 */
    const val FIELD_BOOK: String = AnomalyLexiconContract.Contract.FIELD_BOOK
    const val FIELD_SECTION: String = AnomalyLexiconContract.Contract.FIELD_SECTION
    const val FIELD_LINE: String = AnomalyLexiconContract.Contract.FIELD_LINE
    const val FIELD_QUOTE: String = AnomalyLexiconContract.Contract.FIELD_QUOTE

    /** 外部行留痕理由键：类型未登记（不新增枚举条目）。 */
    const val TRACE_UNKNOWN_TYPE: String = "unknown-type"

    /** 外部行留痕理由键：双有源同键冲突，保留内置基线锚点。 */
    const val TRACE_CONFLICT_BASELINE: String = "conflict-builtin-baseline"

    /** 外部行留痕理由键：标有源但锚点字段不齐，降级为兜底式条目。 */
    const val TRACE_MISSING_FIELDS: String = "missing-fields"

    /**
     * 单条史源出处（不可变）。
     *
     * @param anomalyType 异象类型；枚举复用 W251。
     * @param anchor 出处锚点四字段 + 有源标记 + 兜底理由，结构复用 W251。
     * @param missingFields 锚点缺失字段键清单；完整条目为空表。
     */
    data class SourceEntry(
        val anomalyType: AnomalyType,
        val anchor: AnomalyLexiconContract.SourceAnchor,
        val missingFields: List<String>,
    ) {
        /** 仓内是否有原文出处；锚点字段不齐即降级为兜底条目，可被 [sourcedOnly] 筛除。 */
        val isSourced: Boolean get() = anchor.sourceResolved && missingFields.isEmpty()

        /** 书名（透传锚点）；缺书名时为空串，缺失见 [missingFields]。 */
        val bookName: String get() = anchor.bookName

        /** 篇名或卷名（透传锚点）；缺篇名时为空串。 */
        val sectionName: String get() = anchor.sectionName

        /** 原文行号；缺行号时为 null。 */
        val lineNo: Int? get() = anchor.lineNo

        /** 原句逐字片段；缺原句时为空串。 */
        val quote: String get() = anchor.quote
    }

    /** 反查命中：异象类型 + 锚点 + 命中位置区间（相对入参片段，0 起，左闭右开）。 */
    data class QuoteMatch(
        val anomalyType: AnomalyType,
        val anchor: AnomalyLexiconContract.SourceAnchor,
        val start: Int,
        val end: Int,
    )

    /** 检索结论 sealed：三类查询 + 四类不可受理输入；互斥，禁 null 兜底。 */
    sealed interface SourceQuery {

        /** 按异象类型取回的出处条目清单（已按确定性比较器排序）。 */
        data class ByAnomaly(val entries: List<SourceEntry>) : SourceQuery

        /** 按书名（可选篇 / 卷）取回的异象清单；[count] 与 [entries] 条数一致。 */
        data class ByBook(
            val bookName: String,
            val sectionName: String?,
            val entries: List<SourceEntry>,
            val count: Int,
        ) : SourceQuery

        /** 原文片段反查命中清单；按命中原句长度降序，同长按类型登记序。 */
        data class ByQuote(val matches: List<QuoteMatch>) : SourceQuery

        /** 未知 / 空白异象类型；[anomalyId] 为归一化后的入参原文。 */
        data class UnknownAnomaly(val anomalyId: String) : SourceQuery

        /** 未知 / 空白书名；[bookName] 为归一化后的入参原文。 */
        data class UnknownBook(val bookName: String) : SourceQuery

        /** 空串 / 纯标点片段；[reason] 见 [REASON_EMPTY] / [REASON_PUNCT_ONLY]。 */
        data class EmptyQuote(val reason: String) : SourceQuery

        /** 超长片段；[length] 为入参长度，[limit] 为上限。 */
        data class OversizedQuote(val length: Int, val limit: Int) : SourceQuery
    }

    // ─────────────────────────── 外部补源接缝（装配期注入） ───────────────────────────

    /**
     * 外部史源表一行（解析产物 DTO，字段口径对齐 [AnomalyLexiconContract.SourceAnchor]）。
     *
     * 装配层 / 解析件把 `assets/anomaly/sources.tsv` 行转成本件；本层只消费不可变行，
     * 不读盘、不解析文本。可选的天体 / 档位 / 年代字段归 W251 / W253 网关搬运，
     * 史源索引不复制第二套锚点结构（W22：同义实现禁静默并存）。
     *
     * @param anomalyId W251 异象类型 wire 名；未登记类型落坏行留痕，不新增枚举。
     * @param bookName 书名；空串即缺书名。
     * @param sectionName 篇名或卷名；空串即缺篇名。
     * @param lineNo 原文行号；null 或 ≤0 即缺行号。
     * @param quote 原句逐字摘录；空串即缺原句。
     * @param sourceResolved 是否仓内有源；false 即兜底式条目。
     * @param fallbackReason 兜底理由；有源条目为 null / 空串。
     */
    data class AnomalySourceRow(
        val anomalyId: String,
        val bookName: String,
        val sectionName: String,
        val lineNo: Int?,
        val quote: String,
        val sourceResolved: Boolean,
        val fallbackReason: String? = null,
    )

    /**
     * 异象史源外部条目供给方：装配期注入；生产接注册表 AssetReader 解析件，单测挂 Fake。
     * 无内容 / 缺件返回 [emptyList]，不抛异常穿透，不返回 null 集合。
     */
    fun interface AnomalySourceProvider {
        fun loadExternalRows(): List<AnomalySourceRow>
    }

    /** 外部行留痕：未登记类型 / 双有源基线冲突 / 字段不齐降级，供装配层与校验件回查。 */
    data class ExternalRowTrace(
        val anomalyId: String,
        val bookName: String,
        val reasonKey: String,
        val detail: String,
    )

    // ─────────────────────────── 内置史源表 ───────────────────────────

    /** 书名字典序 → 行号升序（缺行号置末）→ 原句序；比较器只走字段，不触哈希。 */
    private val ENTRY_COMPARATOR: Comparator<SourceEntry> = compareBy(
        { it.bookName },
        { it.lineNo ?: Int.MAX_VALUE },
        { it.quote },
    )

    /** 类型登记序；同长并列反查时的确定性先后序。 */
    private val TYPE_ORDER: List<AnomalyType> = AnomalyType.values().toList()

    /** 校验锚点四字段；返回缺失字段键清单（空表 = 完整可回源）。 */
    private fun missingOf(anchor: AnomalyLexiconContract.SourceAnchor): List<String> {
        val gaps = mutableListOf<String>()
        if (anchor.bookName.isBlank()) gaps += FIELD_BOOK
        if (anchor.sectionName.isBlank()) gaps += FIELD_SECTION
        if (anchor.lineNo == null || anchor.lineNo <= 0) gaps += FIELD_LINE
        if (anchor.quote.isBlank()) gaps += FIELD_QUOTE
        return gaps
    }

    /** 有源条目工厂：四字段齐全，逐条对应仓内 `app/src/main/assets/books/` 实测行号。 */
    private fun sourced(
        type: AnomalyType,
        book: String,
        section: String,
        line: Int,
        quote: String,
    ): SourceEntry {
        val anchor = AnomalyLexiconContract.SourceAnchor(
            bookName = book,
            sectionName = section,
            lineNo = line,
            quote = quote,
            sourceResolved = true,
            fallbackReason = "",
        )
        return SourceEntry(type, anchor, missingOf(anchor))
    }

    /** 兜底条目工厂：内置段无锚点四字段；理由逐字登记，禁空串冒充有源。 */
    private fun fallback(type: AnomalyType, reason: String): SourceEntry {
        val anchor = AnomalyLexiconContract.SourceAnchor(
            bookName = "",
            sectionName = "",
            lineNo = null,
            quote = "",
            sourceResolved = false,
            fallbackReason = reason,
        )
        return SourceEntry(type, anchor, missingOf(anchor))
    }

    /**
     * 内置史源表（Kotlin 常量，沿切片-27 冲突 7，不建外部数据文件）。
     * 行号与原句均由 `grep -n` 对仓内语料实测；兜底条目理由与 W251 同口径，
     * 2026-12-07 已按正史群补源现状更正，不再表述为「仓内 0 命中」。
     */
    private val REGISTRY: List<SourceEntry> = listOf(
        // 日食
        sourced(AnomalyType.SOLAR_ECLIPSE, "诗经", "小雅·节南山之什·十月之交", 1291,
            "十月之交，朔月辛卯。日有食之，亦孔之丑。"),
        sourced(AnomalyType.SOLAR_ECLIPSE, "春秋左传", "春秋经（隐公三年）", 57,
            "【经】三年春王二月，己巳，日有食之。"),
        sourced(AnomalyType.SOLAR_ECLIPSE, "春秋左传", "春秋传（桓公十七年）", 394,
            "冬十月朔，日有食之。"),
        sourced(AnomalyType.SOLAR_ECLIPSE, "春秋左传", "春秋经（庄公十八年）", 576,
            "【经】十有八年春王三月，日有食之。"),
        sourced(AnomalyType.SOLAR_ECLIPSE, "礼记", "曾子问", 1220,
            "当祭而日食，大庙火，其祭也如之何？"),
        sourced(AnomalyType.SOLAR_ECLIPSE, "礼记", "曾子问", 1248,
            "葬引至于堩，日有食之，则有变乎"),
        sourced(AnomalyType.SOLAR_ECLIPSE, "春秋繁露", "卷第四·王道第六", 42,
            "日为之食，星霣如雨，雨螽，沙鹿崩"),
        sourced(AnomalyType.SOLAR_ECLIPSE, "春秋繁露", "二端第十五", 72,
            "故书日蚀，星陨，有蜮，山崩"),
        // 月食
        sourced(AnomalyType.LUNAR_ECLIPSE, "礼记", "昏义", 3490,
            "妇顺不修，阴事不得，适见于天，月为之食。"),
        sourced(AnomalyType.LUNAR_ECLIPSE, "周礼", "春官·大司乐", 351,
            "凡日月食、四镇五岳崩、大傀异灾、诸侯薨"),
        // 彗孛
        sourced(AnomalyType.COMET_BEIDOU, "尔雅", "释天第八", 890,
            "彗星为欃枪，奔星为彴约。"),
        sourced(AnomalyType.COMET_BEIDOU, "春秋左传", "春秋传（昭公十七年）", 3194,
            "冬，有星孛于大辰，西及汉。"),
        sourced(AnomalyType.COMET_BEIDOU, "春秋繁露", "卷第四·王道第六", 42,
            "彗星见于东方，孛于大辰"),
        // 客星
        sourced(AnomalyType.GUEST_STAR, "春秋左传", "春秋传（昭公十年）", 3046,
            "有星出于婺女。郑裨灶言于子产曰"),
        // 星陨
        sourced(AnomalyType.STAR_FALL, "春秋左传", "春秋经（庄公七年）", 463,
            "夏四月辛卯，夜，恒星不见。夜中，星陨如雨。"),
        sourced(AnomalyType.STAR_FALL, "春秋左传", "春秋传（庄公七年）", 466,
            "星陨如雨，与雨偕也。"),
        sourced(AnomalyType.STAR_FALL, "春秋繁露", "卷第四·王道第六", 42,
            "星霣如雨，雨螽，沙鹿崩"),
        // 景星
        sourced(AnomalyType.AUSPICIOUS_STAR, "春秋繁露", "卷第四·王道第六", 41,
            "王正，则元气和顺，风雨时，景星见，黄龙下"),
        // 兜底·内置占位（该类型已有多条正史有源回源行经史源表同 anomalyId 条目并入；
        // 本条供外部锚点缺失时降级展示，非仓内无对应天象事件；旧「0 命中」表述为早期批次口径，已更正）。
        fallback(AnomalyType.MARS_RETROGRADE_COR,
            "该类型已有多条正史有源回源行经史源表（sources.tsv）同 anomalyId 条目并入；" +
                "本条为内核内置兜底描述占位，供外部锚点缺失时降级展示，" +
                "非仓内无「荧惑守心」天象事件。"),
        fallback(AnomalyType.FIVE_PLANETS_ALIGN,
            "该类型已有多条正史有源回源行经史源表（sources.tsv）同 anomalyId 条目并入；" +
                "本条为内核内置兜底描述占位，供外部锚点缺失时降级展示，" +
                "非仓内无「五星聚 / 五星连珠」天象事件。"),
        fallback(AnomalyType.VENUS_DAYLIGHT,
            "该类型已有多条正史有源回源行经史源表（sources.tsv）同 anomalyId 条目并入；" +
                "本条为内核内置兜底描述占位，供外部锚点缺失时降级展示，" +
                "非仓内无「太白昼见」天象事件。"),
        fallback(AnomalyType.SKY_DOG,
            "该类型已有多条正史有源回源行经史源表（sources.tsv）同 anomalyId 条目并入；" +
                "本条为内核内置兜底描述占位，供外部锚点缺失时降级展示，" +
                "非仓内无天狗坠陨 / 妖星事件。"),
    ).let { dedupe(it) }

    /** 重复条目（类型 + 书名 + 篇卷 + 行号 + 原句全等）只留首条；登记序即确定性序。 */
    private fun dedupe(entries: List<SourceEntry>): List<SourceEntry> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<SourceEntry>()
        for (e in entries) {
            val key = "${e.anomalyType.name}|${e.bookName}|${e.sectionName}|${e.lineNo}|${e.quote}"
            if (seen.add(key)) out += e
        }
        return out
    }

    // ─────────────────────────── 外部段装配 ───────────────────────────

    /** 装配期注入的外部条目段；重注入全量替换，不做增量 diff 累积。 */
    private var externalEntries: List<SourceEntry> = emptyList()

    /** 外部行留痕（未登记类型 / 双有源冲突 / 字段不齐降级）；随外部段一并替换。 */
    private var externalTraces: List<ExternalRowTrace> = emptyList()

    /** 未并入索引的外部行留痕条数；供校验件回查坏行 / 冲突。 */
    val externalTraceCount: Int get() = externalTraces.size

    /** 内置 ∪ 外部合并快照；去重走 [dedupe]，排序由各查询入口按 [ENTRY_COMPARATOR] 统一。 */
    private fun merged(): List<SourceEntry> = dedupe(REGISTRY + externalEntries)

    /**
     * 装配 / 测试注入外部条目；入参不可变；内部完成行→条目映射、内置∪外部合并去重、
     * 确定性快照。重注入全量替换外部段；未注入 / 空表回退纯内置 [REGISTRY]，不抛、不返 null。
     */
    fun attachExternal(rows: List<AnomalySourceRow>) {
        val entries = mutableListOf<SourceEntry>()
        val traces = mutableListOf<ExternalRowTrace>()
        for (row in rows) {
            rowToEntry(row, traces)?.let { entries += it }
        }
        externalEntries = entries
        externalTraces = traces
    }

    /** 便捷重载：经 [AnomalySourceProvider] 取外部行；供给 null / 取数异常 / 空表回退纯内置。 */
    fun attachProvider(provider: AnomalySourceProvider?) {
        val rows = provider?.let { runCatching { it.loadExternalRows() }.getOrNull() }
            ?: emptyList()
        attachExternal(rows)
    }

    /** 测试 / 装配复位：清空外部段，回退纯内置 [REGISTRY]。 */
    fun resetExternalForTest() {
        externalEntries = emptyList()
        externalTraces = emptyList()
    }

    /**
     * 外部行 → [SourceEntry]；未登记类型 / 双有源基线冲突返回 null 并进留痕。
     * 标有源但字段不齐降级为兜底式条目，缺项进 [SourceEntry.missingFields]；禁空串冒充有源。
     */
    private fun rowToEntry(
        row: AnomalySourceRow,
        traces: MutableList<ExternalRowTrace>,
    ): SourceEntry? {
        val type = AnomalyType.values().firstOrNull { it.name == row.anomalyId.trim() }
        if (type == null) {
            traces += ExternalRowTrace(
                anomalyId = row.anomalyId,
                bookName = row.bookName,
                reasonKey = TRACE_UNKNOWN_TYPE,
                detail = "外部行类型未登记，不新增枚举条目",
            )
            return null
        }
        val anchor = AnomalyLexiconContract.SourceAnchor(
            bookName = row.bookName.trim(),
            sectionName = row.sectionName.trim(),
            lineNo = row.lineNo?.takeIf { it > 0 },
            quote = row.quote.trim(),
            sourceResolved = row.sourceResolved,
            fallbackReason = row.fallbackReason.orEmpty().trim(),
        )
        val missing = missingOf(anchor)
        val rowKey = "${type.name}|${anchor.bookName}|${anchor.sectionName}|${anchor.lineNo}|${anchor.quote}"
        val builtinConflict = REGISTRY.any { entry ->
            entry.isSourced &&
                "${entry.anomalyType.name}|${entry.bookName}|${entry.sectionName}|${entry.lineNo}|${entry.quote}" == rowKey
        }
        if (anchor.sourceResolved && builtinConflict) {
            traces += ExternalRowTrace(
                anomalyId = type.name,
                bookName = anchor.bookName,
                reasonKey = TRACE_CONFLICT_BASELINE,
                detail = "双有源同键冲突，保留内置测试基线锚点",
            )
            return null
        }
        if (anchor.sourceResolved && missing.isNotEmpty()) {
            traces += ExternalRowTrace(
                anomalyId = type.name,
                bookName = anchor.bookName,
                reasonKey = TRACE_MISSING_FIELDS,
                detail = missing.joinToString(","),
            )
        }
        return SourceEntry(type, anchor, missing)
    }

    // ─────────────────────────── 查询入口 ───────────────────────────

    /** 已登记异象类型全表（登记序，稳定）。 */
    val allTypes: List<AnomalyType> get() = TYPE_ORDER

    /**
     * ① 按异象类型取全部出处条目。
     * @param type 异象类型；null / 未知落 [SourceQuery.UnknownAnomaly]。
     */
    fun sourcesFor(type: AnomalyType?): SourceQuery {
        if (type == null) return SourceQuery.UnknownAnomaly("")
        val entries = merged().filter { it.anomalyType == type }.sortedWith(ENTRY_COMPARATOR)
        return SourceQuery.ByAnomaly(entries)
    }

    /**
     * ① 的字符串入口：按类型 wire 名（W251 枚举名）解析；空白 / 未登记落 UnknownAnomaly。
     */
    fun sourcesForName(anomalyId: String?): SourceQuery {
        val key = anomalyId?.trim().orEmpty()
        val matched = AnomalyType.values().firstOrNull { it.name == key }
            ?: return SourceQuery.UnknownAnomaly(key)
        return sourcesFor(matched)
    }

    /**
     * ③ 按书名（可选篇 / 卷）取异象清单与条数。
     * @param bookName 书名；空白 / 未登记落 [SourceQuery.UnknownBook]。
     * @param sectionName 篇名或卷名；null / 空串 = 不按篇卷过滤。
     */
    fun sourcesForBook(bookName: String?, sectionName: String? = null): SourceQuery {
        val book = bookName?.trim().orEmpty()
        if (book.isEmpty()) return SourceQuery.UnknownBook(book)
        val section = sectionName?.trim().orEmpty().ifEmpty { null }
        val entries = merged().filter {
            it.bookName == book && (section == null || it.sectionName == section)
        }.sortedWith(ENTRY_COMPARATOR)
        if (entries.isEmpty()) return SourceQuery.UnknownBook(book)
        return SourceQuery.ByBook(book, section, entries, entries.size)
    }

    /**
     * ② 原文片段反查异象类型。
     *
     * 匹配口径：先剥除标点 / 空白噪声，再双向包含匹配（原句含片段，或片段含原句）；
     * 命中位置区间映射回入参片段原文坐标；最长原句优先，同长按类型登记序。
     * 空串 / 纯标点落 [SourceQuery.EmptyQuote]；超 [MAX_QUOTE_LENGTH] 落
     * [SourceQuery.OversizedQuote]；不抛异常、不返 null。
     */
    fun reverseLookup(fragment: String?): SourceQuery {
        val raw = fragment ?: ""
        if (raw.isBlank()) return SourceQuery.EmptyQuote(REASON_EMPTY)
        if (raw.length > MAX_QUOTE_LENGTH) {
            return SourceQuery.OversizedQuote(raw.length, MAX_QUOTE_LENGTH)
        }
        val (norm, indexMap) = normalizeWithMap(raw)
        if (norm.isEmpty()) return SourceQuery.EmptyQuote(REASON_PUNCT_ONLY)

        val matches = mutableListOf<QuoteMatch>()
        val seen = mutableSetOf<String>()
        for (entry in merged()) {
            if (!entry.isSourced) continue
            val quoteNorm = normalize(entry.quote)
            if (quoteNorm.isEmpty()) continue
            val hit = locate(norm, quoteNorm) ?: continue
            val key = "${entry.anomalyType.name}|${entry.bookName}|${entry.lineNo}|${entry.quote}"
            if (!seen.add(key)) continue
            val start = indexMap[hit.first]
            val end = indexMap[hit.second - 1] + 1
            matches += QuoteMatch(entry.anomalyType, entry.anchor, start, end)
        }
        matches.sortWith(
            compareByDescending<QuoteMatch> { it.anchor.quote.length }
                .thenBy { TYPE_ORDER.indexOf(it.anomalyType) },
        )
        return SourceQuery.ByQuote(matches)
    }

    /** 筛出有源条目（供 B 段「只展示有源条目」开关）；不改动入参清单。 */
    fun sourcedOnly(entries: List<SourceEntry>): List<SourceEntry> =
        entries.filter { it.isSourced }

    // ─────────────────────────── 归一化辅助 ───────────────────────────

    /** 剥除标点 / 空白：仅保留字母数字（含汉字）；不改动入参。 */
    private fun normalize(text: String): String {
        val sb = StringBuilder()
        for (ch in text) if (ch.isLetterOrDigit()) sb.append(ch)
        return sb.toString()
    }

    /** 归一化并保留「归一化下标 → 原文下标」映射，供命中区间回映原文坐标。 */
    private fun normalizeWithMap(text: String): Pair<String, List<Int>> {
        val sb = StringBuilder()
        val map = mutableListOf<Int>()
        text.forEachIndexed { i, ch ->
            if (ch.isLetterOrDigit()) {
                sb.append(ch)
                map += i
            }
        }
        return sb.toString() to map
    }

    /**
     * 在归一化片段 [fragment] 中定位归一化原句 [quote]；双向包含。
     * @return 归一化坐标区间（左闭右开）；未命中返回 null。
     */
    private fun locate(fragment: String, quote: String): Pair<Int, Int>? {
        val direct = fragment.indexOf(quote)
        if (direct >= 0) return direct to direct + quote.length
        val inside = quote.indexOf(fragment)
        if (inside >= 0) return 0 to fragment.length
        return null
    }
}
