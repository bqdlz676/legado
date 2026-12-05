package io.legado.app.help.artifact

import kotlin.math.abs

/**
 * 名物输入建议与纠错纯函数契约（A 段写码期纯新增；W08 [ArtifactTaxonomy] 类目表、
 * W42 `SearchHitRanker` 排序口径只读参考，不反向写回既有契约）。
 *
 * ## 职责边界
 *
 * 搜索 / 录入框输入过程中的名物候选建议：候选条目由调用方以只读快照 [SuggestEntry]
 * 注入，本层不内置种子库、不扫库表、不联网。匹配三路：正名 / 别名前缀 → 归一（异体字 /
 * 繁简 / 全半角 / 标点剥离）后相等 → 编辑距离纠错近似命中。四态 sealed，禁 null 兜底、静默降级、空白态。
 *
 * ## 判定顺序（前置分支拦截后置，顺序即优先级）
 *
 * 1. 阈值越界（< 0 或 > [MAX_EDIT_DISTANCE_THRESHOLD]）→ [ArtifactSuggestResult.InsufficientData]；
 * 2. 查询词空 / 纯空白 → [ArtifactSuggestResult.None]；
 * 3. 归一后超长（> [MAX_QUERY_LENGTH] 字）→ [ArtifactSuggestResult.InsufficientData]；
 * 4. 候选池空、条目 id / 正名空白 → [ArtifactSuggestResult.InsufficientData]；
 * 5. 前缀 / 归一命中 → [ArtifactSuggestResult.Suggested]（附最优纠错候选，无则 corrected = null）；
 * 6. 仅编辑距离命中 → [ArtifactSuggestResult.CorrectedOnly]；
 * 7. 三路皆无 → [ArtifactSuggestResult.None]。
 *
 * 纯 JVM：不 import Android / Compose / ui 包，普通 JVM 单测可直接构造快照断言。
 */

/** 命中途径；途径决定信号底分与界面是否展示「别名 / 归一 / 纠错」标记。 */
enum class SuggestMatchKind(
    /** 中文展示名，建议清单与理由注记以此为准。 */
    val wire: String,
) {
    /** 正名前缀（含逐字相等）；最强信号，底分最高。 */
    PRIMARY_PREFIX("正名前缀"),
    /** 别名前缀（含逐字相等）；弱于正名，强于归一放宽。 */
    ALIAS_PREFIX("别名前缀"),
    /** 归一后相等：异体字 / 繁简 / 全半角 / 标点差异抹平后对上正名或别名。 */
    NORMALIZED("归一命中"),
    /** 编辑距离纠错：前缀与归一均不中，字符改动数落在阈值内的近似候选。 */
    FUZZY("纠错近似"),
    ;

    companion object {
        /** 四类固定顺序；归桶遍历与注记比对按此序，避免各分支顺序漂移。 */
        val ORDERED: List<SuggestMatchKind> = entries.toList()
    }
}

/**
 * 候选条目注入快照（一行名物；流行度与类目由上层库表折形传入，本层不反推）。
 *
 * @param id 条目标识；空白属坏数据，入口前拒绝。
 * @param primaryName 正名；建议主名以此为准。
 * @param aliases 别名 / 异称清单；空列表表达「未登记别名」，不与空串别名混用。
 * @param taxonomy 基线类目；null 表达类目未知，权重走中性分支，不猜默认类目。
 * @param popularity 流行度（非负整数，上层库表预算值，如引用频次 / 收录热度）；本层只校验非负并参与排序。
 */
data class SuggestEntry(
    val id: String,
    val primaryName: String,
    val aliases: List<String>,
    val taxonomy: ArtifactTaxonomy?,
    val popularity: Int,
)

/**
 * 单条建议项：条目原样回读 + 命中途径 + 排序分 + 纠错距离。
 *
 * @param entryId 命中条目标识，回链条目表。
 * @param displayName 实际命中串（正名或别名原文），界面展示以此为准。
 * @param kind 命中途径，见 [SuggestMatchKind]。
 * @param score 排序分（信号底分 + 类目权重 × 流行度），只用于相对排序，不上屏展示。
 * @param editDistance 纠错距离；仅 [SuggestMatchKind.FUZZY] 携带，其余为 null。
 * @param note 一句可回读依据（命中途径 + 归一 / 距离口径），供列表层标注与 B 段对照。
 */
