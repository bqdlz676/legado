package io.legado.app.core.bubble

/**
 * 气泡「内容装配」纯 JVM 内核（B-S8 闭环中段）。
 *
 * 〔规格回源〕切片-02:1-11 `BubbleContent` 十字段（kind / token / phonetic / headline /
 * body / detail / actions / candidates / source）；:21 各类型字段表（字 / 典故 / 人名 /
 * 地名 / 年号 五行 headline / body / detail / action）；:9 candidates 同名 / 多义候选；
 * :22 人名「本名 / 字 / 号 / 封号 / 生卒 / 一件最出名的事」；:23 纪年对照串。
 *
 * 〔职责边界〕
 *  - 本件只把「判定类型 + 消歧结论 + 注入事实包」装配成不可变 [BubbleContent]；
 *  - 类型判定归 [BubbleTypeClassifier]，优先级取舍归 [BubbleProviderChain]；
 *  - 同名消歧只消费 [ContextAnchorResolver] 结论，本件不自行判同名；
 *  - 动作装配归 [BubbleActionDispatcher]，本件actions 由内核回灌，不在此件造动作；
 *  - 不查词表 / 档案 / 历法，不触网，不读时钟。
 *
 * 〔缺源口径〕缺源可空字段为 null，不填空串占位；必要展示字段（headline / body）缺项时
 * 落 [ContentState.EmptyContent]，整包事实缺失落 [ContentState.MissingEntry]，不猜释义。
 */
object BubbleContentAssembler {

    /**
     * 装配一张命中气泡。
     *
     * @param typed 类型判定结论（家族 + 回挂 Kind）。
     * @param hit 链选中的 Provider 命中（词面 / 下划线 / 自带候选）。
     * @param packet 上层注入的事实包；null 表示档案 / 词典无结构化事实。
     * @param actions 已派发动作清单（由 [BubbleActionDispatcher] 产出回灌）。
     * @param verdict 消歧结论；null 表示该家族不走上同名消歧（字 / 词 / 名物直命中）。
     * @return 不可变 [BubbleContent]；展示降级态按缺源情况落 Ready / EmptyContent / MissingEntry。
     */
    fun assemble(
        typed: ClassifyOutcome.Typed,
        hit: ProviderHit,
        packet: BubbleFactPacket?,
        actions: List<BubbleAction>,
        verdict: AnchorVerdict?,
    ): BubbleContent {
        val token = hit.token.trim()
        val candidates = mergeCandidates(hit.candidates, verdict)

        val headline = packet?.headline?.takeIf { it.isNotBlank() } ?: token
        val body = packet?.body.orEmpty()
        val detail = packet?.detail?.takeIf { it.isNotBlank() } ?: headline
        val facts = packet?.facts ?: BubbleFacts()
        val source = packet?.source

        val state = when {
            packet == null -> ContentState.MissingEntry("本地档案 / 词典无「$token」结构化事实")
            headline.isBlank() || body.isBlank() -> ContentState.EmptyContent("「$token」必要展示字段（标题 / 释义）缺项")
            else -> ContentState.Ready
        }

        return BubbleContent(
            kind = typed.kind,
            token = token,
            phonetic = packet?.phonetic,
            headline = headline,
            body = body,
            detail = detail,
            actions = actions,
            candidates = candidates,
            source = source,
            display = BubbleDisplay(subtitle = packet?.subtitle, eraLabel = packet?.eraLabel),
            facts = facts,
            state = state,
        )
    }

    /**
     * 装配 Missing 兜底气泡（无命中出口）：只给占位词面与兜底文案，不带导航动作。
     *
     * @param token 兜底词面；空白时上层传「此处」。
     * @param reason 未命中定位说明；写入 detail 留痕。
     * @param source 出处标注；无出处传 null。
     */
    fun missing(token: String, reason: String, source: SourceRef? = null): BubbleContent = BubbleContent(
        kind = Kind.CHAR,
        token = token.ifBlank { "此处" },
        phonetic = null,
        headline = token.ifBlank { "此处" },
        body = "本地字词典未收录，可联网检索，或先收入生字本待日后复查。",
        detail = reason,
        actions = emptyList(),
        candidates = emptyList(),
        source = source,
        display = BubbleDisplay(subtitle = null, eraLabel = null),
        facts = BubbleFacts(),
        state = ContentState.MissingEntry(reason),
    )

    // ---- 内部实现 ----

    /** 候选归并：命中自带写法在前 → 消歧落选 / 待确认候选附后；保序去重，不塞假候选。 */
    private fun mergeCandidates(hitCandidates: List<String>, verdict: AnchorVerdict?): List<String> {
        val out = LinkedHashSet<String>()
        hitCandidates.forEach { alt ->
            val clean = alt.trim()
            if (clean.isNotBlank()) out += clean
        }
        verdict?.let { v ->
            when (v) {
                is AnchorVerdict.Unique -> v.runnersUp.forEach { out += it.entity.label }
                is AnchorVerdict.Ranked -> v.ordered.forEach { out += it.entity.label }
                is AnchorVerdict.NeedConfirmation -> v.candidates.forEach { out += it.entity.label }
                is AnchorVerdict.NoCandidate, is AnchorVerdict.Invalid -> Unit
            }
        }
        return out.filter { it.isNotBlank() }.toList()
    }
}

/**
 * 上层注入的事实包（不可变纯数据；词典 / 人物档案 / 地名库 / 纪年层查得后填入，
 * core 内核不自行查库）。缺源分项为 null，列表缺项为空列表，不猜、不补假数据。
 *
 * @param token 对应词面；与命中词一致，供回灌动作主键缺省时兜底。
 * @param phonetic 注音 / 拼音；无字库读音 null。
 * @param headline 一行摘要；无摘要由装配件回退词面。
 * @param body 气泡内 2~3 行解释；无释义为空串并落 EmptyContent。
 * @param detail 进半屏 sheet 的完整内容；无详情由装配件回退标题。
 * @param facts 分类型结构化事实（人物 / 地名 / 纪年 / 单字）；不适用组为 null。
 * @param source 出处标注；缺源 null。
 * @param placeId 地名主键；地名动作缺省回退词面时仍须可检索。
 * @param placeName 地名展示名（古名 / 今址）。
 * @param personId 人物库 / CBDB 主键；仅按名检索时 null。
 * @param personName 本名；别名归并到本名后填入。
 * @param relationCounterpart 关系另一端人物；无对端 null。
 * @param timelineYear 公元年（公元前负）；纪年换算缺源 null。
 * @param timelineLabel 轴标题（如「前722年 · 周平王49年」）。
 * @param artifactId 名物条目主键；名物动作载体缺此主键不落动作。
 * @param artifactType 名物类别 wire 名。
 * @param subtitle 副题二级摘要行；无二级行 null。
 * @param eraLabel 时代 / 朝代标注；缺年代锚 null。
 */
data class BubbleFactPacket(
    val token: String,
    val phonetic: String? = null,
    val headline: String? = null,
    val body: String? = null,
    val detail: String? = null,
    val facts: BubbleFacts = BubbleFacts(),
    val source: SourceRef? = null,
    val placeId: String? = null,
    val placeName: String? = null,
    val personId: String? = null,
    val personName: String? = null,
    val relationCounterpart: String? = null,
    val timelineYear: Int? = null,
    val timelineLabel: String? = null,
    val artifactId: String? = null,
    val artifactType: String? = null,
    val subtitle: String? = null,
    val eraLabel: String? = null,
)
