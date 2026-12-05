package io.legado.app.core.bubble

/**
 * 气泡「上下文锚点消歧」纯 JVM 内核（气泡交互柱第四件；A 段纯新增，只落判定内核）。
 *
 * 〔规格回源〕`docs/落文-规格切片/切片-02-气泡协议.md`：
 *  - :21 地名条「按 ContextAnchor 年代选层」；人名条「上下文 / 别名印证」；
 *  - :21 §5 验收「点『晋』：读《左传》出『晋（诸侯国）』，候选含『晋（今山西晋城）』；
 *    读唐史出晋州」；
 *  - :22 人名「同名区分（《史记》里不止一个『张仪』这种要能分开）」；
 *  - :21 §5「点已下划线的典故词：出典故或出处，不拆成单字」。
 * 时空过滤口径回源 `docs/落文-规格切片/切片-05-点晋纪年时空联动.md:3`：
 * 「用时空上下文过滤——先靠纪年换算 + 人物朝代，锚定『当前这章是哪一年』；读《左传》
 * 锚到 -722~-453，就命中『春秋晋国』，把『唐以后的晋』全排掉」；:4「时间命中优先，
 * 其余同名收进『还有 N 个同名』让用户一键切」。
 *
 * 〔职责边界〕本件只做「同一词在不同书 / 不同章节指不同实体」的消歧判定：吃上层注入的
 * 候选实体清单与本书语境锚，出可解释打分排序结论。不做分词、不做几何排布、不查网络、
 * 不内置全量地名 / 人名表；词表、档案、历法查询归各 Provider 接线层。
 *
 * 〔可解释特征，冻结四组 + 两组基线〕不靠书名白名单：每条得分都挂 [AnchorFeature] 与
 * 文字留痕，上层可回源「这一分是年代区间、朝代标签、体裁还是共现实体给的」。
 *  1. [AnchorFeature.ERA_INTERVAL]：本章锚定公元年落在候选年代区间内；
 *  2. [AnchorFeature.ERA_LABEL]：本书朝代 / 年代标签与候选朝代标签相合；
 *  3. [AnchorFeature.GENRE]：本书体裁与候选体裁标签相合；
 *  4. [AnchorFeature.CO_OCCURRENCE]：候选共现实体名出现在窄窗正文或本章名册；
 *  5. [AnchorFeature.GEO_LEVEL]：地理层级与年代阶段相合（先秦封建诸侯国 vs 后世州县）；
 *  6. [AnchorFeature.SURFACE]：词面与候选本名 / 别名相合（身份基线核对，不单独定案）。
 *
 * 〔纯 JVM 口径〕不可变数据 + 纯函数；不依赖 Android / Compose / 网络 / 时钟 / 随机；
 * 同输入两次调用结论逐字段一致，并列按年代起 → 标签字典序 → 主键收口。
 */
object ContextAnchorResolver {

    /** 窄窗默认字数（前后各取字数）：规格未给窗长，兜底取前后各 12 字，够贴合同名共现又不撑长段。 */
    const val DEFAULT_WINDOW_CHARS: Int = 12

    /** 唯一命中门槛：总分 ≥ 此值才允许落 [AnchorVerdict.Unique]；低于此值只排序或转二次确认。 */
    const val UNIQUE_SCORE: Int = 4

    /** 唯一领先裕度：胜方须比次高至少高出此分，否则并列进 [AnchorVerdict.Ranked] 供切换。 */
    const val LEAD_MARGIN: Int = 2

    /** 弱信号门槛：最高分 ≥ 此值才可排序展示；低于此值判语境不足，交二次确认。 */
    const val WEAK_SCORE: Int = 2

    /** 先秦 / 后世分界年（公元前 221 年，秦统一）：地理层级相合性按此年切；兜底口径，非书名白名单。 */
    const val PRE_IMPERIAL_BOUNDARY_YEAR: Int = -221

