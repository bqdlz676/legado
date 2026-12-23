package io.legado.app.core.chronicle

/**
 * 月令卡「头部 + 正文行 + 出处行」三区内容裁决契约（纯 JVM 内核；不联网、不读文件、不读系统时钟、不渲染）。
 *
 * ## 职责边界（与既有内核的分工）
 *
 * - 对 [SolarTermPhenologyContract] / [SolarTermWeatherContract]：本层不查表产物候 / 天气文案，
 *   只消费上游已解析好的物候键 / 天气键 / 行令键；节气位次、月建地支、初候名由上游
 *   （GanzhiCosmo / JieqiSolver 另单在飞）解析后作为入参注入，本层不重算干支与节气定气。
 * - 对 `core/card/CardSizeNegotiator.kt`：彼件算卡面几何（折行字数、行高累加、截断留痕）；
 *   本件只裁决三区内容结构——头部键值对顺序、正文行清单与折叠态、出处行锚点四字段完整性、
 *   整卡降级态与缺失字段清单。两层正交：几何归彼件，内容归属本件。
 * - 对切片 §一 1.3：月令卡复用「头部 + 正文行 + 出处行」三区骨，不复用星卡的 starId / StarStore 参数；
 *   本契约不持有星表、不挂星空 Store。
 *
 * ## 口径与边界
 *
 * 出处锚点四字段（书名 / 篇名 / 锚点 id / 原文行号）任一缺失即判出处不完整，落
 * [CardStatus.MISSING_SOURCE]，并在 [YuelingCardResult.missingFields] 逐条列缺失字段键；
 * 禁静默填空串、禁默认出处、禁就近猜一部典籍。节气越界、月建为空落 [CardStatus.OUT_OF_RANGE]；
 * 初候缺失落 [CardStatus.MISSING_HOU]。纯函数：同输入同输出，不持有可变状态，不读时钟 / 网络 / 文件。
 */
interface YuelingCardPlannerContract {

    /**
     * 字号档：决定折叠态下正文行可容行数；容量常量集中在 [Contract]，禁散落魔法数。
     * 〔为什么三档〕与既有卡片字号档体例对齐；档位只给可容行数，实际字宽由接线层度量端口校正。
     */
    enum class FontSizeTier {
        /** 小字号：折叠态可容正文行数最少。 */
        SMALL,

        /** 中字号：折叠态默认档。 */
        MEDIUM,

        /** 大字号：折叠态可容正文行数最多。 */
        LARGE,
    }

    /**
     * 正文行类别键；行序固定 [PHENOLOGY] → [WEATHER] → [EDICT]，禁在他处再抄一份顺序副本。
     *
     * @param specKey 文案键稳定名，回源到物候表 / 天气表 / 行令注记表；展示句由接线层拼，本层只出键。
     */
    enum class BodyRowKey(val specKey: String) {
        /** 物候行：当期初候所见自然征象。 */
        PHENOLOGY("phenology"),

        /** 天气行：节气基线气象态键。 */
        WEATHER("weather"),

        /** 星宿行：日在某宿 / 昏中 / 旦中记录键（T4 `documentaryXiu`，原文逐字）。 */
        XIU("xiu"),

        /** 律行：当月节气音比之律键（T4 `soundLü`）。 */
        LÜ("lü"),

        /** 五行行：当月当令五行键（T4 `dominantElement`）。 */
        ELEMENT("element"),

        /** 宜忌行：当月行令 / 宜忌注记键（T4 `edict` 短语注记，非命理解读）。 */
        EDICT("edict"),
    }

    /**
     * 头部键值对（不可变）：头部为有序列表，键序固定
     * [Contract.KEY_TERM] → [Contract.KEY_MONTH_BRANCH] → [Contract.KEY_HOU] → [Contract.KEY_DATE]。
     *
     * @param key 头部键名；取值见 [Contract] 常量。
     * @param value 上游注入的键值（节气名 / 月建 / 候名 / 日期标注）；本层不拼中文展示句。
     */
    data class HeaderPair(val key: String, val value: String)

    /**
     * 行级原文锚点：单条正文行回库定位；出处不完整时为 null，不出死锚点。
     *
     * @param anchorId 行级锚点 id（由出处锚点 id 加行类键派生，确定性可复算）。
     * @param lineNo 原文行号；正整数。
     */
    data class RowAnchor(val anchorId: String, val lineNo: Int)