data class SuggestionItem(
    val entryId: String,
    val displayName: String,
    val kind: SuggestMatchKind,
    val score: Double,
    val editDistance: Int?,
    val note: String,
)

/**
 * 建议 / 纠错结论；四类边界各占一个分支，不返回 null、不取首条近似命中冒充直连命中。
 */
sealed interface ArtifactSuggestResult {

    /**
     * 有直连建议：[items] 按排序分降序（同分按条目 id、命中串字典序稳定排序）；
     * [corrected] 为最优纠错候选，无阈值内近似项时为 null。
     */
    data class Suggested(
        val items: List<SuggestionItem>,
        val corrected: SuggestionItem?,
    ) : ArtifactSuggestResult

    /**
     * 仅有纠错候选：前缀 / 归一全不中，唯一可给的是阈值内近似项；
     * [correction] 为最优纠错，[reason] 记距离与阈值口径。
     */
    data class CorrectedOnly(
        val correction: SuggestionItem,
        val reason: String,
    ) : ArtifactSuggestResult

    /** 无建议：查询词为空，或三路比对全部未中；[query] 回传原始查询串。 */
    data class None(val query: String) : ArtifactSuggestResult

    /** 数据 / 参数不足：候选池空、条目残缺、阈值越界、输入超长等；[reason] 非空，带定位信息。 */
    data class InsufficientData(val reason: String) : ArtifactSuggestResult
}

/**
 * 建议与纠错纯函数入口；无状态、无 IO，全部判定基于注入快照。
 * 阈值、系数、归一映射集中在本对象常量区，改口径只改这里并回读 KDoc 依据。
 */
object ArtifactSuggestContract {

    /**
     * 查询词长度上界（归一后字数）。输入为长句 / 粘贴整段引文时不做前缀建议：
     * 前缀匹配只服务短名物词，超长串进全文检索路径，本层显式拒绝而非硬扫。
     */
    const val MAX_QUERY_LENGTH: Int = 24

    /** 默认编辑距离阈值：单字排印 / 形近残留可纠，两字以上差异不进纠错候选。 */
    const val DEFAULT_EDIT_DISTANCE_THRESHOLD: Int = 1

    /** 编辑距离阈值上界：超过则近似命中失去名物区分度，属上层参数错误，显式拒绝。 */
    const val MAX_EDIT_DISTANCE_THRESHOLD: Int = 3

    /**
     * 类目未知（taxonomy = null）或类目未配权重时的中性权重。
     *
     * 依据：类目缺登记不能获得任何类目加成，也不被打压；取基准 1.0，与未配权类目同权，
     * 排序只由信号底分与流行度决定。
     */
    const val NEUTRAL_CATEGORY_WEIGHT: Float = 1.0f

    /** 正名前缀信号底分：正名是条目正式称谓，相关性最强。 */
    const val BONUS_PRIMARY_PREFIX: Double = 3.0

    /** 别名前缀信号底分：异称 / 俗称命中，弱于正名但仍是直接称谓。 */
    const val BONUS_ALIAS_PREFIX: Double = 2.0

    /** 归一命中信号底分：依赖异体 / 繁简放宽，弱于逐字前缀，强于编辑距离猜测。 */
    const val BONUS_NORMALIZED: Double = 1.5

    /** 纠错近似信号底分：字符级猜测，只做兜底建议，不压过任何直连命中。 */
    const val BONUS_FUZZY: Double = 0.5

    /**
     * 默认类目权重画像：人物 / 地名在检索框中召回频次与辨识度高，权重上浮；
     * 酒 / 食 / 锦瓷服饰等从属名物权重下浮。权重只做相对排序，绝对值不映射到界面分。
     */
    val DEFAULT_CATEGORY_WEIGHTS: Map<ArtifactTaxonomy, Float> = mapOf(
        ArtifactTaxonomy.PERSON to 1.2f,
        ArtifactTaxonomy.PLACE to 1.1f,
        ArtifactTaxonomy.PLANT to 1.0f,
        ArtifactTaxonomy.ANIMAL to 1.0f,
        ArtifactTaxonomy.MEDICINE to 0.9f,
        ArtifactTaxonomy.SWORD to 1.0f,
        ArtifactTaxonomy.HORSE to 1.0f,
        ArtifactTaxonomy.TEMPLE to 0.9f,
        ArtifactTaxonomy.DAOIST to 0.9f,
        ArtifactTaxonomy.TOWER to 1.0f,
        ArtifactTaxonomy.INSTRUMENT to 0.9f,
        ArtifactTaxonomy.VESSEL to 0.9f,
        ArtifactTaxonomy.ASTRONOMY to 1.0f,
        ArtifactTaxonomy.WINE to 0.8f,
        ArtifactTaxonomy.DISH to 0.8f,
        ArtifactTaxonomy.TEXTILE to 0.8f,
        ArtifactTaxonomy.LANDSCAPE to 1.0f,
    )

