package io.legado.app.core.host.card

/**
 * 卡片模型归一纯函数契约（core 纯 JVM 内核 · 异构来源卡片 → 统一可展示模型）。
 *
 * 〔为什么需要本文件〕宿主层收到的卡片来自多条通路（书架缓存、检索结果、索引回灌、
 * 旧版兼容协议），同一张卡可能字段缺失、字段类型与槽位口径不符、同一卡被多通路重复
 * 推送、原始位次错乱。本契约把这些异构输入收口成一条纯函数：校验 → 降级留痕 → 去重
 * 合并 → 确定性排序，输出封闭四态结论；不就地改输入、不读时钟、不读全局、不抛运行时异常。
 *
 * 〔谁消费〕书架 / 发现页 / 搜索结果 / 名物索引等列表宿主：上游通路先把原始数据翻成
 * [RawCard]，经 [CardModelNormalizeContract.normalize] 出统一序列，再交
 * [CardListReducer] 做列表级增删排序；卡片内交互迁移仍回 [CardHostReducer] /
 * [CardHostContract]，本文件不碰 interaction / selected / expanded。
 *
 * 〔边界〕本文件不持有位图 / 字体 / 颜色类型；不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）；
 * 类型不符不靠反射猜转换，显式落成 [RawField.WrongType] 并整卡拒绝。
 *
 * 〔不可变承诺〕输入列表与 [RawCard] 字段不被改写；同一输入多次调用结果逐位一致；
 * 被拒卡片必须进 [NormalizeResult.Rejected] 并带原因，禁静默丢弃。
 */
object CardModelNormalizeContract {

    /**
     * 单批归一卡片数硬上限。
     *
     * 依据：列表宿主单屏可承载量级为百级；超出上限通常意味着上游批量协议错误或重复回灌，
     * 归一函数不在函数内截断砍卡片（砍功能违反项目规则），而是整批落 [InsufficientData]
     * 交上层重试 / 分页。阈值集中此处定义，不在分支里散落魔法数。
     */
    const val MAX_CARDS_PER_BATCH: Int = 1000

    /** 卡片类型封闭集合（与 [io.legado.app.core.component.ComponentKind.CARD] 族对应口径）。 */
    enum class RawCardKind {
        Book,
        Series,
        Person,
        Word,
        Place,
        Topic,
        Chapter,
        Note,
    }

    /**
     * 归一前的异构字段槽位值。
     *
     * 〔为什么用封闭密封而不是 `Any?`〕core 纯 JVM 不做反射、不做类型标记推断；
     * 来源给到非文本（数字 / 布尔 / 列表 / 嵌套对象）必须由上游通路显式翻成 [WrongType]，
     * 归一函数据此整卡拒绝，不静默把数字拼串当文本。
     */
    sealed interface RawField {
        /** 槽位缺失：上游通路未给该字段。 */
        data object Missing : RawField

        /** 文本槽位给到纯字符串（已剥离平台类型）。 */
        data class Text(val value: String) : RawField

        /**
         * 类型不符。
         *
         * @param expected 归一期望的槽位类型名（如 "text"）
         * @param actual 来源实际给到的类型名（上游通路回传的描述串，归一不解释取值）
         */
        data class WrongType(val expected: String, val actual: String) : RawField
    }

    /**
     * 宿主层收到的一张异构原始卡片（不可变快照；归一函数只读不改）。
     *
     * @param typeTag 类型标签原文（可能大小写漂移 / 拼写非法 / 未知类型）
     * @param stableKey 稳定标识原文（bookUrl / 条目 id 等）；null 或空白整卡拒绝
     * @param title 主标题槽位（必填）
     * @param subtitle 副标题槽位（可选）
     * @param badge 角标槽位（可选）
     * @param coverRef 封面引用槽位（可选，只存引用标识，不持有位图）
     * @param metaLines 元信息行槽位；顺序即原始渲染顺序
     * @param extras 变体专属键值透传（进度 / 阶段数 / 开关态等）；core 不解释取值
     * @param source 来源通路标识（书架 / 检索 / 缓存等）；多来源去重时留痕合并
     * @param declaredOrder 来源声明的原始位次；乱序重排的主排序键，位次越小越靠前
     */
    data class RawCard(
        val typeTag: String,
        val stableKey: String?,
        val title: RawField,
        val subtitle: RawField,
        val badge: RawField,
        val coverRef: RawField,
        val metaLines: List<RawField>,
        val extras: Map<String, RawField>,
        val source: String,
        val declaredOrder: Int,
    )

