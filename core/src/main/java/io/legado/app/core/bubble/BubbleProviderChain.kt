package io.legado.app.core.bubble

/**
 * 气泡「六 Provider 优先级链与兜底裁决」纯 JVM 内核（A 段纯新增；core 侧只做链条与裁决，
 * 五个 Provider 本体由上层注入命中结果，本件不实现任何词表 / 档案 / 历法查询）。
 *
 * 〔规格回源〕`docs/落文-规格切片/切片-02-气泡协议.md:21`：
 * 统一入口 `BubbleResolver.resolve(paragraph, pos, anchor)` 按六级顺序问各 Provider，
 * 第一个非空返回；冲突规则「同位置多命中取更高优先级；同优先级取更长词；全空走 Missing
 * 兜底（允许「查网络 / 加入生字本」）」。本件把这条链从旧接线域剥离成可纯 JVM 单测的
 * 裁决内核：上层把各路 Provider 已查到的命中落成 [ProviderHit] 喂进来，本件只负责
 * 「该走哪一级、谁被淘汰、是否兜底、候选怎么排、要不要预取」。
 *
 * 〔六级顺序，冻结不许改〕切片 :21 原序：
 *  1. [Slot.DATE] 纪年 / 干支 / 朔望（正则先扫，最快）；
 *  2. [Slot.ALLUSION] 典故（2~4 字；已下划线优先命中）；
 *  3. [Slot.PERSON] 人名（档案命中且上下文 / 别名印证）；
 *  4. [Slot.PLACE] 地名（按 ContextAnchor 年代选层）；
 *  5. [Slot.WORD] 多字词（2~5 字，长词优先）；
 *  6. [Slot.CHAR] 单字（字义 + 说文 + 用例）。
 *
 * 〔裁决次序〕准入闸（位置覆盖 → 字段完整 → 置信档 → 人名印证 → 地名年代锚）→
 * 按槽位 rank 从 1 到 6 取首个可受理桶 → 桶内：已下划线优先 → 更长词 → 置信档更高 →
 * 级号稳定决胜 → 字典序收口（同输入两次调用结论逐字段一致，禁随机）。
 *
 * 〔边界口径〕空段 / 越界 / 标点位 / 超长段落落 [ChainOutcome.Rejected]；有候选但全部被
 * 准入闸淘汰落 [ChainOutcome.DataInsufficient]；六级皆空落 [ChainOutcome.Missing]，必带兜底
 * 动作集。禁 `null`、禁抛异常、禁静默降级。不读时钟 / 网络 / 文件，不引 UI 类型，不缓存，
 * 不计时延（冷启 ≤300ms / 热路径 ≤80ms 见切片 :21；本件只出预取判定，实测留 B 段）。
 */
object BubbleProviderChain {

    /** 段落超长拒绝阈值（字）：超此长度说明上层分段失败，交上层切段；兜底取值切片未给上限，取 10_000 字约一章单段上界。 */
    const val MAX_PARAGRAPH_CHARS: Int = 10_000