    /**
     * 消歧入口。
     *
     * 校验次序：词面空白闸 → 候选域规整（字段不全者先剔除留痕）→ 硬排斥（年代区间不合）→
     * 逐候选打分 → 门槛裁决（唯一 / 排序 / 二次确认 / 无候选）→ 整词准入判定。
     * 任一非法维度落封闭 sealed 分支，禁 `null` 兜底、禁抛异常、静默降级。
     *
     * @param token 命中词面（原文片段，如「晋」「鲁隐公元年」「画蛇添足」）；空白落 [AnchorVerdict.Invalid]。
     * @param underlined 该词是否已被下划线；true 时整词锁定，禁止拆成单字。
     * @param book 本书语境锚（书名 / 作者 / 朝代 / 成书年代 / 本章锚年 / 体裁）；缺项允许 null 或空表。
     * @param window 命中位置上下文窄窗（前文 / 后文）；空串表示上层未注入窗文本。
     * @param roster 本章可辨实体名册（人名 / 地名写法），上层按章节注入；空表表示无共现名册。
     * @param candidates 上层注入的候选实体清单；空表表示档案 / 词典零命中，本件不内置全量表。
     * @return 密封结论五分支：[AnchorVerdict.Unique] / [AnchorVerdict.Ranked] /
     *   [AnchorVerdict.NeedConfirmation] / [AnchorVerdict.NoCandidate] / [AnchorVerdict.Invalid]。
     */
    fun resolve(
        token: String,
        underlined: Boolean,
        book: BookAnchor,
        window: ContextWindow,
        roster: List<String>,
        candidates: List<AnchorEntity>,
    ): AnchorVerdict {
        // 边界一：词面空白，属上层查询缺失；不拿空白词反推共现与年代。
        if (token.isBlank()) {
            return AnchorVerdict.Invalid(
                reason = "命中词面为空，须上层回传非空白查询词",
                admission = WordAdmission.Splittable("词面空白，不产生整词锁定"),
            )
        }

        // 候选规整：字段不全（主键 / 标签空白）先剔除留痕，不参与打分也不冒充同名候选。
        val valid = mutableListOf<AnchorEntity>()
        val dropped = mutableListOf<DroppedEntity>()
        for (entity in candidates) {
            if (entity.id.isBlank() || entity.label.isBlank()) {
                dropped += DroppedEntity(entity, DropReason.FIELDS_INCOMPLETE)
            } else {
                valid += entity
            }
        }

        // 边界二：注入候选为空，或全部字段不全——档案 / 词典零命中，落无候选缺失态。
        if (valid.isEmpty()) {
            return AnchorVerdict.NoCandidate(
                reason = "候选实体清单为空或全部字段不全，无同名对象可消歧",
                admission = WordAdmission.Splittable("无整词候选可锁定，可降级单字槽"),
                dropped = dropped.toList(),
            )
        }

        // 硬排斥：本章锚年已知且候选年代区间两端齐备、锚年落在区间外——年代不合，排出入选榜留痕。
        val eligible = mutableListOf<AnchorEntity>()
        for (entity in valid) {
            val mismatch = book.anchorYear?.let { year ->
                entity.eraStart != null && entity.eraEnd != null &&
                    (year < entity.eraStart || year > entity.eraEnd)
            } ?: false
            if (mismatch) {
                dropped += DroppedEntity(entity, DropReason.ERA_MISMATCH)
            } else {
                eligible += entity
            }
        }

        // 边界三：有注入信号但全部被年代硬排斥；不硬出对象，列被排斥清单交上层补年代锚后重查。
        if (eligible.isEmpty()) {
            return AnchorVerdict.NoCandidate(
                reason = "候选年代区间与本章锚年全部不合，年代锚不足，不硬出对象",
                admission = admissionOf(token, underlined, emptyList()),
                dropped = dropped.toList(),
            )
        }

        // 逐候选打分；每条分挂特征来源留痕，排序收口全程确定性。
        val scored = eligible.map { entity ->
            scoreOf(token, book, window, roster, entity)
        }.sortedWith(SCORDED_COMPARATOR)

        val best = scored.first()
        val second = scored.getOrNull(1)
        val signalMissing = book.anchorYear == null &&
            book.dynasty.isNullOrBlank() && book.eraLabels.isEmpty()

        val admission = admissionOf(token, underlined, eligible)

        // 裁决一：唯一命中——总分过门槛且领先次高达到裕度；次高缺席时按门槛独胜。
        val lead = second?.let { best.total - it.total } ?: UNIQUE_SCORE
        if (best.total >= UNIQUE_SCORE && lead >= LEAD_MARGIN) {
            return AnchorVerdict.Unique(
                winner = best,
                runnersUp = scored.drop(1),
                admission = admission,
                dropped = dropped.toList(),
            )
        }

        // 裁决二：有弱信号但领先不足——多候选按语境打分排序，交气泡「还有 N 种解释」一键切换。
        if (best.total >= WEAK_SCORE) {
            return AnchorVerdict.Ranked(
                ordered = scored,
                admission = admission,
                dropped = dropped.toList(),
            )
        }

        // 裁决三：语境不足（无锚年 / 朝代 / 年代标签，且最高分未过弱门槛）——不猜，列候选交二次确认。
        return AnchorVerdict.NeedConfirmation(
            reason = if (signalMissing) {
                "本书朝代 / 锚年 / 年代标签均缺项，语境不足，无法在同名对象间定案"
            } else {
                "语境特征得分不足弱信号门槛，同名对象并列待二次确认"
            },
            candidates = scored,
            admission = admission,
            dropped = dropped.toList(),
        )
    }

