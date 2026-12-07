package io.legado.app.core.anomaly

/**
 * 古代文学天象异象「词表 + 事件裁决」内核（纯 JVM、纯函数、确定性，零平台依赖）。
 *
 * ## 职责边界（与既有 / 在飞内核的分工）
 *
 * 本件只做「词 / 句片段 → 异象事件裁决」：命中异象类型、涉及天体 id 列表、演出档、
 * 出处锚点四字段、置信档。不重算天文位置（归行星历表单件）、不排演出关键帧
 * （归异象演出编排件）、不做史源反向检索（归史源索引件）。不联网、不读文件、
 * 不读系统时钟、不取随机、不内置中文展示句；展示文案交宿主层 i18n。
 *
 * ## 口径回源
 *
 * - 最长匹配优先：同一条目多词形时取命中串最长者；单字「彗」「孛」「星」「日」
 *   一律不命中（沿切片-27 冲突 8「单字不进全局词典」口径）。
 * - 同句多异象确定性优先级：先重后轻（HEAVY > MEDIUM > LIGHT），同档按词表登记序；
 *   两条及以上并存落 [Verdict.Ambiguous]，给候选列表 + 推荐顺序 + 理由键。
 * - 边界（空串 / 纯标点 / 超长句 / 同一词重复出现 / 锚点缺字段 / 天体 id 未知 /
 *   上下文缺失 / 连续万次裁决）全部落 sealed 结论：禁抛运行时异常、禁返 null、
 *   禁静默择一、禁空白态。
 * - 确定性：同输入同输出；输出顺序只走 List 登记序，禁哈希遍历序参与输出。
 */
interface AnomalyLexiconContract {

    /**
     * 异象类型枚举（稳定 wire 名；展示名交宿主层文案表，本层不内置中文句）。
     */
    enum class AnomalyType {
        /** 荧惑守心：火星留守心宿二，大占。 */
        MARS_RETROGRADE_COR,

        /** 彗孛（彗星）犯 / 入北斗：孛扫北斗。 */
        COMET_BEIDOU,

        /** 日食：日为月掩。 */
        SOLAR_ECLIPSE,

        /** 月食：月为日地影所蔽。 */
        LUNAR_ECLIPSE,

        /** 五星连珠：五星聚于一宿 / 一线，祥瑞占。 */
        FIVE_PLANETS_ALIGN,

        /** 客星出：非常之星出于某宿。 */
        GUEST_STAR,

        /** 太白昼见：金星白昼见象，大占。 */
        VENUS_DAYLIGHT,

        /** 天狗：天狗星 / 坠陨妖星。 */
        SKY_DOG,

        /** 星陨（陨星）：星陨如雨 / 陨石。 */
        STAR_FALL,

        /** 景星：祥瑞之星见。 */
        AUSPICIOUS_STAR,
    }

    /**
     * 演出档三档：重 > 中 > 轻。档只裁决异象分量；镜头推远、帧预算与降档阶梯
     * 归演出编排件，本层不产绘制指令。
     */
    enum class ShowTier {
        /** 轻：祥瑞 / 小占，演出分量最轻。 */
        LIGHT,

        /** 中：常规天象异象。 */
        MEDIUM,

        /** 重：兵丧大占，演出分量最重。 */
        HEAVY,
    }

    /** 置信档：原文直证 / 近义推断 / 不可判。 */
    enum class Confidence {
        /** 仓内原文直证：锚点四字段齐全且可回源到书内原句。 */
        DIRECT_TEXT,

        /** 近义推断：词目据传统天象术语推定，仓内无直证锚点。 */
        NEAR_INFER,

        /** 不可判：锚点缺字段或天体 id 未知，证据不足。 */
        UNJUDGEABLE,
    }