    /**
     * 归一后的统一卡片模型。
     *
     * @param kind 归一识别出的卡片类型
     * @param key 归一后的稳定键（折叠空白后的稳定标识；大小写不折叠，键多为 url / id 且大小写有语义）
     * @param content 统一内容快照（口径同 [CardHostContract.CardContent]）
     * @param sources 合并后的全部来源通路标识（多来源去重保留留痕，不静默抹除出处）
     * @param order 来源声明位次（排序与回读用）
     */
    data class NormalizedCard(
        val kind: RawCardKind,
        val key: String,
        val content: CardHostContract.CardContent,
        val sources: List<String>,
        val order: Int,
    )

    /**
     * 单槽位缺损记录（[Degraded] 的缺损清单逐条可回源）。
     *
     * @param field 槽位名（title / subtitle / badge / cover-ref / meta-lines / extras:<键>）
     * @param reason 缺损原因中文短句，可直接展示给上层核对
     */
    data class FieldIssue(val field: String, val reason: String)

    /**
     * 被拒卡片留痕：原文快照 + 拒绝原因；禁静默丢弃，每条拒绝都必须可回读。
     */
    data class RejectedCard(val raw: RawCard, val reason: String)

    /** 归一批次封闭结论：齐全 / 降级可展示 / 整批拒绝 / 数据不足 四态互斥，禁 `null`。 */
    sealed interface NormalizeResult {

        /**
         * 齐全归一：保留下来的卡片全部槽位完整，无缺损。
         *
         * @param cards 归一序列（已去重、确定性排序）
         * @param rejected 同批被拒卡片（非空也不混入 `cards`，逐条带原因）
         */
        data class Normalized(
            val cards: List<NormalizedCard>,
            val rejected: List<RejectedCard>,
        ) : NormalizeResult

        /**
         * 降级可展示：至少一张卡片缺可选槽位，仍可展示；缺损逐条记在 [issues]。
         *
         * @param cards 归一序列
         * @param issues 缺损字段清单（按槽位名 + 原因确定性排序去重）
         * @param rejected 同批被拒卡片
         */
        data class Degraded(
            val cards: List<NormalizedCard>,
            val issues: List<FieldIssue>,
            val rejected: List<RejectedCard>,
        ) : NormalizeResult

        /**
         * 整批不可展示：保留序列为空，全部卡片被拒。
         *
         * @param reason 整批汇总原因
         * @param rejected 逐张被拒记录（原因逐条见此）
         */
        data class Rejected(
            val reason: String,
            val rejected: List<RejectedCard>,
        ) : NormalizeResult

        /**
         * 数据不足：输入为空，或批次超 [MAX_CARDS_PER_BATCH] 硬上限；待上游补齐 / 分页后重试，
         * 本态不猜默认列表。
         */
        data class InsufficientData(val reason: String) : NormalizeResult
    }

    /**
     * 类型标签 → 卡片类型登记册（唯一事实源；新增类型必须在此补一条，装配层与测试同取此表）。
     * 标签匹配口径：折叠空白后小写比对——协议标签大小写不敏感；稳定键不做大小写折叠
     * （见 [NormalizedCard.key] 的口径说明）。
     */
    private val KIND_TAGS: Map<String, RawCardKind> = mapOf(
        "book" to RawCardKind.Book,
        "series" to RawCardKind.Series,
        "person" to RawCardKind.Person,
        "word" to RawCardKind.Word,
        "place" to RawCardKind.Place,
        "topic" to RawCardKind.Topic,
        "chapter" to RawCardKind.Chapter,
        "note" to RawCardKind.Note,
    )

    /** 连续空白折叠正则：标题 / 键 / 来源串统一压成单空格，避免「双空格 + 换行」造成同键两写。 */
    private val WHITESPACE = Regex("\\s+")

