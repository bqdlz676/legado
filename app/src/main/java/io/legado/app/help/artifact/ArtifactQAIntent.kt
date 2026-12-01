package io.legado.app.help.artifact

/**
 * 名物自然问句 → 检索意图解析（纯 JVM 内核，规则匹配，零网络、零 NLP 库、零平台依赖）。
 *
 * 为什么存在：问答面板拿到用户一句白话（如「剑出自哪一回」「剑与戟有何不同」），先要把它
 * 翻成结构化检索意图——问的是哪一类、目标是哪一名物 / 哪两名物、带哪些限定条件（章范围、
 * 人物、类目），再交给召回与排序链路。本件只做这一层句法解析，不读索引、不起线程、不联网。
 *
 * 〔分工口径（与 W136 扩词、W149 相近严格切界）〕
 * - W136 [io.legado.app.core.compute.QueryExpansion] 在召回之前把查询词扩成同义 / 称谓 /
 *   上下位检索词；本件**不扩词**：不生成同义词、上下位词、别称重写，抽到的实体原样保留。
 * - W149 [ArtifactSimilarity] 在命中之后做四路信号打分与降序排序；本件**不打分、不排序、
 *   不挑候选**：不算相似度、不出推荐名次，只把结构化意图交上层检索面板接线。
 * - 问答面板 UI（澄清弹窗、绢帛军图上色、暖金辉光、磨砂毛玻璃、动画交互）属表现层另单，
 *   本件不出绘制与交互。
 *
 * 〔边界口径〕问句为空、名物快照为空、快照条目空白、实体缺失、名物超上限、意图超上限、
 * 限定条件冲突、对比缺另一方，全部走 sealed 显式分支并带中文理由；禁 `null` 兜底、
 * 禁静默降级、禁猜默认意图、禁空白态。纯函数：不读时钟、不就地改入参；同输入两次调用
 * 结果逐字一致（实体按问句中首次出现序，意图按枚举登记序，不依赖哈希迭代序）。
 */
object ArtifactQAIntent {

    /**
     * 单问句可并列解析出的意图上限。
     *
     * 为什么是 2：一句话问两件事（如「是什么 + 出现几次」）尚可一次带出；三件及以上属
     * 提问本身发散，应拆分后分别检索，本件不硬塞第三条意图。
     */
    const val MAX_INTENTS: Int = 2

    /**
     * 单意图目标名物上限。
     *
     * 为什么是 2：对比类须恰好两名物，其余类单实体；第三名物属越界输入，显式拒绝而不是
     * 静默截掉。
     */
    const val MAX_ENTITIES: Int = 2

    /**
     * 章号中文数字小表：仅覆盖章回白话常见的一至二十；超出此表的中文章号按未识别处理，
     * 不猜读音与大写。阿拉伯数字章号直接由 [parseChapterNumber] 解析。
     */
    private val CN_CHAPTER_NUMBERS: Map<String, Int> = mapOf(
        "一" to 1, "二" to 2, "三" to 3, "四" to 4, "五" to 5,
        "六" to 6, "七" to 7, "八" to 8, "九" to 9, "十" to 10,
        "二十" to 20,
    )

    /** 章号区间正则：形如「第3回到第7回」「第三回至第七回」「第3~7回」。 */
    private val CHAPTER_RANGE_REGEX = Regex(
        "第([0-9]+|[一二三四五六七八九十]+)回?[到~至—-]第?([0-9]+|[一二三四五六七八九十]+)回?",
    )

    /** 单章号正则：形如「第3回」「第七回」；区间命中后不再重复计入单章集合。 */
    private val CHAPTER_SINGLE_REGEX = Regex("第([0-9]+|[一二三四五六七八九十]+)回")