    /**
     * 出处锚点四字段（书名 / 篇名或卷 / 行号 / 原句）+ 兜底标记。
     *
     * @param bookName 书名；空串即缺书名。
     * @param sectionName 篇名或卷名；空串即缺篇名。
     * @param lineNo 原文行号；null 或 ≤0 即缺行号。
     * @param quote 原句逐字摘录；空串即缺原句。
     * @param sourceResolved 仓内是否有原文出处；false 即兜底条目。
     * @param fallbackReason 兜底理由（内置占位 + 为什么）；有源条目为空串。
     */
    data class SourceAnchor(
        val bookName: String,
        val sectionName: String,
        val lineNo: Int?,
        val quote: String,
        val sourceResolved: Boolean,
        val fallbackReason: String,
    )

    /**
     * 单条命中裁决（不可变标量集；不持有可变集合，供帧状态直接消费）。
     *
     * @param type 异象类型。
     * @param bodies 涉及天体 id 列表；稳定键前缀 `body:`，未知天体占位见 [Contract.BODY_UNKNOWN]。
     * @param tier 演出档。
     * @param anchor 出处锚点四字段。
     * @param confidence 置信档；锚点缺字段或天体未知时降为 [Confidence.UNJUDGEABLE]。
     * @param matchedHeadword 实际命中的词表词（最长匹配口径）。
     * @param matchLength 命中串码点长度（最长匹配判据）。
     * @param unknownBodies 未能解析到已知天体的占位 id 清单；无则空表。
     * @param missingFields 锚点缺失字段键清单；无则空表。
     */
    data class MatchedAnomaly(
        val type: AnomalyType,
        val bodies: List<String>,
        val tier: ShowTier,
        val anchor: SourceAnchor,
        val confidence: Confidence,
        val matchedHeadword: String,
        val matchLength: Int,
        val unknownBodies: List<String>,
        val missingFields: List<String>,
    )

    /** 裁决结论 sealed：命中 / 未命中 / 歧义待选 / 不可受理输入；互斥，禁 null 兜底。 */
    sealed class Verdict {

        /** 唯一命中：[primary] 即首选；[matches] 保留同句全部命中（通常一条）。 */
        data class Hit(
            val primary: MatchedAnomaly,
            val matches: List<MatchedAnomaly>,
        ) : Verdict()

        /**
         * 多个异象并存：候选 + 确定性推荐顺序（候选下标列表，0 起）+ 理由键。
         * 推荐序先重后轻，同档按词表登记序；理由键见 [Contract] 常量。
         */
        data class Ambiguous(
            val candidates: List<MatchedAnomaly>,
            val recommendedOrder: List<Int>,
            val reasonKeys: List<String>,
        ) : Verdict()

        /** 词表未命中（含单字不命中口径）。 */
        object Miss : Verdict()

        /**
         * 不可受理输入；[reasonKey] 见 [Contract] 理由键常量。
         * 空串 / 纯标点 / 超长句一律落此分支，不抛异常、不返 null。
         */
        data class Rejected(val reasonKey: String) : Verdict()
    }

    /** 判定规则、常量与内置词表集中处（纯函数；阈值 / 键名单一来源，供单测逐例核对）。 */
    object Contract {

        // 输入字数上限：兜底取值。规格未给异象句上限；对齐切片-26 §六第 3 条「超长文本」
        // 边界口径取 2000 字，超出落 [Verdict.Rejected]，不截断、不静默择一。
        const val MAX_INPUT_CHARS: Int = 2000

        // 不可受理理由键。
        const val REASON_EMPTY: String = "input-empty"
        const val REASON_PUNCT_ONLY: String = "input-punctuation-only"
        const val REASON_TOO_LONG: String = "input-too-long"
        // 歧义推荐理由键。
        const val REASON_TIER_HEAVY_FIRST: String = "tier-heavy-first"
        const val REASON_LEXICON_ORDER_TIEBREAK: String = "lexicon-order-tiebreak"
        // 锚点缺失字段键（missingFields 取值，单测逐字断言）。
        const val FIELD_BOOK: String = "bookName"
        const val FIELD_SECTION: String = "sectionName"
        const val FIELD_LINE: String = "lineNo"
        const val FIELD_QUOTE: String = "quote"