    /**
     * 纯函数归一：异构原始卡片批次 → 统一模型序列。
     *
     * 处理顺序：空 / 超限闸 → 逐卡类型与字段校验 → 可选槽缺损留痕 → 同键多来源合并 →
     * 确定性排序。任一前置闸命中即落对应封闭态，不继续向下折算。
     */
    fun normalize(rawCards: List<RawCard>): NormalizeResult {
        if (rawCards.isEmpty()) {
            return NormalizeResult.InsufficientData("输入卡片列表为空，无可归一数据")
        }
        if (rawCards.size > MAX_CARDS_PER_BATCH) {
            return NormalizeResult.InsufficientData(
                "批次卡片数 ${rawCards.size} 超硬上限 $MAX_CARDS_PER_BATCH，待上游分页后重试",
            )
        }

        val accepted = mutableListOf<Accepted>()
        val rejected = mutableListOf<RejectedCard>()

        rawCards.forEachIndexed { index, raw ->
            when (val verdict = verdictOf(raw, index)) {
                is CardVerdict.Accepted -> accepted += Accepted(verdict.card, verdict.issues, index)
                is CardVerdict.Rejected -> rejected += RejectedCard(raw, verdict.reason)
            }
        }

        if (accepted.isEmpty()) {
            return NormalizeResult.Rejected(
                reason = "整批 ${rawCards.size} 张卡片全部被拒，无可展示卡片",
                rejected = rejected.toList(),
            )
        }

        val merged = dedupe(accepted)
        val cards = merged.sortedWith(RepresentativeOrderComparator).map { it.card }
        val issues = merged.flatMap { it.issues }
            .distinct()
            .sortedWith(Comparator { a, b ->
                val fieldCmp = a.field.compareTo(b.field)
                if (fieldCmp != 0) fieldCmp else a.reason.compareTo(b.reason)
            })

        return if (issues.isEmpty()) {
            NormalizeResult.Normalized(cards, rejected.toList())
        } else {
            NormalizeResult.Degraded(cards, issues, rejected.toList())
        }
    }

    /** 逐卡判定内部通路：接受（带缺损清单）/ 拒绝（带原因）。 */
    private sealed interface CardVerdict {
        data class Accepted(val card: NormalizedCard, val issues: List<FieldIssue>) : CardVerdict
        data class Rejected(val reason: String) : CardVerdict
    }

    /** 内部接受项：归一卡片 + 本卡缺损清单 + 原始输入位次（排序兜底键用，不出本文件）。 */
    private data class Accepted(
        val card: NormalizedCard,
        val issues: List<FieldIssue>,
        val inputIndex: Int,
    )

    /** 逐卡校验：类型登记 → 类型不符闸 → 稳定键 → 必填标题 → 可选槽缺损留痕。 */
    private fun verdictOf(raw: RawCard, index: Int): CardVerdict {
        val kind = KIND_TAGS[foldText(raw.typeTag).lowercase()]
            ?: return CardVerdict.Rejected("未知卡片类型：标签「${raw.typeTag}」未登记")

        wrongTypeOf(raw.title)?.let { return reject("title", it) }
        wrongTypeOf(raw.subtitle)?.let { return reject("subtitle", it) }
        wrongTypeOf(raw.badge)?.let { return reject("badge", it) }
        wrongTypeOf(raw.coverRef)?.let { return reject("cover-ref", it) }
        raw.metaLines.forEachIndexed { lineIndex, field ->
            wrongTypeOf(field)?.let { return reject("meta-lines#$lineIndex", it) }
        }
        raw.extras.forEach { (key, field) ->
            wrongTypeOf(field)?.let { return reject("extras:$key", it) }
        }

        val key = normalizeKey(raw.stableKey)
            ?: return CardVerdict.Rejected("稳定标识缺失或空白，无法确定性去重与排序")

        val titleText = foldText((raw.title as? RawField.Text)?.value ?: "")
        if (titleText.isEmpty()) {
            return CardVerdict.Rejected("主标题缺失或为空白，卡片不可展示")
        }

        val issues = mutableListOf<FieldIssue>()
        val subtitleText = optionalText(raw.subtitle, "subtitle", issues)
        val badgeText = optionalNullable(raw.badge, "badge", issues)
        val coverText = optionalNullable(raw.coverRef, "cover-ref", issues)

        val metaLines = raw.metaLines.mapNotNull { field ->
            val text = foldText((field as? RawField.Text)?.value ?: "")
            text.takeIf { it.isNotEmpty() }
        }
        if (metaLines.isEmpty()) {
            issues += FieldIssue("meta-lines", "元信息行缺失或全部为空白")
        }

        val extras = mutableMapOf<String, String>()
        raw.extras.forEach { (entryKey, field) ->
            val text = foldText((field as? RawField.Text)?.value ?: "")
            if (text.isEmpty()) {
                issues += FieldIssue("extras:$entryKey", "变体专属槽 $entryKey 缺失或为空白")
            } else {
                extras[entryKey] = text
            }
        }

        val sourceText = foldText(raw.source).ifEmpty { "source#$index" }
        val card = NormalizedCard(
            kind = kind,
            key = key,
            content = CardHostContract.CardContent(
                title = titleText,
                subtitle = subtitleText,
                badge = badgeText,
                coverRef = coverText,
                metaLines = metaLines,
                extras = extras.toMap(),
            ),
            sources = listOf(sourceText),
            order = raw.declaredOrder,
        )
        return CardVerdict.Accepted(card, issues.toList())
    }

    /** 取类型不符记录；文本 / 缺失槽位返回 null 继续向下校验。 */
    private fun wrongTypeOf(field: RawField): RawField.WrongType? =
        field as? RawField.WrongType

