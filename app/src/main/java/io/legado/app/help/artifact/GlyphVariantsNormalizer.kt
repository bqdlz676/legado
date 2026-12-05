package io.legado.app.help.artifact

/**
 * 异体字 / 繁体字 / 通假字归一纯 JVM 归一器（A 段写码期纯新增，只落本文件与对应单测）。
 *
 * ## 职责边界（与 W58 名物建议、W57 人物档案的分工）
 *
 * - W58 [ArtifactSuggestContract] 内带两张轻量等价表（繁简 / 异体），只服务输入建议的
 *   检索放宽；W57 [PersonProfileMerge] 的 `normalizeText` 只剥首尾空白、书名号与内部空白，
 *   不做字形归一。那两件内的轻量归一保持原样，本件**不反向改既有件**。
 * - 本件是独立完整的字形归一器：名物建议、人物档案、引文校验等全链路在需要把异体 / 繁体 /
 *   通假归到正体时调用本层；调用方注入快照表亦可，内置表只覆盖古籍名物高频字，全量对照表
 *   属后续数据片，不在本单扩充。
 *
 * ## 归一顺序（前置分支拦截后置，顺序即优先级）
 *
 * 1. 文本空 / 纯空白 → [GlyphNormalizeResult.InsufficientData]；
 * 2. 四张表全部缺失 → [GlyphNormalizeResult.InsufficientData]；
 * 3. 整词命中（词表优先于逐字，避免逐字归一把连绵词 / 专名拆出怪词）；
 * 4. 通假命中（可两字对一字，长度变化记入映射）；
 * 5. 异体归正 → 6. 繁简归正；
 * 7. 字表皆不中：保留原字并记入 unknown；
 * 8. 候选超上限、词表与字表冲突、非法负长度走对应显式分支，禁 null 兜底、静默降级、空白态。
 *
 * 纯 JVM：不 import Android / Compose / ui 包，不联网，不读外部字表文件，三表一词表均为内置常量。
 */
object GlyphVariantsNormalizer {

    /**
     * 候选正体数量上界。超过则视为数据坏 / 表冲突失控，显式拒绝而非并列一长串不可读候选。
     * 依据：名物短词的正体候选在人工校订口径下不超过个位数；上界取 8，覆盖一字两读 / 两写
     * 的正常歧义，又能兜住表污染（同一原字挂几十条）的坏数据。
     */
    const val MAX_CANDIDATES: Int = 8

    /** 通假表单条原串最大长度（字）；超过此长度的通假归词表路径，不按两字通假扫。 */
    const val INTERCHANGEABLE_MAX_KEY_LENGTH: Int = 2

    // ---- 内置表（常量集中区，改口径只改这里并回读 KDoc 依据）----

    /**
     * 异体 / 俗体 → 正体等价映射。
     *
     * 依据：《通用规范汉字表》异体字整理口径与古籍名物常见古今字、异体字并存实例
     * （峯 / 峰、羣 / 群、菴 / 庵、谿 / 溪等）。等价只在字形层面归一，不做词义通假考订；
     * 未收录的异体字原样保留，不猜读音、不猜字形。
     */
    val VARIANT_TABLE: Map<Char, Char> = mapOf(
        '峯' to '峰', '羣' to '群', '菴' to '庵', '谿' to '溪', '崑' to '昆',
        '蹤' to '踪', '跡' to '迹', '嘆' to '叹', '眞' to '真', '俛' to '俯',
        '淚' to '泪', '煙' to '烟', '恠' to '怪', '鴈' to '雁',
    )

    /**
     * 繁体 → 简化常用字映射。
     *
     * 依据：《简化字总表》常用对应；本层只覆盖古籍名物名内高频字，不承担全量繁简词表。
     * 未收录的繁体字原样保留，不猜测简化方向（一简对多繁的回切不在本层做）。
     */
    val TRADITIONAL_SIMPLIFIED_TABLE: Map<Char, Char> = mapOf(
        '龍' to '龙', '鳳' to '凤', '鶴' to '鹤', '馬' to '马', '劍' to '剑',
        '樓' to '楼', '錦' to '锦', '雲' to '云', '魚' to '鱼', '鳥' to '鸟',
        '藥' to '药', '蘭' to '兰', '龜' to '龟', '號' to '号', '稱' to '称',
        '絲' to '丝', '燈' to '灯', '鐘' to '钟', '畫' to '画', '風' to '风',
        '蟲' to '虫', '嶺' to '岭', '橋' to '桥', '門' to '门', '學' to '学',
        '書' to '书', '見' to '见', '話' to '话', '駱' to '骆', '駝' to '驼',
        '瑪' to '玛', '崙' to '仑',
    )