        /** 未知天体占位 id；命中此占位的天体进 [MatchedAnomaly.unknownBodies]。 */
        const val BODY_UNKNOWN: String = "body:unknown"

        // 天体 id 稳定键；与历表 / 编排件对接时只认这套键，禁他处另造副本。
        const val BODY_SUN: String = "body:sun"
        const val BODY_MOON: String = "body:moon"
        const val BODY_MARS: String = "body:mars"
        const val BODY_VENUS: String = "body:venus"
        const val BODY_XINSU: String = "body:xinsu"
        const val BODY_BEIDOU: String = "body:beidou"
        const val BODY_FIVE_PLANETS: String = "body:five-planets"
        const val BODY_GUEST_STAR: String = "body:guest-star"
        const val BODY_COMET: String = "body:comet"
        const val BODY_FALLING_STAR: String = "body:falling-star"
        const val BODY_SKY_DOG: String = "body:sky-dog"
        const val BODY_AUSPICIOUS_STAR: String = "body:auspicious-star"

        /**
         * 词表内部条目（不可变）；登记序即同档并列时的确定性先后序。
         *
         * @param headwords 词形表，按长度降序登记；最长匹配优先。
         */
        private data class LexiconEntry(
            val type: AnomalyType,
            val headwords: List<String>,
            val bodies: List<String>,
            val tier: ShowTier,
            val anchor: SourceAnchor,
        )