    /**
     * 繁体 → 简化常用字映射（名物名内高频字）。依据：本层只做检索归一，不承担全量繁简
     * 词表；未收录的字原样保留，不猜测读音与字形，完整对照表归后续数据片维护。
     */
    val TRADITIONAL_TO_SIMPLIFIED: Map<Char, Char> = mapOf(
        '龍' to '龙', '鳳' to '凤', '鶴' to '鹤', '馬' to '马', '劍' to '剑',
        '樓' to '楼', '錦' to '锦', '雲' to '云', '魚' to '鱼', '鳥' to '鸟',
        '藥' to '药', '蘭' to '兰', '龜' to '龟', '號' to '号', '稱' to '称',
        '絲' to '丝', '燈' to '灯', '鐘' to '钟', '畫' to '画', '風' to '风',
        '蟲' to '虫', '嶺' to '岭', '橋' to '桥', '門' to '门',
    )

    /**
     * 异体 / 俗体 → 正体等价映射。依据：古籍名物常见古今字、异体字并存（峯 / 峰、羣 / 群）；
     * 等价只在字形层面归一，不做词义通假考订，未收录的异体字原样保留。
     */
    val VARIANT_EQUIVALENCE: Map<Char, Char> = mapOf(
        '峯' to '峰', '羣' to '群', '菴' to '庵', '谿' to '溪', '崑' to '昆',
        '蹤' to '踪', '跡' to '迹', '嘆' to '叹', '眞' to '真', '俛' to '俯',
    )