    /**
     * 链条裁决入口。
     *
     * @param paragraph 被点击的段落正文；空 / 纯空白落 [ChainOutcome.Rejected]。
     * @param pos 点击字符偏移（含）；越界落 [ChainOutcome.Rejected]。
     * @param anchor 当前书 / 章 / 年代候选锚；年代候选缺失时地名槽不可受理。
     * @param hits 上层各 Provider 注入的命中结果；空列表表示六级全空。
     * @param visited 同一位置 / 同一词是否已点按过；首次点字判需预取，后续点按走热路径。
     * @return 四态之一：[ChainOutcome.Resolved] / [ChainOutcome.Missing] /
     *   [ChainOutcome.Rejected] / [ChainOutcome.DataInsufficient]。
     */
    fun resolve(
        paragraph: String,
        pos: Int,
        anchor: BubbleAnchor,
        hits: List<ProviderHit>,
        visited: Boolean,
    ): ChainOutcome {
        // 边界一：段落为空或纯空白，连字符都没有，不补任何默认结论。
        if (paragraph.isBlank()) {
            return ChainOutcome.Rejected(
                reason = "段落为空，无点字可裁决",
                pos = pos,
                paragraphLength = paragraph.length,
            )
        }

        // 边界二：段落超长，不静默截断照算；显式拒绝并带回实际长度，交上层分段。
        if (paragraph.length > MAX_PARAGRAPH_CHARS) {
            return ChainOutcome.Rejected(
                reason = "段落 ${paragraph.length} 字超出超长阈值 $MAX_PARAGRAPH_CHARS，交上层分段",
                pos = pos,
                paragraphLength = paragraph.length,
            )
        }

        // 边界三：偏移越界（负 / 超末尾），不回退到邻近字硬出气泡。
        if (pos < 0 || pos >= paragraph.length) {
            return ChainOutcome.Rejected(
                reason = "点击偏移 $pos 越界（段落长度 ${paragraph.length}）",
                pos = pos,
                paragraphLength = paragraph.length,
            )
        }

        // 边界四：点位落在标点 / 空白上，标点不承担字词释义，不出气泡。
        val pointed = paragraph[pos]
        if (isPunctuationOrBlank(pointed)) {
            return ChainOutcome.Rejected(
                reason = "点位落在标点或空白「$pointed」上，不承担字词释义",
                pos = pos,
                paragraphLength = paragraph.length,
            )
        }

        val rejected = mutableListOf<RejectedCandidate>()
        val admitted = mutableListOf<ProviderHit>()

        // 准入闸逐条过：位置覆盖 → 字段完整 → 置信档 → 人名印证 → 地名年代锚；
        // 每条被淘汰都带原因留痕，可回源原始命中，不静默丢。
        for (hit in hits) {
            val gate = admissionGate(hit, anchor, paragraph.length, pos)
            if (gate == null) {
                admitted += hit
            } else {
                rejected += RejectedCandidate(hit = hit, reason = gate)
            }
        }

        // 六级皆空：注入侧一路命中都没有，走 Missing 兜底，必带可执行动作集。
        if (hits.isEmpty()) {
            return ChainOutcome.Missing(
                reason = "六级 Provider 均无命中，走 Missing 兜底",
                actions = defaultMissingActions(hasCharSignal = false),
                inspectedSlots = Slot.values().toList(),
                rejected = emptyList(),
            )
        }

        // 有信号但全部被准入闸淘汰：数据不足，不硬出结论；留痕交上层补数据后重查。
        if (admitted.isEmpty()) {
            val anchorMissing = rejected.any { it.reason == RejectReason.PLACE_NO_ANCHOR }
            val hasCharSignal = rejected.any { it.hit.slot == Slot.CHAR }
            return ChainOutcome.DataInsufficient(
                reason = "命中信号存在但全部未过准入闸，数据不足，不硬出字词",
                rejected = rejected.toList(),
                anchorMissing = anchorMissing,
                actions = defaultMissingActions(hasCharSignal),
            )
        }

        // 按槽位分桶，从最高优先级（rank 最小）起取首个非空桶；桶内排序收口到唯一选中。
        val bySlot = admitted.groupBy { it.slot }
        val winnerSlot = Slot.values().first { it in bySlot }
        val bucket = bySlot.getValue(winnerSlot)
        val winner = bucket.sortedWith(winnerComparator()).first()

        // 落选归因：更低槽位候选记「优先级低」；同桶落选按长度 / 置信 / 锁定 / 稳定决胜记因。
        val lowerPriority = admitted.filter { it.slot != winnerSlot }.map {
            RejectedCandidate(it, RejectReason.LOWER_PRIORITY)
        }
        val siblings = bucket.filter { it !== winner }.map { sibling ->
            RejectedCandidate(sibling, siblingDropReason(winner, sibling))
        }
        val allRejected = rejected.toList() + lowerPriority + siblings

        // 多义候选：选中命中自带的候选写法在前，同桶并列可切换候选附后；顺序即展示顺序。
        val ambiguous = buildAmbiguous(winner, bucket)

        return ChainOutcome.Resolved(
            selected = winner,
            rejected = allRejected,
            candidates = ambiguous,
            prefetch = if (visited) BubblePrefetch.REPEAT_HIT_CACHE else BubblePrefetch.FIRST_VISIT_PREFETCH,
        )
    }

    // ---- 内部实现 ----