    // ---- 内部实现 ----

    /** 逐候选打分：六组特征各自出一笔可留痕贡献；负分特征照实记账，不藏不利证据。 */
    private fun scoreOf(
        token: String,
        book: BookAnchor,
        window: ContextWindow,
        roster: List<String>,
        entity: AnchorEntity,
    ): ScoredEntity {
        val contributions = mutableListOf<ScoreContribution>()

        // 特征一：年代区间相合——锚年落在候选起讫年内；区间一端未知时本笔不计分也不排斥。
        val year = book.anchorYear
        if (year != null && entity.eraStart != null && entity.eraEnd != null) {
            if (year >= entity.eraStart && year <= entity.eraEnd) {
                contributions += ScoreContribution(
                    AnchorFeature.ERA_INTERVAL,
                    ERA_INTERVAL_FULL,
                    "锚定公元年 $year 落在候选年代区间 ${entity.eraStart}~${entity.eraEnd} 内",
                )
            }
        }

        // 特征二：朝代标签相合——本书朝代或年代候选标签命中候选朝代标签；空标签不计分。
        val bookLabels = buildList {
            book.dynasty?.let { if (it.isNotBlank()) add(it) }
            addAll(book.eraLabels)
        }
        val entityLabel = entity.eraLabel
        if (entityLabel != null && bookLabels.any { it == entityLabel }) {
            contributions += ScoreContribution(
                AnchorFeature.ERA_LABEL,
                ERA_LABEL_MATCH,
                "本书朝代 / 年代标签「${bookLabels.joinToString("、")}」与候选朝代「$entityLabel」相合",
            )
        }

        // 特征三：体裁相合——本书体裁标签命中候选体裁标签清单；体裁缺项不计分。
        val bookGenre = book.genre
        if (!bookGenre.isNullOrBlank() && entity.genreTags.any { it == bookGenre }) {
            contributions += ScoreContribution(
                AnchorFeature.GENRE,
                GENRE_MATCH,
                "本书体裁「$bookGenre」与候选体裁标签相合",
            )
        }

        // 特征四：共现实体相合——候选共现名任一出现在窄窗正文或本章名册；窗口 / 名册皆空不计分。
        val visibleText = window.joined
        val hitCoNames = entity.coNames.filter { name ->
            name.isNotBlank() && (visibleText.contains(name) || roster.any { it == name })
        }
        if (hitCoNames.isNotEmpty()) {
            contributions += ScoreContribution(
                AnchorFeature.CO_OCCURRENCE,
                CO_OCCURRENCE_MATCH,
                "共现实体「${hitCoNames.joinToString("、")}」在窄窗 / 本章名册同现",
            )
        }

        // 特征五：地理层级与年代阶段相合——先秦阶段合封建诸侯国，后世阶段合州县今市；阶段不明或层级不明（UNSPECIFIED）不计分也不扣分。
        if (year != null && entity.geoLevel != null && entity.geoLevel != GeoLevel.UNSPECIFIED) {
            val preImperial = year < PRE_IMPERIAL_BOUNDARY_YEAR
            val compatible = if (preImperial) {
                entity.geoLevel == GeoLevel.FEUDAL_STATE
            } else {
                entity.geoLevel in IMPERIAL_GEO_LEVELS
            }
            if (compatible) {
                contributions += ScoreContribution(
                    AnchorFeature.GEO_LEVEL,
                    GEO_COMPATIBLE,
                    "锚年 $year 属${if (preImperial) "先秦" else "后世"}阶段，与地理层级 ${entity.geoLevel.wire} 相合",
                )
            } else {
                contributions += ScoreContribution(
                    AnchorFeature.GEO_LEVEL,
                    GEO_INCOMPATIBLE,
                    "锚年 $year 属${if (preImperial) "先秦" else "后世"}阶段，与地理层级 ${entity.geoLevel.wire} 不合",
                )
            }
        }

        // 特征六：词面基线——词面等于候选本名或别名；只做身份核对，不单独支撑唯一命中。
        if (token == entity.label || token in entity.aliases) {
            contributions += ScoreContribution(
                AnchorFeature.SURFACE,
                SURFACE_MATCH,
                "词面「$token」与候选本名 / 别名相合",
            )
        }

        val total = contributions.sumOf { it.points }
        return ScoredEntity(entity = entity, total = total, contributions = contributions)
    }