    /**
     * 输入建议入口。
     *
     * @param query 原始输入串；空 / 纯空白走 [ArtifactSuggestResult.None]，不扫候选池。
     * @param entries 候选条目快照；空列表走 [ArtifactSuggestResult.InsufficientData]。
     * @param editDistanceThreshold 纠错编辑距离阈值；< 0 或 > [MAX_EDIT_DISTANCE_THRESHOLD]
     *   走 [ArtifactSuggestResult.InsufficientData]。
     * @param categoryWeights 类目权重画像；缺类目或 null 类目走 [NEUTRAL_CATEGORY_WEIGHT]。
     * @return 四态封闭结论，见 [ArtifactSuggestResult]。
     */
    fun suggest(
        query: String,
        entries: List<SuggestEntry>,
        editDistanceThreshold: Int = DEFAULT_EDIT_DISTANCE_THRESHOLD,
        categoryWeights: Map<ArtifactTaxonomy, Float> = DEFAULT_CATEGORY_WEIGHTS,
    ): ArtifactSuggestResult {
        // 阈值越界边界：负阈值无距离语义；超上界则近似命中失去区分度，均属上层参数错误。
        if (editDistanceThreshold < 0 || editDistanceThreshold > MAX_EDIT_DISTANCE_THRESHOLD) {
            return ArtifactSuggestResult.InsufficientData(
                "编辑距离阈值越界：$editDistanceThreshold（合法区间 0..$MAX_EDIT_DISTANCE_THRESHOLD）",
            )
        }

        val rawQuery = query.trim()

        // 空输入边界：无查询词可匹配，整体信号为空，不查索引、不跑纠错。
        if (rawQuery.isEmpty()) return ArtifactSuggestResult.None(query)

        val normalizedQuery = normalize(rawQuery)

        // 超长输入边界：归一后仍超上界，前缀建议不适用，交全文检索路径，不硬扫候选池。
        if (normalizedQuery.length > MAX_QUERY_LENGTH) {
            return ArtifactSuggestResult.InsufficientData(
                "输入超长：归一后 ${normalizedQuery.length} 字，超出 $MAX_QUERY_LENGTH 字上界",
            )
        }

        // 候选池空边界：未灌库与「库有但查不到」区分开，上层可分别展示空态与无结果。
        if (entries.isEmpty()) {
            return ArtifactSuggestResult.InsufficientData("候选池为空，无名物条目可供建议")
        }

        // 条目残缺边界：id / 正名空白属坏数据，整条拒绝并带定位，不按空名静默兜底。
        entries.firstOrNull { it.id.isBlank() || it.primaryName.isBlank() }?.let { bad ->
            return ArtifactSuggestResult.InsufficientData(
                "条目残缺：id=${bad.id.ifBlank { "<空白>" }}、正名=${bad.primaryName.ifBlank { "<空白>" }}，" +
                    "须上层回传有效条目标识与正名",
            )
        }

        // 流行度负值守卫：负流行度会反向打压条目，属上层坏数据，显式拒绝。
        entries.firstOrNull { it.popularity < 0 }?.let { bad ->
            return ArtifactSuggestResult.InsufficientData(
                "条目 ${bad.id} 流行度为负：${bad.popularity}，流行度不得为负",
            )
        }

        val evaluated = entries.mapNotNull { entry ->
            evaluate(entry, rawQuery, normalizedQuery, editDistanceThreshold, categoryWeights)
        }

        val direct = evaluated.filter { it.kind != SuggestMatchKind.FUZZY }
            .sortedWith(ITEM_COMPARATOR)
        val fuzzy = evaluated.filter { it.kind == SuggestMatchKind.FUZZY }
            .sortedWith(ITEM_COMPARATOR)

        // 直连命中：建议清单为直连项，最优纠错挂 corrected；无近似项则 corrected = null。
        if (direct.isNotEmpty()) {
            return ArtifactSuggestResult.Suggested(
                items = direct,
                corrected = fuzzy.firstOrNull(),
            )
        }

        // 仅纠错命中：前缀 / 归一全不中，阈值内最近候选单独给出，带距离与阈值理由。
        fuzzy.firstOrNull()?.let { top ->
            val distance = top.editDistance ?: 0
            return ArtifactSuggestResult.CorrectedOnly(
                correction = top,
                reason = "前缀 / 别名 / 归一均未命中；最近候选「${top.displayName}」" +
                    "编辑距离 $distance，在阈值 $editDistanceThreshold 以内",
            )
        }

        // 三路皆无：有查询词、有候选池，但无任何匹配。
        return ArtifactSuggestResult.None(query)
    }

    // ---- 内部实现 ----

    /** 排序比较器：分降序 → 条目 id 字典序 → 命中串字典序；同分次序确定，两次调用结果一致。 */
    private val ITEM_COMPARATOR = compareByDescending<SuggestionItem> { it.score }
        .thenBy { it.entryId }
        .thenBy { it.displayName }

    /**
     * 单条目三路评估：直连（前缀 / 归一）优先；无直连才在阈值内记纠错近似。
     * 三路皆不中返回 null，条目不进任何结论分支，不造占位纠错项。
     */
    private fun evaluate(
        entry: SuggestEntry,
        rawQuery: String,
        normalizedQuery: String,
        threshold: Int,
        weights: Map<ArtifactTaxonomy, Float>,
    ): SuggestionItem? {
        val names = buildList {
            add(entry.primaryName.trim() to true)
            entry.aliases.forEach { alias -> add(alias.trim() to false) }
        }.filter { it.first.isNotEmpty() }

        var direct: SuggestionItem? = null
        var bestFuzzy: SuggestionItem? = null

        names.forEach { (rawName, isPrimary) ->
            val normalizedName = normalize(rawName)
            if (normalizedName.isEmpty()) return@forEach

            val directHit = when {
                normalizedQuery == normalizedName && rawQuery != rawName -> {
                    buildItem(entry, rawName, SuggestMatchKind.NORMALIZED, weights, note = "归一（异体 / 繁简 / 标点）后与「$rawName」相等")
                }
                normalizedName.startsWith(normalizedQuery) -> {
                    val kind = if (isPrimary) SuggestMatchKind.PRIMARY_PREFIX else SuggestMatchKind.ALIAS_PREFIX
                    buildItem(entry, rawName, kind, weights, note = "「$rawName」以前缀匹配输入")
                }
                else -> null
            }

            if (directHit != null) {
                if (direct == null || ITEM_COMPARATOR.compare(directHit, direct!!) > 0) direct = directHit
            } else {
                val distance = editDistance(normalizedQuery, normalizedName)
                if (distance <= threshold) {
                    val fuzzyItem = buildItem(
                        entry, rawName, SuggestMatchKind.FUZZY, weights,
                        note = "与「$rawName」编辑距离 $distance（阈值 $threshold）",
                        distance = distance,
                    )
                    if (bestFuzzy == null || ITEM_COMPARATOR.compare(fuzzyItem, bestFuzzy!!) > 0) {
                        bestFuzzy = fuzzyItem
                    }
                }
            }
        }

        // 三路皆不中：返回 null，条目不进建议 / 纠错清单。
        return direct ?: bestFuzzy
    }