    /**
     * 准入闸：返回淘汰原因；null 表示可受理。
     * 闸序固定：位置覆盖 → 字段完整 → 置信档 → 人名印证 → 地名年代锚。
     */
    private fun admissionGate(
        hit: ProviderHit,
        anchor: BubbleAnchor,
        paragraphLength: Int,
        pos: Int,
    ): RejectReason? {
        if (!coversPosition(hit, paragraphLength, pos)) {
            return RejectReason.NOT_COVERING_POS
        }
        if (!hit.fieldsComplete || hit.token.isBlank() || hit.length <= 0) {
            return RejectReason.FIELDS_INCOMPLETE
        }
        if (hit.confidence == ConfidenceTier.LOW) {
            return RejectReason.LOW_CONFIDENCE
        }
        if (hit.slot == Slot.PERSON && hit.aliasVerified != true) {
            // 人名缺别名 / 上下文印证：不在人名槽硬出，降级由地名 / 多字词槽承接。
            return RejectReason.PERSON_UNVERIFIED
        }
        if (hit.slot == Slot.PLACE && anchor.eraCandidates.none { it.isNotBlank() }) {
            // 缺年代锚：地名无法按年代选层，不猜古名今址。
            return RejectReason.PLACE_NO_ANCHOR
        }
        return null
    }

    /** 命中区间覆盖点击位：start 合法、长度与词长一致、区间落在段落内且覆盖 pos。 */
    private fun coversPosition(hit: ProviderHit, paragraphLength: Int, pos: Int): Boolean {
        val end = hit.start + hit.length
        return hit.start >= 0 && hit.length > 0 && end <= paragraphLength &&
            hit.token.length == hit.length && hit.start <= pos && pos < end
    }

    /** 桶内比较器：下划线优先 → 更长词 → 置信档高 → 级号 → 字典序；全程稳定，禁随机。 */
    private fun winnerComparator(): Comparator<ProviderHit> =
        compareBy<ProviderHit> { !it.underlined }
            .thenByDescending { it.length }
            .thenBy { it.confidence.rank }
            .thenBy { it.slot.rank }
            .thenBy { it.token }

    /** 同桶落选归因：与桶内比较器次序对齐——先看下划线锁定，再看长度，再看置信，最后稳定决胜。 */
    private fun siblingDropReason(winner: ProviderHit, sibling: ProviderHit): RejectReason =
        when {
            !sibling.underlined && winner.underlined -> RejectReason.UNDERLINED_LOCK
            sibling.length < winner.length -> RejectReason.SHORTER_SIBLING
            sibling.confidence.rank > winner.confidence.rank -> RejectReason.LOWER_CONFIDENCE_SIBLING
            else -> RejectReason.STABLE_TIEBREAK
        }

    /** 多义候选：选中自带写法在前；同桶其余可受理候选附后供一键切换。 */
    private fun buildAmbiguous(winner: ProviderHit, bucket: List<ProviderHit>): List<AmbiguousCandidate> {
        val out = mutableListOf<AmbiguousCandidate>()
        winner.candidates.forEach { alt ->
            out += AmbiguousCandidate(token = alt, slot = winner.slot, note = "同名 / 多义写法")
        }
        bucket.filter { it !== winner }.forEach { sibling ->
            out += AmbiguousCandidate(token = sibling.token, slot = sibling.slot, note = "同槽并列候选")
            sibling.candidates.forEach { alt ->
                out += AmbiguousCandidate(token = alt, slot = sibling.slot, note = "同名 / 多义写法")
            }
        }
        return out
    }

    /** Missing 兜底动作集：默认查网络 + 加入生字本；有单字弱信号时附「仅显示字义」。 */
    private fun defaultMissingActions(hasCharSignal: Boolean): List<MissingAction> {
        val actions = mutableListOf(MissingAction.WEB_SEARCH, MissingAction.ADD_NOTEBOOK)
        if (hasCharSignal) actions += MissingAction.SHOW_SENSE_ONLY
        return actions
    }

    /** 点位字符是否为标点或空白；标点不承担字词释义，空白断开词界。 */
    private fun isPunctuationOrBlank(c: Char): Boolean = when {
        c.isWhitespace() -> true
        else -> c in PUNCTUATION_CHARS
    }

    /** 句读 / 括注 / 分隔标点集合；汉字字母数字不在此列。 */
    private val PUNCTUATION_CHARS: Set<Char> = setOf(
        '。', '，', '、', '；', '：', '？', '！', '「', '」', '『', '』',
        '（', '）', '《', '》', '〈', '〉', '“', '”', '‘', '’', '…', '—',
        '·', ';', ':', '?', '!', ',', '.', '-', '/', '\\', '～', '％',
    )
}