    /**
     * 整词准入判定：已下划线典故词整词锁定；否则存在整词候选（词面等于本名 / 别名）时锁定；
     * 无锁定信号时放行拆字，交单字槽承接。准入结论随任一裁决分支一并输出。
     */
    private fun admissionOf(token: String, underlined: Boolean, eligible: List<AnchorEntity>): WordAdmission {
        if (underlined) {
            return WordAdmission.WholeWordLocked("已下划线典故词，整词优先，禁止拆成单字")
        }
        val wholeHit = eligible.any { entity -> token == entity.label || token in entity.aliases }
        if (token.length >= 2 && wholeHit) {
            return WordAdmission.WholeWordLocked("整词候选命中，整词优先于拆字")
        }
        return WordAdmission.Splittable("无整词锁定信号，可降级单字槽出字义")
    }

    /** 排序收口：总分降序 → 年代起年升序（先出世者前）→ 标签字典序 → 主键字典序；禁随机。 */
    private val SCORDED_COMPARATOR: Comparator<ScoredEntity> =
        compareByDescending<ScoredEntity> { it.total }
            .thenBy { it.entity.eraStart ?: Int.MAX_VALUE }
            .thenBy { it.entity.label }
            .thenBy { it.entity.id }

    /** 后世地理层级集合：州 / 郡 / 县 / 今市；与先秦封建诸侯国对举。 */
    private val IMPERIAL_GEO_LEVELS: Set<GeoLevel> = setOf(
        GeoLevel.PREFECTURE,
        GeoLevel.COMMANDERY,
        GeoLevel.COUNTY,
        GeoLevel.MODERN_CITY,
    )

    // ---- 特征分值常量（注释说明用途与适用条件） ----

    /** 年代区间完整相合分值；锚年落在起讫年内才给。 */
    private const val ERA_INTERVAL_FULL: Int = 3

    /** 朝代标签相合分值；标签相等才给。 */
    private const val ERA_LABEL_MATCH: Int = 2

    /** 体裁相合分值；体裁标签相等才给。 */
    private const val GENRE_MATCH: Int = 1

    /** 共现实体相合分值；任一共现名同现即给，不按人数累加以免名册长短左右结论。 */
    private const val CO_OCCURRENCE_MATCH: Int = 2

    /** 地理层级相合加分；阶段与层级对举成立才给。 */
    private const val GEO_COMPATIBLE: Int = 1

    /** 地理层级不合扣分；与加分同笔记账，不利证据不留白。 */
    private const val GEO_INCOMPATIBLE: Int = -1

    /** 词面基线相合分值；仅身份核对，不单独定案。 */
    private const val SURFACE_MATCH: Int = 1
}

// ---- 输入语境模型 ----

/**
 * 本书语境锚（不可变纯数据；对应切片-02:21 的 ContextAnchor 书 / 章 / 年代侧，本件不引
 * app 域锚点类型）。缺项允许 null / 空表：缺什么维度，该维度就不计分，不补默认朝代。
 *
 * @param bookTitle 书名，如「左传」「资治通鉴」；上层未注入时 null。
 * @param author 作者；无考 null。
 * @param dynasty 本书朝代标签，如「春秋」「唐」；缺项 null。
 * @param compiledYear 成书年代（公元年，公元前负）；不可考 null。
 * @param anchorYear 本章锚定公元年（纪年换算上层注入，如鲁隐公元年 = -722）；缺项 null。
 * @param genre 体裁标签，如「编年」「纪传」「志怪」；缺项 null。
 * @param eraLabels 年代候选标签清单（纪年换算 / 人物朝代两路汇入）；空表表示缺年代锚。
 */
data class BookAnchor(
    val bookTitle: String? = null,
    val author: String? = null,
    val dynasty: String? = null,
    val compiledYear: Int? = null,
    val anchorYear: Int? = null,
    val genre: String? = null,
    val eraLabels: List<String> = emptyList(),
)

/**
 * 命中位置上下文窄窗（不可变纯数据）。[preceding] / [following] 为命中词前后若干字；
 * 规格未给窗长，兜底口径见 [ContextAnchorResolver.DEFAULT_WINDOW_CHARS]，由上层切段注入。
 *
 * @param preceding 命中词前文窄窗；空串表示未注入前文。
 * @param following 命中词后文窄窗；空串表示未注入后文。
 */