    /** 组装建议项：分 = 信号底分 + 类目权重 × 流行度；类目未知走中性权重分支。 */
    private fun buildItem(
        entry: SuggestEntry,
        displayName: String,
        kind: SuggestMatchKind,
        weights: Map<ArtifactTaxonomy, Float>,
        note: String,
        distance: Int? = null,
    ): SuggestionItem {
        val weight = categoryWeight(entry.taxonomy, weights)
        val bonus = when (kind) {
            SuggestMatchKind.PRIMARY_PREFIX -> BONUS_PRIMARY_PREFIX
            SuggestMatchKind.ALIAS_PREFIX -> BONUS_ALIAS_PREFIX
            SuggestMatchKind.NORMALIZED -> BONUS_NORMALIZED
            SuggestMatchKind.FUZZY -> BONUS_FUZZY
        }
        val score = bonus + weight * entry.popularity
        return SuggestionItem(
            entryId = entry.id,
            displayName = displayName,
            kind = kind,
            score = score,
            editDistance = distance,
            note = note,
        )
    }

    /**
     * 类目权重：类目 null（未知）或画像未配该类目，均回中性权重；
     * 显式分支而非默认取首类权重，避免类目缺登记被错挂加成。
     */
    private fun categoryWeight(
        taxonomy: ArtifactTaxonomy?,
        weights: Map<ArtifactTaxonomy, Float>,
    ): Float {
        if (taxonomy == null) return NEUTRAL_CATEGORY_WEIGHT
        return weights[taxonomy] ?: NEUTRAL_CATEGORY_WEIGHT
    }

    /**
     * 名称归一：trim → 全角转半角 → 繁简 / 异体等价替换 → 剥离标点与空白 → 拉丁字母小写。
     * 归一两侧（查询词与候选名）走同一函数，保证放宽口径对称。
     */
    internal fun normalize(raw: String): String {
        val widthFolded = normalizeWidth(raw.trim())
        val folded = buildString(widthFolded.length) {
            widthFolded.forEach { ch ->
                val simplified = TRADITIONAL_TO_SIMPLIFIED[ch] ?: ch
                val variant = VARIANT_EQUIVALENCE[simplified] ?: simplified
                append(variant)
            }
        }
        return folded.filter { it.isLetterOrDigit() }.lowercase()
    }

    /** 全角 ASCII（U+FF01–U+FF5E）转半角；全角空格转普通空格；其余字符原样保留。 */
    private fun normalizeWidth(raw: String): String = buildString(raw.length) {
        raw.forEach { ch ->
            val code = ch.code
            when {
                code in 0xFF01..0xFF5E -> append((code - 0xFEE0).toChar())
                code == 0x3000 -> append(' ')
                else -> append(ch)
            }
        }
    }

    /**
     * Levenshtein 编辑距离（滚动两行 DP）。
     * 长度差已超阈值时直接返回超界值，不再跑完整 DP；输入为短名物词，DP 量级可控。
     */
    /**
     * 前缀补全口径的编辑距离：纠错发生在输入过程中，候选正名相对查询多出的尾部后缀属补全
     * （不计为纠错改动）；只在查询长度范围内逐位比对，超出查询长度的候选尾缀不纳入距离。
     */
    internal fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        val alignedB = if (b.length > a.length) b.substring(0, a.length) else b
        if (abs(a.length - alignedB.length) > MAX_EDIT_DISTANCE_THRESHOLD) {
            return MAX_EDIT_DISTANCE_THRESHOLD + 1
        }
        var prev = IntArray(alignedB.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(alignedB.length + 1)
            cur[0] = i
            for (j in 1..alignedB.length) {
                val cost = if (a[i - 1] == alignedB[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            prev = cur
        }
        return prev[alignedB.length]
    }
}