    /** 类型不符拒绝结论：槽位 + 期望类型 + 实际类型全部入原因，可回源核对。 */
    private fun reject(slot: String, wrong: RawField.WrongType): CardVerdict =
        CardVerdict.Rejected("槽位 $slot 类型不符：期望 ${wrong.expected}，实际 ${wrong.actual}")

    /** 可选文本槽位：Text 折叠后非空保留；缺失 / 空白记一条缺损并回退空串（非 null）。 */
    private fun optionalText(
        field: RawField,
        slot: String,
        issues: MutableList<FieldIssue>,
    ): String {
        val text = foldText((field as? RawField.Text)?.value ?: "")
        if (text.isEmpty()) {
            issues += FieldIssue(slot, "可选槽位 $slot 缺失或为空白，按空槽展示")
        }
        return text
    }

    /** 可选可空槽位：缺失 / 空白记缺损并返回 null（合同槽位本就允许 null = 不占槽，非兜底掩盖）。 */
    private fun optionalNullable(
        field: RawField,
        slot: String,
        issues: MutableList<FieldIssue>,
    ): String? {
        val text = foldText((field as? RawField.Text)?.value ?: "")
        if (text.isEmpty()) {
            issues += FieldIssue(slot, "可选槽位 $slot 缺失或为空白，不占该槽")
            return null
        }
        return text
    }

    /** 稳定键归一：空白折叠后为空则视为缺失；大小写不折叠（键多为 url / id，大小写有语义）。 */
    private fun normalizeKey(raw: String?): String? {
        if (raw == null) return null
        val folded = foldText(raw)
        return folded.ifEmpty { null }
    }

    /** 空白折叠：去首尾空白，连续内部空白压成单空格。 */
    private fun foldText(raw: String): String = raw.trim().replace(WHITESPACE, " ")

    /**
     * 同键多来源合并：稳定键相同视为同一张卡。
     *
     * 代表选取优先级（确定性，逐级兜底）：① 缺损更少（字段更全）；② 声明位次更靠前；
     * ③ 来源标识字典序更小；④ 原始输入位次更早。来源清单取同键全部通路并集，去重后字典序排序。
     */
    private fun dedupe(accepted: List<Accepted>): List<Accepted> {
        val groups = accepted.groupBy { it.card.key }
        return groups.map { (_, group) ->
            val richest = group.minWith(RepresentativeRichnessComparator)
            val mergedSources = group.flatMap { it.card.sources }.distinct().sorted()
            richest.copy(card = richest.card.copy(sources = mergedSources))
        }
    }

    /**
     * 代表选取比较器：缺损条数 → 声明位次 → 来源字典序 → 输入位次。
     * 为什么逐级兜底：仅按缺损比可能并列，仅按位次可能同位次（多通路同批回灌），
     * 必须落到输入位次这个最后唯一键，保证两次调用逐位一致。
     */
    private object RepresentativeRichnessComparator : Comparator<Accepted> {
        override fun compare(a: Accepted, b: Accepted): Int {
            val issueCmp = a.issues.size.compareTo(b.issues.size)
            if (issueCmp != 0) return issueCmp
            val orderCmp = a.card.order.compareTo(b.card.order)
            if (orderCmp != 0) return orderCmp
            val sourceCmp = a.card.sources.firstOrNull().orEmpty().compareTo(
                b.card.sources.firstOrNull().orEmpty(),
            )
            if (sourceCmp != 0) return sourceCmp
            return a.inputIndex.compareTo(b.inputIndex)
        }
    }

    /**
     * 最终排序比较器：声明位次 → 稳定键字典序 → 来源字典序 → 输入位次。
     *
     * 稳定键口径：折叠连续空白后的键串，按 UTF-16 代码单元字典序（口径同
     * [CardListReducer] 标题比较器，不依赖默认 Locale、不做拼音 / 笔画序）；
     * 不做大小写折叠——键多为 url / 条目 id，大小写有语义，折叠会把两条目并成一卡。
     */
    private object RepresentativeOrderComparator : Comparator<Accepted> {
        override fun compare(a: Accepted, b: Accepted): Int {
            val orderCmp = a.card.order.compareTo(b.card.order)
            if (orderCmp != 0) return orderCmp
            val keyCmp = a.card.key.compareTo(b.card.key)
            if (keyCmp != 0) return keyCmp
            val sourceCmp = a.card.sources.firstOrNull().orEmpty().compareTo(
                b.card.sources.firstOrNull().orEmpty(),
            )
            if (sourceCmp != 0) return sourceCmp
            return a.inputIndex.compareTo(b.inputIndex)
        }
    }
}