data class ContextWindow(
    val preceding: String,
    val following: String,
) {
    /** 窄窗拼合文本：共现实体核对只在窗内做，不外扫全章（全章出场归 [BubbleContextEnricher]）。 */
    val joined: String get() = preceding + following
}

// ---- 候选实体模型 ----

/** 实体类别：与气泡类型八值对齐；消歧层只做类别标注，不产气泡内容。 */
enum class AnchorKind(val wire: String) {

    /** 先秦诸侯国（如春秋晋）。 */
    STATE("诸侯国"),

    /** 地名 / 政区（州 / 郡 / 县 / 今市）。 */
    PLACE("地名"),

    /** 人名（同名区分归本件；别名归并归人物档案层）。 */
    PERSON("人名"),

    /** 典故 / 成语整词。 */
    ALLUSION("典故"),

    /** 纪年 / 年号 / 干支条目。 */
    ERA("纪年"),

    /** 其余类别兜底。 */
    OTHER("其他"),
}

/** 地理层级：先秦封建政体与后世州县今市对举，供年代阶段相合性核对。 */
enum class GeoLevel(val wire: String) {

    /** 封建诸侯国（先秦）。 */
    FEUDAL_STATE("诸侯国"),

    /** 州（后世高层政区，如晋州）。 */
    PREFECTURE("州"),

    /** 郡。 */
    COMMANDERY("郡"),

    /** 县。 */
    COUNTY("县"),

    /** 今址城市（现代地名参考层）。 */
    MODERN_CITY("今市"),

    /** 层级不明；不计相合性扣分。 */
    UNSPECIFIED("层级不明"),
}

/**
 * 一条候选实体（不可变纯数据；由上层 Provider / 档案层注入，本件不内置全量表）。
 *
 * @param id 实体主键（档案 / CBDB 收录号或本地条目号）；空白按字段不全剔除。
 * @param label 展示名，如「晋（诸侯国）」「晋州」。
 * @param kind 实体类别。
 * @param eraStart 年代起年（公元年，公元前负）；年代不可考 null，区间一端未知不做硬排斥。
 * @param eraEnd 年代讫年；同上。
 * @param eraLabel 朝代标签，如「春秋」「唐」；缺项 null。
 * @param geoLevel 地理层级；不明传 [GeoLevel.UNSPECIFIED]。
 * @param genreTags 体裁标签清单（如「编年」「纪传」）；无体裁标签为空表。
 * @param coNames 共现实体名清单（同书同章常并称的人 / 地）；供窄窗 / 名册共现核对。
 * @param aliases 别名 / 异写清单；词面命中别名视同身份相合。
 * @param source 出处标注（如「Harvard CBDB #xxx」「公版校本」）；缺源由上层补，本件不造来源。
 */
data class AnchorEntity(
    val id: String,
    val label: String,
    val kind: AnchorKind,
    val eraStart: Int? = null,
    val eraEnd: Int? = null,
    val eraLabel: String? = null,
    val geoLevel: GeoLevel = GeoLevel.UNSPECIFIED,
    val genreTags: List<String> = emptyList(),
    val coNames: List<String> = emptyList(),
    val aliases: List<String> = emptyList(),
    val source: String,
)

// ---- 打分留痕 ----

/** 打分特征维度：每笔得分都挂本枚举，保证结论可回源是哪组语境特征给的分。 */
enum class AnchorFeature(val wire: String) {

    /** 年代区间相合（锚年落在候选起讫年内）。 */
    ERA_INTERVAL("年代区间"),

    /** 朝代 / 年代标签相合。 */
    ERA_LABEL("朝代标签"),

    /** 体裁相合。 */
    GENRE("体裁"),

    /** 共现实体同现。 */
    CO_OCCURRENCE("共现实体"),

    /** 地理层级与年代阶段相合。 */
    GEO_LEVEL("地理层级"),

    /** 词面与本名 / 别名相合（身份基线）。 */
    SURFACE("词面"),
}

/**
 * 一笔打分贡献（不可变纯数据）。
 *
 * @param feature 特征维度。
 * @param points 分值；可为负（地理层级不合照实扣分）。
 * @param note 文字留痕：回源这笔分是怎么给的，供上层展示「依据」。
 */
data class ScoreContribution(
    val feature: AnchorFeature,
    val points: Int,
    val note: String,
)