    /**
     * 问答问法类别（六类封闭枚举）。[wire] 为中文展示名；[gloss] 一句释义供面板注记；
     * [patterns] 为内置规则词表——依据古典章回小说读者常见提问措辞收录，非 NLP 模型，
     * 未命中词表不向邻近措辞放宽猜测。
     *
     * 词表边界：[COUNT]「几回 / 几次」只匹配纯频次问法；位次问法「第几回」归 [TIMELINE]，
     * 两类词条互斥收录，避免一句「第几回出现」被同时判成统计与时序。
     */
    enum class QAIntentType(
        /** 中文展示名：面板澄清候选与意图徽标以此为准。 */
        val wire: String,
        /** 一句类别释义：写进意图来源注记，便于回读「这句凭什么被判成这一类」。 */
        val gloss: String,
        /** 规则匹配词表：问句包含任一词条即命中该类；词条按口语常见度收录。 */
        internal val patterns: List<String>,
    ) {
        /** 问出处：追问名物出自哪一回 / 出处章次。 */
        PROVENANCE("问出处", "追问名物出自哪一回或出处章次", listOf(
            "出自哪一回", "出自哪回", "出自哪", "出处何在", "哪一回出现", "哪回出现",
        )),

        /** 问释义：追问名物是什么 / 含义训释。 */
        DEFINITION("问释义", "追问名物是什么、指什么、作何解", listOf(
            "是什么", "指什么", "什么意思", "何为", "是何物", "作何解",
        )),

        /** 问关联：追问名物与谁同现 / 相伴登场。 */
        ASSOCIATION("问关联", "追问名物和谁一同出现、相伴登场", listOf(
            "一起出现", "一同出现", "同现", "相伴", "和谁", "与谁", "共现", "一同登场",
        )),

        /** 问对比：两名物对照异同；须恰好两个目标实体。 */
        COMPARISON("问对比", "两名物对照异同、区别与差别", listOf(
            "有何不同", "有什么不同", "区别何在", "相比", "对比", "差别", "不同之处",
        )),

        /** 问统计：追问出现次数 / 频次（不含位次先后）。 */
        COUNT("问统计", "追问出现次数或频次", listOf(
            "出现几次", "多少次", "多少回", "几次", "频次", "出现几回",
        )),

        /** 问时序：追问第几回出现 / 先后位次。 */
        TIMELINE("问时序", "追问第几回出现、先后位次与首末见", listOf(
            "第几回", "第几次", "首次出现", "先后", "什么时候出现", "何时出现", "时序位置",
        )),
        ;

        companion object {
            /** 按中文展示名或枚举名反查类别；未收录返回 null，不兜底猜默认类。 */
            fun byTag(tag: String): QAIntentType? =
                entries.firstOrNull { it.wire == tag || it.name == tag }
        }
    }

    /**
     * 章范围限定（不可变纯数据）。[from] / [to] 为解析到的章号；单侧缺失记 null，
     * 表示只限定起点或终点。章序归一（1 回折算 0 起始 seq）归上层，本件只保留原始章号。
     */
    data class ChapterRange(
        val from: Int?,
        val to: Int?,
    )

    /**
     * 限定条件快照（不可变纯数据）：章范围、人物、类目三路；未提取到的一路记 null。
     *
     * @param chapterRange 章范围限定；null 表示问句未限定章次。
     * @param person 人物限定（如「宝玉身边的剑」）；null 表示未限定人物。
     * @param category 类目限定（如「属于兵器类的剑」）；null 表示未限定类目。
     */
    data class Qualifiers(
        val chapterRange: ChapterRange?,
        val person: String?,
        val category: String?,
    ) {
        companion object {
            /** 空限定快照：三路皆 null，供未提取到任何限定时复用。 */
            val EMPTY: Qualifiers = Qualifiers(chapterRange = null, person = null, category = null)
        }
    }

    /**
     * 单条结构化检索意图（不可变纯数据，可解释）。
     *
     * @param type 问法类别，取 [QAIntentType] 六类之一。
     * @param entities 目标实体清单：单实体类为 1 条，对比类恰为 2 条；按问句中首次出现序。
     * @param qualifiers 限定条件快照（章范围 / 人物 / 类目）。
     */
    data class QAIntent(
        val type: QAIntentType,
        val entities: List<String>,
        val qualifiers: Qualifiers,
    )

    /**
     * 解析结论 sealed 四态；互斥，不返回 null、不裸抛、不静默降级。
     *
     * 判定优先级：硬伤（空问句 / 快照残缺 / 限定冲突 / 超上限）先落 [InsufficientData]；
     * 问法未命中或缺实体落 [NeedClarify] 并列可选项；单意图落 [Parsed]；两件可并列的意图
     * 落 [MultiIntent]。
     */
    sealed class QAResult {

        /** 正常解析：问句归入单一类别，实体与限定条件齐备；[intent] 为结构化意图。 */
        data class Parsed(val intent: QAIntent) : QAResult()

        /** 多意图并列：一句话命中两类可并存的问法；[intents] 按枚举登记序，[reason] 记并列口径。 */
        data class MultiIntent(val intents: List<QAIntent>, val reason: String) : QAResult()