    /**
     * 正文行（不可变）：行序、文案键、可折叠 / 折叠态、行级锚点。
     *
     * @param order 行序，从 0 起，按 [BodyRowKey] 固定序排定。
     * @param key 行类别键。
     * @param labelKey 文案键；空白键对应的行不入卡正文（缺字段行不渲染，见切片 §4.5.1 / T4.4）。
     * @param collapsible 该行是否落在折叠容量之外（潜在可折叠）；折叠态由 [collapsed] 现态表达。
     * @param collapsed 该行当前是否被折叠隐藏；展开态恒 false。
     * @param anchor 行级锚点；出处不完整时 null。
     */
    data class BodyRow(
        val order: Int,
        val key: BodyRowKey,
        val labelKey: String,
        val collapsible: Boolean,
        val collapsed: Boolean,
        val anchor: RowAnchor?,
    )

    /**
     * 出处行锚点四字段（入参形态）。
     *
     * @param bookName 书名（如「礼记」）；空白即缺书名。
     * @param sectionName 篇名（如「月令」）；空白即缺篇名。
     * @param anchorId 锚点 id；空白即缺锚点 id。
     * @param lineNo 原文行号；null 或 ≤0 即缺行号。
     */
    data class SourceAnchor(
        val bookName: String,
        val sectionName: String,
        val anchorId: String,
        val lineNo: Int?,
    )

    /**
     * 裁决后的出处行；[complete] 为 false 时本层不出该行（null），缺失项由 missingFields 上报。
     */
    data class SourceRow(
        val bookName: String,
        val sectionName: String,
        val anchorId: String,
        val lineNo: Int,
        val complete: Boolean,
    )

    /**
     * 整卡状态四态，互斥，禁 null 兜底。
     * 优先级：[OUT_OF_RANGE] > [MISSING_SOURCE] > [MISSING_HOU] > [COMPLETE]；
     * 多缺口并存时状态取最严一档，全部缺口进 [YuelingCardResult.missingFields]。
     */
    enum class CardStatus {
        /** 完整：四区输入齐全、出处四字段完整、正文行非空。 */
        COMPLETE,

        /** 缺候降级：初候名缺失（或正文行全空，规格四态无「缺正文」专档，兜底并入本档）。 */
        MISSING_HOU,

        /** 缺出处降级：出处锚点四字段任一缺失；出处行隐藏，不出死按钮。 */
        MISSING_SOURCE,

        /** 表外日期 / 不可受理输入降级：节气越界或未登记、月建为空或不在十二地支。 */
        OUT_OF_RANGE,
    }

    /**
     * 折叠裁决：折叠只隐藏展示、不丢行；全量正文行仍保留在 [YuelingCardResult.bodyRows]。
     *
     * @param expanded 用户是否已展开；展开后全部可见。
     * @param capacity 当前字号档折叠态可容行数。
     * @param visibleRowCount 当前应可见行数。
     * @param overflowRowCount 折叠态超出容量的行数（展开后归零可见）。
     * @param expandable 是否存在溢出行（>0 才可展开）。
     */
    data class FoldDecision(
        val expanded: Boolean,
        val capacity: Int,
        val visibleRowCount: Int,
        val overflowRowCount: Int,
        val expandable: Boolean,
    )