/**
 * 一条打分后的候选（不可变纯数据）。
 *
 * @param entity 原始候选实体。
 * @param total 总分 = 各笔贡献分值之和。
 * @param contributions 逐笔特征留痕；空表表示六组特征均未命中（弱信号）。
 */
data class ScoredEntity(
    val entity: AnchorEntity,
    val total: Int,
    val contributions: List<ScoreContribution>,
)

/** 剔除原因枚举：每条被剔候选凭此回源是哪道闸出局。 */
enum class DropReason {

    /** 主键 / 标签字段空白，字段不全。 */
    FIELDS_INCOMPLETE,

    /** 年代区间与本章锚年不合，硬排斥。 */
    ERA_MISMATCH,
}

/** 一条剔除留痕：原始实体 + 出局原因，可回源上层注入记录。 */
data class DroppedEntity(
    val entity: AnchorEntity,
    val reason: DropReason,
)

// ---- 整词准入 ----

/**
 * 整词准入结论（sealed 两分支）：已下划线 / 整词候选命中时锁定整词，禁止拆单字；
 * 无锁定信号时放行拆字，交单字槽出字义。准入随消歧结论一并输出。
 */
sealed class WordAdmission {

    /**
     * 整词锁定：词作为整体释义，禁止拆成单字 / 短词。
     *
     * @param reason 锁定依据留痕（下划线典故 / 整词候选命中）。
     */
    data class WholeWordLocked(val reason: String) : WordAdmission()

    /**
     * 可拆字：无整词锁定信号，允许降级单字槽。
     *
     * @param reason 放行依据留痕。
     */
    data class Splittable(val reason: String) : WordAdmission()
}

// ---- 裁决结论 ----

/**
 * 消歧密封结论（sealed 五分支；调用方按态分支，不允许把任一态读成 `null` 兜底）。
 *
 * 视觉卡片、候选切换轮换、地图 / 人物卡跳转不在本件，归后置接线层与排布件。
 */
sealed class AnchorVerdict {

    /**
     * 唯一命中：总分过门槛且领先次高达裕度。
     *
     * @param winner 胜出候选（带逐笔得分留痕）。
     * @param runnersUp 落选并列候选（已排序），供「还有 N 种解释」切换。
     * @param admission 整词准入判定。
     * @param dropped 剔除 / 排斥留痕清单；年代不合 / 字段不全者凭此回源出局原因。
     */
    data class Unique(
        val winner: ScoredEntity,
        val runnersUp: List<ScoredEntity>,
        val admission: WordAdmission,
        val dropped: List<DroppedEntity>,
    ) : AnchorVerdict()

    /**
     * 多候选排序：有弱信号但领先不足；按语境打分降序排列，交上层一键切换。
     *
     * @param ordered 排序后候选清单（含逐笔留痕）。
     * @param admission 整词准入判定。
     * @param dropped 剔除 / 排斥留痕清单。
     */
    data class Ranked(
        val ordered: List<ScoredEntity>,
        val admission: WordAdmission,
        val dropped: List<DroppedEntity>,
    ) : AnchorVerdict()

    /**
     * 语境不足：朝代 / 锚年缺项或得分未过弱门槛，不猜定案；列候选交二次确认。
     *
     * @param reason 不足原因留痕；非空。
     * @param candidates 待确认候选（已排序）；可能为空表（信号整体缺失时）。
     * @param admission 整词准入判定。
     * @param dropped 剔除 / 排斥留痕清单。
     */
    data class NeedConfirmation(
        val reason: String,
        val candidates: List<ScoredEntity>,
        val admission: WordAdmission,
        val dropped: List<DroppedEntity>,
    ) : AnchorVerdict()

    /**
     * 无候选缺失态：注入清单为空、全部字段不全、或全部被年代硬排斥；不留空白气泡。
     *
     * @param reason 缺失原因留痕；非空。
     * @param admission 整词准入判定。
     * @param dropped 剔除 / 排斥留痕清单；可回源是哪一条因何出局。
     */
    data class NoCandidate(
        val reason: String,
        val admission: WordAdmission,
        val dropped: List<DroppedEntity>,
    ) : AnchorVerdict()

    /**
     * 不可受理态：输入本身非法（词面空白）；不补默认对象结论。
     *
     * @param reason 非法定位说明；非空。
     * @param admission 整词准入判定（非法输入不产生锁定）。
     */
    data class Invalid(
        val reason: String,
        val admission: WordAdmission,
    ) : AnchorVerdict()
}