        /** 需澄清：问法未归类、实体缺失或对比缺另一方；[candidates] 为可选意图类别，[reason] 记缺口。 */
        data class NeedClarify(val candidates: List<QAIntentType>, val reason: String) : QAResult()

        /** 数据 / 参数不足：问句空、快照空或条目空白、名物 / 意图超上限、限定条件冲突等；[reason] 带定位。 */
        data class InsufficientData(val reason: String) : QAResult()
    }

    /**
     * 解析主入口：问句归一 → 快照校验 → 限定条件提取 → 问法归类 → 实体抽取 → 意图装配。
     * 纯函数：同输入两次调用结果一致；不修改入参列表。
     *
     * @param question 用户自然问句；trim 后为空落 [QAResult.InsufficientData]。
     * @param artifactNames 名物正名快照：问句中的实体在其中做子串匹配；空清单落
     *   [QAResult.InsufficientData]，清单内空白条目一并拒绝。快照由上层库表折形注入，
     *   本件不反推正文、不做同名消歧。
     * @param personNames 人物称谓快照：人物限定在其中子串匹配；缺省空清单表示无人物可限定。
     * @param categories 类目标签快照：类目限定在其中子串匹配；缺省空清单表示无类目可限定。
     */
    fun parse(
        question: String,
        artifactNames: List<String>,
        personNames: List<String> = emptyList(),
        categories: List<String> = emptyList(),
    ): QAResult {
        val raw = question.trim()

        // 边界分支一：问句为空 / 纯空白，无句法可解析；与「有名物但问法不明」的澄清分支分开。
        if (raw.isEmpty()) {
            return QAResult.InsufficientData("问句为空 / 纯空白：无可解析的自然问句")
        }

        // 快照校验：名物清单空白条目属上层坏数据，显式拒绝，不以占位名混进实体抽取。
        artifactNames.forEachIndexed { index, name ->
            if (name.trim().isEmpty()) {
                return QAResult.InsufficientData(
                    "名物快照第 ${index + 1} 条为空白：须上层回传有效目标名物",
                )
            }
        }
        // 名物快照为空：没有可匹配的实体锚点，区别于「快照有但问句没提到」的实体缺失澄清分支。
        if (artifactNames.isEmpty()) {
            return QAResult.InsufficientData("名物快照为空：未注入任何候选名物，无法抽取目标实体")
        }

        // 限定条件提取：章范围 / 人物 / 类目；冲突（倒序区间、两条互斥单章）先落数据不足。
        val qualifierOutcome = extractQualifiers(raw, personNames, categories)
        when (qualifierOutcome) {
            is QualifierOutcome.Conflict -> return QAResult.InsufficientData(qualifierOutcome.reason)
            is QualifierOutcome.Ok -> Unit
        }
        val qualifiers = (qualifierOutcome as QualifierOutcome.Ok).qualifiers

        // 问法归类：按六类词表逐类扫描；未命中任何一类不猜邻近措辞，落需澄清并列出全量候选。
        val matchedTypes = QAIntentType.entries.filter { type ->
            type.patterns.any { raw.contains(it) }
        }
        if (matchedTypes.isEmpty()) {
            return QAResult.NeedClarify(
                candidates = QAIntentType.entries.toList(),
                reason = "问句未命中任何已登记问法词表，无法判定类别；请从候选意图中选择或改写提问",
            )
        }

        // 实体抽取：名物快照按子串命中，按问句中首次出现序去重；空清单落需澄清。
        val entities = extractEntities(raw, artifactNames)
        if (entities.isEmpty()) {
            return QAResult.NeedClarify(
                candidates = matchedTypes,
                reason = "问句未提及快照中的任何目标名物：实体缺失，需用户补全要查询的名物",
            )
        }
        // 名物超上限：第三名物不静默截掉，整条拒绝并说明上限口径。
        if (entities.size > MAX_ENTITIES) {
            return QAResult.InsufficientData(
                "目标名物 ${entities.size} 个超上限 $MAX_ENTITIES：对比至多两名物，其余类单实体",
            )
        }

        // 意图超上限：一句话命中三类及以上问法，属提问发散，应拆分；不硬塞第三条意图。
        if (matchedTypes.size > MAX_INTENTS) {
            return QAResult.InsufficientData(
                "并列意图 ${matchedTypes.size} 个超上限 $MAX_INTENTS：一句话问了多件事，请拆分后分别检索",
            )
        }

        // 对比类实体校验：必须恰好两名物；只识别到一名物时缺另一方，落需澄清并只留对比候选。
        matchedTypes.forEach { type ->
            if (type == QAIntentType.COMPARISON && entities.size < MAX_ENTITIES) {
                return QAResult.NeedClarify(
                    candidates = listOf(QAIntentType.COMPARISON),
                    reason = "对比意图须两名物对照，仅识别到「${entities.joinToString("、")}」，缺另一方",
                )
            }
        }

        val intents = matchedTypes.map { type ->
            QAIntent(type = type, entities = entities, qualifiers = qualifiers)
        }

        return when (intents.size) {
            1 -> QAResult.Parsed(intent = intents.first())
            else -> QAResult.MultiIntent(
                intents = intents,
                reason = "一句话并列命中 ${intents.size} 类问法，按枚举登记序分别带出检索意图",
            )
        }
    }