        /** 内置异象词表（Kotlin 常量，不建外部数据文件；口径沿切片-27 冲突 7）。 */
        private val LEXICON: List<LexiconEntry> = listOf(
            LexiconEntry(
                type = AnomalyType.MARS_RETROGRADE_COR,
                headwords = listOf("荧惑守心"),
                bodies = listOf(BODY_MARS, BODY_XINSU),
                tier = ShowTier.HEAVY,
                anchor = SourceAnchor(
                    bookName = "",
                    sectionName = "",
                    lineNo = null,
                    quote = "",
                    sourceResolved = false,
                    fallbackReason = "该类型已有多条正史有源回源行经史源表（sources.tsv）同 anomalyId " +
                        "条目并入；本条为内核内置兜底描述占位，供外部锚点缺失时降级展示，" +
                        "非仓内无「荧惑守心」天象事件。",
                ),
            ),
            LexiconEntry(
                type = AnomalyType.COMET_BEIDOU,
                headwords = listOf("彗孛入北斗", "彗星入北斗", "孛入北斗", "星孛", "彗孛", "彗星", "孛星"),
                bodies = listOf(BODY_COMET, BODY_BEIDOU),
                tier = ShowTier.HEAVY,
                anchor = SourceAnchor(
                    bookName = "春秋左传",
                    sectionName = "春秋传（昭公十七年）",
                    lineNo = 3194,
                    quote = "冬，有星孛于大辰，西及汉。申须曰：“彗所以除旧布新也。”",
                    sourceResolved = true,
                    fallbackReason = "",
                ),
            ),
            LexiconEntry(
                type = AnomalyType.SOLAR_ECLIPSE,
                headwords = listOf("日有食之", "日食", "日蚀"),
                bodies = listOf(BODY_SUN, BODY_MOON),
                tier = ShowTier.MEDIUM,
                anchor = SourceAnchor(
                    bookName = "春秋左传",
                    sectionName = "春秋经（隐公三年）",
                    lineNo = 57,
                    quote = "【经】三年春王二月，己巳，日有食之。",
                    sourceResolved = true,
                    fallbackReason = "",
                ),
            ),
            LexiconEntry(
                type = AnomalyType.LUNAR_ECLIPSE,
                headwords = listOf("月为之食", "月食", "月蚀"),
                bodies = listOf(BODY_MOON, BODY_SUN),
                tier = ShowTier.MEDIUM,
                anchor = SourceAnchor(
                    bookName = "礼记",
                    sectionName = "昏义",
                    lineNo = 3490,
                    quote = "妇顺不修，阴事不得，适见于天，月为之食。",
                    sourceResolved = true,
                    fallbackReason = "",
                ),
            ),
            LexiconEntry(
                type = AnomalyType.FIVE_PLANETS_ALIGN,
                headwords = listOf("五星连珠", "五星聚", "连珠"),
                bodies = listOf(BODY_FIVE_PLANETS),
                tier = ShowTier.LIGHT,
                anchor = SourceAnchor(
                    bookName = "",
                    sectionName = "",
                    lineNo = null,
                    quote = "",
                    sourceResolved = false,
                    fallbackReason = "该类型已有多条正史有源回源行经史源表（sources.tsv）同 anomalyId " +
                        "条目并入；本条为内核内置兜底描述占位，供外部锚点缺失时降级展示，" +
                        "非仓内无「五星聚 / 五星连珠」天象事件。",
                ),
            ),
            LexiconEntry(
                type = AnomalyType.GUEST_STAR,
                headwords = listOf("有星出于", "星出于", "客星"),
                bodies = listOf(BODY_GUEST_STAR),
                tier = ShowTier.MEDIUM,
                anchor = SourceAnchor(
                    bookName = "春秋左传",
                    sectionName = "春秋传（昭公十年）",
                    lineNo = 3046,
                    quote = "【传】十年春，王正月，有星出于婺女。",
                    sourceResolved = true,
                    fallbackReason = "",
                ),
            ),
            LexiconEntry(
                type = AnomalyType.VENUS_DAYLIGHT,
                headwords = listOf("太白昼见", "太白昼", "昼见"),
                bodies = listOf(BODY_VENUS),
                tier = ShowTier.HEAVY,
                anchor = SourceAnchor(
                    bookName = "",
                    sectionName = "",
                    lineNo = null,
                    quote = "",
                    sourceResolved = false,
                    fallbackReason = "该类型已有多条正史有源回源行经史源表（sources.tsv）同 anomalyId " +
                        "条目并入；本条为内核内置兜底描述占位，供外部锚点缺失时降级展示，" +
                        "非仓内无「太白昼见」天象事件。",
                ),
            ),
            LexiconEntry(
                type = AnomalyType.SKY_DOG,
                headwords = listOf("天狗"),
                bodies = listOf(BODY_SKY_DOG),
                tier = ShowTier.HEAVY,
                anchor = SourceAnchor(
                    bookName = "",
                    sectionName = "",
                    lineNo = null,
                    quote = "",
                    sourceResolved = false,
                    fallbackReason = "该类型已有多条正史有源回源行经史源表（sources.tsv）同 anomalyId " +
                        "条目并入；本条为内核内置兜底描述占位，供外部锚点缺失时降级展示，" +
                        "非仓内无天狗坠陨 / 妖星事件。",
                ),
            ),
            LexiconEntry(
                type = AnomalyType.STAR_FALL,
                headwords = listOf("星陨如雨", "星陨", "陨星", "陨石"),
                bodies = listOf(BODY_FALLING_STAR),
                tier = ShowTier.MEDIUM,
                anchor = SourceAnchor(
                    bookName = "春秋左传",
                    sectionName = "春秋传（庄公七年）",
                    lineNo = 466,
                    quote = "夏，恒星不见，夜明也。星陨如雨，与雨偕也。",
                    sourceResolved = true,
                    fallbackReason = "",
                ),
            ),
            LexiconEntry(
                type = AnomalyType.AUSPICIOUS_STAR,
                headwords = listOf("景星见", "景星"),
                bodies = listOf(BODY_AUSPICIOUS_STAR),
                tier = ShowTier.LIGHT,
                anchor = SourceAnchor(
                    bookName = "春秋繁露",
                    sectionName = "王道第六（卷第四）",
                    lineNo = 41,
                    quote = "王正，则元气和顺，风雨时，景星见，黄龙下；",
                    sourceResolved = true,
                    fallbackReason = "",
                ),
            ),
        )