    /**
     * 裁决入参（全部由上游解析后注入；本层不反推干支节气、不读时钟）。
     *
     * @param solarTermIndex 节气位次 1..24；可空，与 [solarTermName] 至少给一个。
     * @param solarTermName 节气名；可空，与位次互校。
     * @param monthBranch 月建地支（十二地支之一）；空白落表外降级。
     * @param houName 当期初候名；可空，空落缺候降级。
     * @param region 地域要素（中原 / 北 / 南）；可空，本裁决不改写候名，仅透传备查。
     * @param expanded 用户是否已展开。
     * @param fontSizeTier 字号档，决定折叠容量。
     * @param dateLabel 日期键值（上游格式化后的标注）；可空，空则头部不出日期键。
     * @param phenologyKey 物候文案键；空白不入正文行。
     * @param weatherKey 天气文案键；空白不入正文行。
     * @param xiuKey 星宿记录键；空白不入正文行。
     * @param lüKey 律名键；空白不入正文行。
     * @param elementKey 当令五行键；空白不入正文行。
     * @param edictKey 宜忌 / 行令文案键；空白不入正文行。
     * @param source 出处锚点；可空，空落缺出处降级。
     */
    data class CardInput(
        val solarTermIndex: Int?,
        val solarTermName: String?,
        val monthBranch: String,
        val houName: String?,
        val region: SolarTermPhenologyContract.Region? = null,
        val expanded: Boolean,
        val fontSizeTier: FontSizeTier,
        val dateLabel: String?,
        val phenologyKey: String?,
        val weatherKey: String?,
        val xiuKey: String?,
        val lüKey: String?,
        val elementKey: String?,
        val edictKey: String?,
        val source: SourceAnchor?,
    )

    /**
     * 裁决结论（不可变）：三区 + 状态 + 缺失字段清单 + 折叠裁决。
     *
     * @param status 整卡降级态；判定优先级见 [CardStatus]。
     * @param header 头部有序键值对。
     * @param bodyRows 正文行全量清单（折叠不丢行）。
     * @param sourceRow 出处行；出处不完整为 null。
     * @param missingFields 缺失字段键清单（逐条可回源），禁静默填空串。
     * @param fold 折叠裁决。
     */
    data class YuelingCardResult(
        val status: CardStatus,
        val header: List<HeaderPair>,
        val bodyRows: List<BodyRow>,
        val sourceRow: SourceRow?,
        val missingFields: List<String>,
        val fold: FoldDecision,
    )

    /** 判定规则与常量集中处（纯函数，阈值 / 键名 / 容量单一来源，供单测逐例核对）。 */
    object Contract {

        // 头部键名（稳定键，禁与他处散落副本）；键序固定 节气 → 月建 → 候名 → 日期。
        const val KEY_TERM: String = "solarTerm"
        const val KEY_MONTH_BRANCH: String = "monthBranch"
        const val KEY_HOU: String = "hou"
        const val KEY_DATE: String = "date"

        // 缺失字段键（missingFields 取值，单测逐字断言）。
        const val FIELD_TERM: String = "term" // 缺节气（越界 / 未登记 / 位次与名称互校不一致）。
        const val FIELD_MONTH_BRANCH: String = "monthBranch" // 缺月建（空白 / 不在十二地支）。
        const val FIELD_HOU: String = "hou" // 缺初候名。
        const val FIELD_BOOK: String = "source.bookName" // 出处缺书名。
        const val FIELD_SECTION: String = "source.sectionName" // 出处缺篇名。
        const val FIELD_ANCHOR_ID: String = "source.anchorId" // 出处缺锚点 id。
        const val FIELD_LINE_NO: String = "source.lineNo" // 出处缺原文行号。
        const val FIELD_BODY: String = "body" // 正文行全空（三区全空边界）。

        // 折叠容量（字号档 → 折叠态可容行数）。
        /** 中字号折叠容量：规格 §4.5.3「月令卡正文行截断 3 行 + 展开」，3 行为规格原值。 */
        const val COLLAPSED_CAP_MEDIUM: Int = 3

        /** 小字号折叠容量：规格未给小档行数，兜底 2 行（字身更大则同屏行数更少）。 */
        const val COLLAPSED_CAP_SMALL: Int = 2

        /** 大字号折叠容量：规格未给大档行数，兜底 4 行（字身更小则同屏可容更多行）。 */
        const val COLLAPSED_CAP_LARGE: Int = 4

        /** 二十四节气固定顺序；复用物候表既有序位，禁在本层另抄副本（切片 §2.1 复用口径）。 */
        val TERM_ORDER: List<String> = SolarTermPhenologyContract.Contract.TERM_ORDER

        /** 十二地支固定序；月建合法性校验按此表。 */
        val BRANCHES: List<String> = listOf(
            "子", "丑", "寅", "卯", "辰", "巳",
            "午", "未", "申", "酉", "戌", "亥",
        )