    /**
     * 通假字 / 古今字 → 候选正体清单（原串可为一字或两字，故键为字符串）。
     *
     * 依据：先秦两汉文献常见通假实例（蚤通早、莫通暮、畔通叛、倍通背、曷通何、鄉通向）。
     * 通假依上下文而定，一条原串可挂多个候选正体；候选并列交上层按语境取舍，本层不擅定其一。
     * 候选清单至少一条；为空条目属坏表，入口前由表构造口径约束。
     */
    val INTERCHANGEABLE_TABLE: Map<String, List<String>> = mapOf(
        "蚤" to listOf("早"),
        "莫" to listOf("暮"),
        "畔" to listOf("叛"),
        "倍" to listOf("背"),
        "曷" to listOf("何"),
        "鄉" to listOf("向"),
    )

    /**
     * 整词 → 候选正体清单；整词优先于逐字归一。
     *
     * 依据：连绵词 / 专名逐字替换可能拆出怪词（如两字皆有繁体 / 异体时，逐字结果与词表正名
     * 不一致），故先按最长词前缀命中，命中后整段替换；未命中再退回逐字路径。
     */
    val WORD_TABLE: Map<String, List<String>> = mapOf(
        "鳳凰" to listOf("凤凰"),
        "崑崙" to listOf("昆仑"),
        "駱駝" to listOf("骆驼"),
        "瑪瑙" to listOf("玛瑙"),
    )

    /** 内置表汇总；调用方不传表时走此默认快照，本层不持有可变状态。 */
    val DEFAULT_TABLES: GlyphVariantTables = GlyphVariantTables(
        variant = VARIANT_TABLE,
        traditional = TRADITIONAL_SIMPLIFIED_TABLE,
        interchangeable = INTERCHANGEABLE_TABLE,
        words = WORD_TABLE,
    )

    /**
     * 归一入口。
     *
     * @param raw 原始文本串；空 / 纯空白走 [GlyphNormalizeResult.InsufficientData]，不扫表。
     * @param tables 字表 / 词表快照；缺省走 [DEFAULT_TABLES]。四张表全空属上层未灌表，显式拒绝。
     * @return 四态封闭结论，见 [GlyphNormalizeResult]；不返回 null，不取首条候选冒充唯一正体。
     */
    fun normalize(raw: String, tables: GlyphVariantTables = DEFAULT_TABLES): GlyphNormalizeResult {
        val text = raw.trim()

        // 边界一：空文本无字符可归一；纯空白与空串同属无内容，不造空白态结果。
        if (text.isEmpty()) {
            return GlyphNormalizeResult.InsufficientData("文本为空或纯空白，无可归一内容")
        }

        // 边界二：四张表全部缺失；未灌表时逐字路径必然全部 unknown，属配置坏数据，显式拒绝。
        if (tables.isEmpty()) {
            return GlyphNormalizeResult.InsufficientData(
                "异体 / 繁简 / 通假 / 词表全部缺失，无归一依据",
            )
        }

        val resolver = Resolver(tables)
        val outcome = resolver.scan(text)

        // 边界三：候选超上限；表污染或多义堆叠失控时并列拒绝，不刷超长候选清单。
        if (outcome.ambiguity.size > MAX_CANDIDATES) {
            return GlyphNormalizeResult.InsufficientData(
                "歧义候选 ${outcome.ambiguity.size} 条，超过上界 $MAX_CANDIDATES",
            )
        }

        // 边界四：非法长度。归一片段原串为空、或组装结果长度为负属实现 / 坏表错误，显式拒绝。
        if (outcome.mapping.any { it.from.isEmpty() } || outcome.builder.length < 0) {
            return GlyphNormalizeResult.InsufficientData(
                "归一映射存在非法空片段或负长度，原串=${text.length} 字",
            )
        }

        val normalizedText = outcome.builder.toString()

        return when {
            // 歧义优先：一词多正体或词表 / 字表冲突并列两套候选，原文保留在 text 供回读。
            outcome.ambiguity.isNotEmpty() -> GlyphNormalizeResult.AmbiguousNormalized(
                text = normalizedText,
                candidates = outcome.ambiguity,
                mapping = outcome.mapping,
            )
            // 部分归一：有字表皆不中的保留字，unknown 按首次出现顺序去重列回。
            outcome.unknown.isNotEmpty() -> GlyphNormalizeResult.PartialNormalized(
                text = normalizedText,
                unknown = outcome.unknown,
                mapping = outcome.mapping,
            )
            // 全部命中且唯一：正体文本 + 逐片段映射。
            else -> GlyphNormalizeResult.Normalized(
                text = normalizedText,
                mapping = outcome.mapping,
            )
        }
    }