        /** 演出档权重：先重后轻排序用；数值只服务排序，不产绘制分量。 */
        private fun tierRank(tier: ShowTier): Int = when (tier) {
            ShowTier.LIGHT -> 1
            ShowTier.MEDIUM -> 2
            ShowTier.HEAVY -> 3
        }

        /**
         * 单条目匹配：取该条目下最长命中词形；未命中返回 null。
         * 词形按登记长度降序，同长取先登记者；不改动入参文本。
         */
        private fun matchEntry(entry: LexiconEntry, text: String): MatchedAnomaly? {
            var bestWord: String? = null
            var bestLen = 0
            for (word in entry.headwords) {
                val idx = text.indexOf(word)
                if (idx >= 0 && word.length > bestLen) {
                    bestWord = word
                    bestLen = word.length
                }
            }
            val word = bestWord ?: return null

            val missingFields = mutableListOf<String>()
            with(entry.anchor) {
                if (bookName.isEmpty()) missingFields.add(FIELD_BOOK)
                if (sectionName.isEmpty()) missingFields.add(FIELD_SECTION)
                if (lineNo == null || lineNo <= 0) missingFields.add(FIELD_LINE)
                if (quote.isEmpty()) missingFields.add(FIELD_QUOTE)
            }
            val unknownBodies = entry.bodies.filter { it == BODY_UNKNOWN }

            val confidence = when {
                unknownBodies.isNotEmpty() -> Confidence.UNJUDGEABLE
                !entry.anchor.sourceResolved -> Confidence.NEAR_INFER
                else -> Confidence.DIRECT_TEXT
            }

            return MatchedAnomaly(
                type = entry.type,
                bodies = entry.bodies,
                tier = entry.tier,
                anchor = entry.anchor,
                confidence = confidence,
                matchedHeadword = word,
                matchLength = bestLen,
                unknownBodies = unknownBodies,
                missingFields = missingFields,
            )
        }

        /**
         * 裁决入口：读者点中的词或句片段（可带上下文前后若干字）+ 可选当前书 id。
         *
         * @param text 点中的词 / 片段；null 按空串落 [Verdict.Rejected]。
         * @param bookId 当前书 id，可选；本期裁决不依赖书 id，缺省不降级，预留 B 段接线。
         * @return sealed 裁决；任何边界都不抛异常、不返 null。
         */
        fun resolve(text: String?, bookId: String? = null): Verdict {
            val raw = text ?: ""
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return Verdict.Rejected(REASON_EMPTY)
            if (trimmed.length > MAX_INPUT_CHARS) return Verdict.Rejected(REASON_TOO_LONG)
            if (!trimmed.any { it.isLetterOrDigit() }) return Verdict.Rejected(REASON_PUNCT_ONLY)

            val matches = mutableListOf<MatchedAnomaly>()
            for (entry in LEXICON) {
                matchEntry(entry, trimmed)?.let { matches.add(it) }
            }
            if (matches.isEmpty()) return Verdict.Miss
            if (matches.size == 1) {
                val only = matches.first()
                return Verdict.Hit(only, listOf(only))
            }

            // 多异象并存：先重后轻；同档按词表登记序（下标升序）。排序只走 List 下标，禁哈希序。
            val order = matches.indices.sortedWith(
                compareByDescending<Int> { tierRank(matches[it].tier) }
                    .thenBy { it },
            )
            return Verdict.Ambiguous(
                candidates = matches,
                recommendedOrder = order,
                reasonKeys = listOf(
                    REASON_TIER_HEAVY_FIRST,
                    REASON_LEXICON_ORDER_TIEBREAK,
                ),
            )
        }
    }
}