        /**
         * 裁决入口：注入三区原始要素 → 三区结构 + 降级态 + 缺失清单 + 折叠裁决。
         * 本函数纯：不读时钟、不读定位、不联网、不抛运行时异常、不做网络 / 文件读取。
         */
        fun plan(input: CardInput): YuelingCardResult {
            val missing = mutableListOf<String>()

            // 闸门①：节气解析。位次优先；位次与名称互校不一致即判表外，不静默择一。
            val resolvedTerm = resolveTerm(input.solarTermIndex, input.solarTermName)
            if (resolvedTerm == null) {
                missing += FIELD_TERM
            }

            // 闸门②：月建合法性。空白或不在十二地支落表外降级。
            val branchValid = input.monthBranch.isNotBlank() && BRANCHES.contains(input.monthBranch.trim())
            if (!branchValid) {
                missing += FIELD_MONTH_BRANCH
            }

            // 闸门③：出处锚点四字段完整性；任一缺失出处行隐藏，缺失字段逐条上报。
            val sourceGapFields = validateSource(input.source)
            if (sourceGapFields.isNotEmpty()) {
                missing += sourceGapFields
            }
            val sourceRow = buildSourceRow(input.source, sourceGapFields.isEmpty())

            // 闸门④：初候名。空白落缺候降级；候名键不入头部。
            val houBlank = input.houName.isNullOrBlank()
            if (houBlank) {
                missing += FIELD_HOU
            }

            // 正文行：按固定序组行，空白键的行不入卡正文；行级锚点由完整出处派生。
            val rawRows = buildRawRows(input)
            if (rawRows.isEmpty()) {
                missing += FIELD_BODY
            }

            // 头部：固定键序；候名 / 日期为空则对应键不出（不留空串对）。
            val header = buildHeader(resolvedTerm, input.monthBranch.trim(), input.houName, input.dateLabel)

            // 折叠裁决：容量按字号档；折叠不丢行，全量行进 bodyRows。
            val fold = decideFold(rawRows.size, input.expanded, input.fontSizeTier)
            val bodyRows = rawRows.mapIndexed { index, raw ->
                val collapsible = index >= fold.capacity
                val collapsed = collapsible && !fold.expanded
                val rowAnchor = if (sourceRow?.complete == true) {
                    RowAnchor(
                        anchorId = "${sourceRow.anchorId}.${raw.key.specKey}",
                        lineNo = sourceRow.lineNo,
                    )
                } else {
                    null
                }
                BodyRow(
                    order = index,
                    key = raw.key,
                    labelKey = raw.labelKey,
                    collapsible = collapsible,
                    collapsed = collapsed,
                    anchor = rowAnchor,
                )
            }

            val status = when {
                missing.contains(FIELD_TERM) || missing.contains(FIELD_MONTH_BRANCH) -> CardStatus.OUT_OF_RANGE
                sourceGapFields.isNotEmpty() -> CardStatus.MISSING_SOURCE
                missing.contains(FIELD_HOU) || missing.contains(FIELD_BODY) -> CardStatus.MISSING_HOU
                else -> CardStatus.COMPLETE
            }

            return YuelingCardResult(
                status = status,
                header = header,
                bodyRows = bodyRows,
                sourceRow = sourceRow,
                missingFields = missing.distinct(),
                fold = fold,
            )
        }

        /** 解析节气：位次 1..24 优先，名称互校；越界 / 未登记 / 互校不一致返回 null。 */
        private fun resolveTerm(index: Int?, name: String?): String? {
            val byIndex = if (index != null) {
                if (index !in 1..TERM_ORDER.size) return null
                TERM_ORDER[index - 1]
            } else {
                null
            }
            val byName = name?.takeIf { it.isNotBlank() }?.let { candidate ->
                TERM_ORDER.firstOrNull { it == candidate.trim() }
            }
            return when {
                byIndex != null && byName != null -> if (byIndex == byName) byIndex else null
                byIndex != null -> byIndex
                byName != null -> byName
                else -> null
            }
        }

        /** 校验出处四字段；返回缺失字段键清单（空 = 完整可回源）。 */
        private fun validateSource(source: SourceAnchor?): List<String> {
            if (source == null) {
                return listOf(FIELD_BOOK, FIELD_SECTION, FIELD_ANCHOR_ID, FIELD_LINE_NO)
            }
            val gaps = mutableListOf<String>()
            if (source.bookName.isBlank()) gaps += FIELD_BOOK
            if (source.sectionName.isBlank()) gaps += FIELD_SECTION
            if (source.anchorId.isBlank()) gaps += FIELD_ANCHOR_ID
            if (source.lineNo == null || source.lineNo <= 0) gaps += FIELD_LINE_NO
            return gaps
        }