    /**
     * 归一途径枚举；途径决定映射注记与上层是否展示「异体 / 繁体 / 通假 / 整词」标记。
     * 顺序固定，遍历与注记比对按此序，避免各分支顺序漂移。
     */
    enum class GlyphTableKind(val wire: String) {
        /** 整词命中：词表前缀，整段替换，优先级高于逐字。 */
        WORD("整词"),
        /** 通假命中：依上下文可能有多个候选正体，并列交上层取舍。 */
        INTERCHANGEABLE("通假"),
        /** 异体 / 俗体归正：字形等价替换。 */
        VARIANT("异体"),
        /** 繁体归简：简化字方向替换。 */
        TRADITIONAL_SIMPLIFIED("繁简"),
        ;
    }

    /**
     * 单片段归一映射记录。
     *
     * @param from 原字 / 原词片段（归一前）。
     * @param to 归一所到的正体（歧义时为当前采纳的展示候选，完整候选见结果态）。
     * @param table 命中的表类型，见 [GlyphTableKind]。
     * @param lengthDelta 长度变化：`to.length - from.length`；逐字等价为 0，
     *   通假两字对一字为负，整词扩写为正；负值如实记录，不夹取、不报负长度错。
     */
    data class GlyphMapping(
        val from: String,
        val to: String,
        val table: GlyphTableKind,
        val lengthDelta: Int,
    )

    /**
     * 归一输入快照表：四张内置表的可注入形态。调用方可在测试 / 上层库表折形时传入自定义表；
     * 不传即走 [DEFAULT_TABLES]。各表允许为空，但四张全空由入口显式拒绝。
     */
    data class GlyphVariantTables(
        val variant: Map<Char, Char>,
        val traditional: Map<Char, Char>,
        val interchangeable: Map<String, List<String>>,
        val words: Map<String, List<String>>,
    ) {
        /** 四表全空判定；空表组合（如只挂词表）合法，逐字路径自然落 unknown。 */
        fun isEmpty(): Boolean = variant.isEmpty() && traditional.isEmpty() &&
            interchangeable.isEmpty() && words.isEmpty()
    }

    /**
     * 归一结论四态封闭接口；禁 null、禁默认值兜底、禁静默降级。
     */
    sealed interface GlyphNormalizeResult {

        /**
         * 全部片段命中且正体唯一：[text] 为归一后正体串，[mapping] 记录每段原字→正体与所用表。
         */
        data class Normalized(
            val text: String,
            val mapping: List<GlyphMapping>,
        ) : GlyphNormalizeResult

        /**
         * 歧义归一：一词多正体，或词表与字表对同一跨度给出不一致结果；
         * [candidates] 并列全部候选（去重后按命中途径优先级 / 首次出现次序稳定排列），[text] 保留当前展示串。
         */
        data class AmbiguousNormalized(
            val text: String,
            val candidates: List<String>,
            val mapping: List<GlyphMapping>,
        ) : GlyphNormalizeResult

        /**
         * 部分归一：部分字在任何表中皆不中，[unknown] 按首次出现顺序去重列回原字；
         * 这些字原样保留在 [text] 中，不猜正体。
         */
        data class PartialNormalized(
            val text: String,
            val unknown: List<Char>,
            val mapping: List<GlyphMapping>,
        ) : GlyphNormalizeResult

        /** 数据 / 参数不足：空文本、表全缺、候选超上限、非法长度等；[reason] 非空，带定位口径。 */
        data class InsufficientData(val reason: String) : GlyphNormalizeResult
    }

    // ---- 内部实现：逐位扫描，词表优先，逐字兜底 ----

    /** 扫描中间结果：组装串、映射、unknown、歧义候选分桶收集，收口时按优先级落四态。 */
    private class Outcome(
        val builder: StringBuilder = StringBuilder(),
        val mapping: MutableList<GlyphMapping> = mutableListOf(),
        val unknown: MutableList<Char> = mutableListOf(),
        val ambiguity: MutableList<String> = mutableListOf(),
    )

    /** 逐位扫描器；持有注入表快照，无 IO、无可变外部状态，两次调用结果一致。 */
    private class Resolver(private val tables: GlyphVariantTables) {

        fun scan(text: String): Outcome {
            val outcome = Outcome()
            var i = 0
            while (i < text.length) {
                // 词 / 通假命中返回已消耗长度；逐字恒进一步。未推进位置会导致同一位死循环。
                val wordLen = matchWord(text, i, outcome)
                if (wordLen > 0) {
                    i += wordLen
                    continue
                }

                val interchangeLen = matchInterchangeable(text, i, outcome)
                if (interchangeLen > 0) {
                    i += interchangeLen
                    continue
                }

                i = matchChar(text, i, outcome)
            }
            // unknown 去重保序；歧义候选去重保首次出现次序，保证确定性（两次调用候选次序一致）。
            outcome.unknown.trimDuplicates()
            outcome.ambiguity.trimDuplicatesOrdered()
            return outcome
        }