/**
 * 上下文锚（纯数据；对应切片 :21 的 ContextAnchor，本件不引 app 域锚点类型）。
 *
 * @param bookTitle 当前书名，可空；空表示上层未注入。
 * @param chapter 当前章节，可空。
 * @param eraCandidates 候选年代层（如「春秋」「唐」）；空表表示缺年代锚，地名槽不可受理。
 */
data class BubbleAnchor(
    val bookTitle: String?,
    val chapter: String?,
    val eraCandidates: List<String> = emptyList(),
)

/**
 * 一路 Provider 注入的命中结果（不可变纯数据；本件不查词表，字段由上层 Provider 填实）。
 *
 * @param slot 命中槽位（六级之一）；裁决优先级以此为准。
 * @param token 命中词原文片段，如「鲁隐公元年」「晋」；空白按字段不全淘汰。
 * @param start 命中词在段落中的起始偏移（含）。
 * @param length 命中长度（字）；须与 [token] 长度一致，不一致按字段不全淘汰。
 * @param underlined 是否已下划线；典故槽内下划线优先命中，且不被单字槽拆开。
 * @param fieldsComplete 字段完整度；false 表示出处 / 别名 / 年代等必要字段缺项。
 * @param confidence 置信档：高 / 中可受理，低不进默认命中（总纲三源口径：低标待考·来源冲突）。
 * @param aliasVerified 人名别名 / 上下文印证标志；仅人名槽使用，其余槽传 null。
 * @param candidates 同名 / 多义候选写法，供气泡顶部一键切换（切片 :9 candidates 字段）。
 */
data class ProviderHit(
    val slot: Slot,
    val token: String,
    val start: Int,
    val length: Int,
    val underlined: Boolean,
    val fieldsComplete: Boolean,
    val confidence: ConfidenceTier,
    val aliasVerified: Boolean?,
    val candidates: List<String> = emptyList(),
)

/** 六级槽位；[rank] 即裁决优先级，数字小者先被调度，顺序冻结不许改。 */
enum class Slot(val rank: Int, val label: String) {

    /** 1. 纪年 / 干支 / 朔望：正则先扫，形状最确定。 */
    DATE(1, "纪年/干支/朔望"),

    /** 2. 典故：词表命中 2~4 字，已下划线优先。 */
    ALLUSION(2, "典故"),

    /** 3. 人名：档案 / CBDB 命中且上下文 / 别名印证。 */
    PERSON(3, "人名"),

    /** 4. 地名：按上下文锚年代选层。 */
    PLACE(4, "地名"),

    /** 5. 多字词：zh_ci 2~5 字，长词优先。 */
    WORD(5, "多字词"),

    /** 6. 单字：字义 + 说文 + 用例。 */
    CHAR(6, "单字"),
}

/** 置信三档；[rank] 小者置信高。低置信不进默认命中，留候选留痕。 */
enum class ConfidenceTier(val rank: Int) {

    /** 高：三源印证齐备，进默认命中。 */
    HIGH(0),

    /** 中：两源印证，标「待校」后可进默认命中。 */
    MEDIUM(1),

    /** 低：单源 / 来源冲突，标「待考」，不进默认命中。 */
    LOW(2),
}

/** Missing 兜底可执行动作；Missing 结论必带非空动作集，禁止空白态。 */
enum class MissingAction {

    /** 查网络：上层走在线检索通道（离线态由上层再兜，本件不触网）。 */
    WEB_SEARCH,

    /** 加入生字本：收入待日后复查清单。 */
    ADD_NOTEBOOK,

    /** 仅显示字义：不弹典故 / 人物 / 地名卡，只给单字字义。 */
    SHOW_SENSE_ONLY,
}

/** 落选原因枚举；每条被淘汰候选凭此回源是哪道闸 / 哪层比较出局。 */
enum class RejectReason {

    /** 命中区间不覆盖点击位。 */
    NOT_COVERING_POS,

    /** 必要字段缺项 / 词空白 / 长度非法。 */
    FIELDS_INCOMPLETE,