    // ---- 内部实现 ----

    /** 限定条件提取结果内部封闭态：[Ok] 带快照，[Conflict] 带冲突理由；不向调用方泄露。 */
    private sealed interface QualifierOutcome {
        data class Ok(val qualifiers: Qualifiers) : QualifierOutcome
        data class Conflict(val reason: String) : QualifierOutcome
    }

    /**
     * 提取三路限定条件。章范围先匹配区间正则，余下单章号入集合；两条互斥单章、倒序区间
     * 均判冲突。人物 / 类目按注入快照子串首匹配，未记 null。
     */
    private fun extractQualifiers(
        question: String,
        personNames: List<String>,
        categories: List<String>,
    ): QualifierOutcome {
        val rangeMatch = CHAPTER_RANGE_REGEX.find(question)
        var range: ChapterRange? = null
        val singleChapters = mutableListOf<Int>()

        if (rangeMatch != null) {
            val from = parseChapterNumber(rangeMatch.groupValues[1])
            val to = parseChapterNumber(rangeMatch.groupValues[2])
            if (from == null || to == null) {
                return QualifierOutcome.Conflict("章范围限定无法解析：区间章号未收录于数字 / 一至二十中文数字表")
            }
            if (from > to) {
                return QualifierOutcome.Conflict(
                    "限定条件冲突：章范围倒序（第 $from 回到第 $to 回），起点不得晚于终点",
                )
            }
            range = ChapterRange(from = from, to = to)
        } else {
            CHAPTER_SINGLE_REGEX.findAll(question).forEach { match ->
                parseChapterNumber(match.groupValues[1])?.let { singleChapters += it }
            }
            val distinctSingles = singleChapters.distinct()
            if (distinctSingles.size > 1) {
                return QualifierOutcome.Conflict(
                    "限定条件冲突：同时出现第 ${distinctSingles[0]} 回与第 ${distinctSingles[1]} 回" +
                        "两条互斥单章限定，须合并为一个区间或去掉其一",
                )
            }
            val single = distinctSingles.firstOrNull()
            if (single != null) range = ChapterRange(from = single, to = single)
        }

        val person = personNames.map { it.trim() }.firstOrNull { it.isNotEmpty() && question.contains(it) }
        val category = categories.map { it.trim() }.firstOrNull { it.isNotEmpty() && question.contains(it) }

        return QualifierOutcome.Ok(
            Qualifiers(chapterRange = range, person = person, category = category),
        )
    }

    /**
     * 实体抽取：快照名子串命中问句，按首次出现位置升序去重；同名归一以快照登记形为准，
     * 本件不做繁简 / 异体替换（归一口径由上层注入，见 W136 同口径说明）。
     */
    private fun extractEntities(question: String, artifactNames: List<String>): List<String> {
        return artifactNames.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { name ->
                val index = question.indexOf(name)
                if (index >= 0) name to index else null
            }
            .sortedBy { it.second }
            .map { it.first }
            .distinct()
            .toList()
    }

    /**
     * 章号解析：阿拉伯数字直取；中文数字查小表，覆盖「十一」至「十九」与整十；
     * 未收录返回 null，调用方按冲突 / 未识别处理，不猜换算。
     */
    private fun parseChapterNumber(token: String): Int? {
        token.toIntOrNull()?.let { return it }
        CN_CHAPTER_NUMBERS[token]?.let { return it }
        if (token.startsWith("十") && token.length == 2) {
            return 10 + (CN_CHAPTER_NUMBERS[token[1].toString()] ?: return null)
        }
        if (token.endsWith("十") && token.length == 2) {
            val tens = CN_CHAPTER_NUMBERS[token[0].toString()] ?: return null
            return tens * 10
        }
        return null
    }
}