        /** 整词命中：取从位置 i 起最长的词表前缀；返回已消耗长度，0 表示未命中。 */
        private fun matchWord(text: String, i: Int, outcome: Outcome): Int {
            val key = longestWordPrefix(text, i) ?: return 0
            val candidates = tables.words.getValue(key).distinct()

            if (candidates.size == 1) {
                val adopted = candidates.first()
                // 冲突判定：字表对同一跨度逐字归一若可得另一确定结果，词表与字表并列两套候选。
                val charResolution = resolveCharSpan(key)
                if (charResolution != null && charResolution != adopted) {
                    outcome.ambiguity.add(adopted)
                    outcome.ambiguity.add(charResolution)
                }
                appendMapping(outcome, key, adopted, GlyphTableKind.WORD)
            } else {
                outcome.ambiguity.addAll(candidates)
                appendMapping(outcome, key, key, GlyphTableKind.WORD)
            }
            return key.length
        }

        /** 通假命中：两字前缀优先于一字；返回已消耗长度，0 表示未命中。 */
        private fun matchInterchangeable(text: String, i: Int, outcome: Outcome): Int {
            for (len in INTERCHANGEABLE_MAX_KEY_LENGTH downTo 1) {
                if (i + len > text.length) continue
                val key = text.substring(i, i + len)
                val candidates = tables.interchangeable[key]?.distinct() ?: continue
                if (candidates.size == 1) {
                    appendMapping(outcome, key, candidates.first(), GlyphTableKind.INTERCHANGEABLE)
                } else {
                    outcome.ambiguity.addAll(candidates)
                    appendMapping(outcome, key, key, GlyphTableKind.INTERCHANGEABLE)
                }
                return len
            }
            return 0
        }

        /**
         * 逐字命中：异体 → 繁简顺序查表；皆不中则记 unknown 并保留原字。
         * @return 下一扫描位置（逐字恒为 i + 1）。
         */
        private fun matchChar(text: String, i: Int, outcome: Outcome): Int {
            val ch = text[i]
            val variantTo = tables.variant[ch]
            val traditionalTo = tables.traditional[ch]
            when {
                variantTo != null -> appendMapping(
                    outcome, ch.toString(), variantTo.toString(), GlyphTableKind.VARIANT,
                )
                traditionalTo != null -> appendMapping(
                    outcome, ch.toString(), traditionalTo.toString(), GlyphTableKind.TRADITIONAL_SIMPLIFIED,
                )
                else -> {
                    outcome.unknown.add(ch)
                    outcome.builder.append(ch)
                }
            }
            return i + 1
        }

        /** 词表最长前缀：遍历词表键，取从 i 起匹配且长度最大者；无命中返回 null。 */
        private fun longestWordPrefix(text: String, i: Int): String? {
            var best: String? = null
            for (key in tables.words.keys) {
                if (i + key.length > text.length) continue
                if (text.regionMatches(i, key, 0, key.length)) {
                    if (best == null || key.length > best.length) best = key
                }
            }
            return best
        }

        /**
         * 同一跨度的逐字归一结果，供词表 / 字表冲突比对；跨度内有任一字落 unknown 则返回 null，
         * 表示字表给不出确定结果，不与词表构成冲突。
         */
        private fun resolveCharSpan(span: String): String? {
            val out = StringBuilder(span.length)
            for (ch in span) {
                val to = tables.variant[ch] ?: tables.traditional[ch]
                if (to == null) return null
                out.append(to)
            }
            return out.toString()
        }

        /** 组装片段并登记映射；长度变化如实记入 lengthDelta，不夹取负值。 */
        private fun appendMapping(outcome: Outcome, from: String, to: String, table: GlyphTableKind) {
            outcome.builder.append(to)
            outcome.mapping.add(
                GlyphMapping(
                    from = from,
                    to = to,
                    table = table,
                    lengthDelta = to.length - from.length,
                ),
            )
        }

        /** 去重保序：unknown 按首次出现顺序保留。 */
        private fun MutableList<Char>.trimDuplicates() {
            val seen = HashSet<Char>()
            retainAll { seen.add(it) }
        }

        /** 歧义候选去重后保首次出现次序，候选次序确定可复现。 */
        private fun MutableList<String>.trimDuplicatesOrdered() {
            val dedup = distinct()
            clear()
            addAll(dedup)
        }
    }
}