        /** 出处行组装：不完整返回 null；完整才出四字段行。 */
        private fun buildSourceRow(source: SourceAnchor?, complete: Boolean): SourceRow? {
            if (!complete || source == null) return null
            return SourceRow(
                bookName = source.bookName.trim(),
                sectionName = source.sectionName.trim(),
                anchorId = source.anchorId.trim(),
                lineNo = source.lineNo!!,
                complete = true,
            )
        }

        /** 正文行原始三元组：键 + 文案键；空白键不入行。 */
        private data class RawRow(val key: BodyRowKey, val labelKey: String)

        /** 按 [BodyRowKey] 固定序组行；任一键空白则该类行不渲染（缺字段行不渲染）。 */
        private fun buildRawRows(input: CardInput): List<RawRow> = listOfNotNull(
            input.phenologyKey.takeIf { !it.isNullOrBlank() }?.let { RawRow(BodyRowKey.PHENOLOGY, it.trim()) },
            input.weatherKey.takeIf { !it.isNullOrBlank() }?.let { RawRow(BodyRowKey.WEATHER, it.trim()) },
            input.xiuKey.takeIf { !it.isNullOrBlank() }?.let { RawRow(BodyRowKey.XIU, it.trim()) },
            input.lüKey.takeIf { !it.isNullOrBlank() }?.let { RawRow(BodyRowKey.LÜ, it.trim()) },
            input.elementKey.takeIf { !it.isNullOrBlank() }?.let { RawRow(BodyRowKey.ELEMENT, it.trim()) },
            input.edictKey.takeIf { !it.isNullOrBlank() }?.let { RawRow(BodyRowKey.EDICT, it.trim()) },
        )

        /** 头部组装：固定键序；空值键不出对。 */
        private fun buildHeader(
            term: String?,
            branch: String,
            houName: String?,
            dateLabel: String?,
        ): List<HeaderPair> {
            val pairs = mutableListOf<HeaderPair>()
            term?.let { pairs += HeaderPair(KEY_TERM, it) }
            if (branch.isNotBlank()) pairs += HeaderPair(KEY_MONTH_BRANCH, branch)
            houName?.takeIf { it.isNotBlank() }?.let { pairs += HeaderPair(KEY_HOU, it.trim()) }
            dateLabel?.takeIf { it.isNotBlank() }?.let { pairs += HeaderPair(KEY_DATE, it.trim()) }
            return pairs
        }

        /** 折叠裁决：展开态全可见；折叠态超容量部分标记可折叠，行数不丢。 */
        private fun decideFold(rowCount: Int, expanded: Boolean, tier: FontSizeTier): FoldDecision {
            val capacity = when (tier) {
                FontSizeTier.SMALL -> COLLAPSED_CAP_SMALL
                FontSizeTier.MEDIUM -> COLLAPSED_CAP_MEDIUM
                FontSizeTier.LARGE -> COLLAPSED_CAP_LARGE
            }
            val overflow = if (expanded) 0 else (rowCount - capacity).coerceAtLeast(0)
            val visible = if (expanded) rowCount else capacity.coerceAtMost(rowCount)
            return FoldDecision(
                expanded = expanded,
                capacity = capacity,
                visibleRowCount = visible,
                overflowRowCount = overflow,
                expandable = overflow > 0,
            )
        }
    }
}

/**
 * 月令卡三区裁决纯函数门面（归功能侧）：规则收口在 [YuelingCardPlannerContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [YuelingCardPlannerContract.YuelingCardResult]，不裸写嵌套类型。
 */
object YuelingCardPlanner : YuelingCardPlannerContract {

    /** 裁决门面：委托 [YuelingCardPlannerContract.Contract.plan]，纯函数无附加状态。 */
    fun plan(input: YuelingCardPlannerContract.CardInput): YuelingCardPlannerContract.YuelingCardResult =
        YuelingCardPlannerContract.Contract.plan(input)
}