    /** 置信档为低，不进默认命中。 */
    LOW_CONFIDENCE,

    /** 人名缺别名 / 上下文印证，不在人名槽硬出。 */
    PERSON_UNVERIFIED,

    /** 地名缺年代锚，无法按年代选层。 */
    PLACE_NO_ANCHOR,

    /** 槽位优先级低于选中槽。 */
    LOWER_PRIORITY,

    /** 同槽词更短，长词优先出局。 */
    SHORTER_SIBLING,

    /** 同槽等长但置信档更低。 */
    LOWER_CONFIDENCE_SIBLING,

    /** 被已下划线典故锁定，不拆成短词 / 单字。 */
    UNDERLINED_LOCK,

    /** 同槽等长等置信，按级号 / 字典序稳定决胜出局。 */
    STABLE_TIEBREAK,
}

/** 一条落选留痕：原始命中 + 出局原因，可回源 Provider 与原始下标。 */
data class RejectedCandidate(
    val hit: ProviderHit,
    val reason: RejectReason,
)

/** 一条多义 / 并列候选写法；[note] 标注来源（同名多义 / 同槽并列）。 */
data class AmbiguousCandidate(
    val token: String,
    val slot: Slot,
    val note: String?,
)

/** 预取判定：首次点字需预取邻近候选；后续点按走热路径缓存，不重复预取。 */
enum class BubblePrefetch {

    /** 首次点字：冷路径，上层可预取邻近字词候选。 */
    FIRST_VISIT_PREFETCH,

    /** 后续点按：热路径，走既有缓存，不预取。 */
    REPEAT_HIT_CACHE,
}

/**
 * 链条裁决结论（sealed 四态；调用方按态分支，不允许把任一态读成 `null` 兜底）。
 *
 * 视觉样式、卡片跳转、缓存与预取的真实执行不在本件，归后置接线层。
 */
sealed class ChainOutcome {

    /**
     * 命中态：选出唯一可受理命中；落选清单 + 多义候选 + 预取判定齐备。
     *
     * @param selected 最终选中的 Provider 命中。
     * @param rejected 全部落选候选（准入闸淘汰 + 低槽位 + 同槽并列）。
     * @param candidates 多义 / 并列候选，顺序即展示顺序。
     * @param prefetch 首次 / 后续点按的预取判定。
     */
    data class Resolved(
        val selected: ProviderHit,
        val rejected: List<RejectedCandidate>,
        val candidates: List<AmbiguousCandidate>,
        val prefetch: BubblePrefetch,
    ) : ChainOutcome()

    /**
     * 兜底态：六级皆空。带可执行兜底动作集与过检槽位留痕，不留空白气泡。
     *
     * @param reason 兜底原因；非空带定位。
     * @param actions 可执行兜底动作集（查网络 / 加入生字本 / 仅显示字义）。
     * @param inspectedSlots 本次走过的槽位，供上层核对链路未短路。
     * @param rejected 准入闸淘汰留痕（注入侧有弱信号但未过闸时非空）。
     */
    data class Missing(
        val reason: String,
        val actions: List<MissingAction>,
        val inspectedSlots: List<Slot>,
        val rejected: List<RejectedCandidate>,
    ) : ChainOutcome()

    /**
     * 不可受理态：输入本身非法（空段 / 超长 / 越界 / 标点位）；不补默认字词结论。
     *
     * @param reason 非法定位说明；非空。
     * @param pos 被点偏移（回传供上层定位）。
     * @param paragraphLength 段落实际长度。
     */
    data class Rejected(
        val reason: String,
        val pos: Int,
        val paragraphLength: Int,
    ) : ChainOutcome()

    /**
     * 数据不足态：有命中信号但全部未过准入闸（字段不全 / 置信低 / 人名无印证 / 地名缺锚），
     * 不硬出字词；留痕交上层补数据后重查。
     *
     * @param reason 不足原因；非空。
     * @param rejected 逐条淘汰留痕。
     * @param anchorMissing 是否因年代锚缺失导致地名槽不可受理。
     * @param actions 兜底动作集；含单字弱信号时附「仅显示字义」。
     */
    data class DataInsufficient(
        val reason: String,
        val rejected: List<RejectedCandidate>,
        val anchorMissing: Boolean,
        val actions: List<MissingAction>,
    ) : ChainOutcome()
}
