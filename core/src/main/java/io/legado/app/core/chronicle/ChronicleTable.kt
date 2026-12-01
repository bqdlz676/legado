package io.legado.app.core.chronicle

/**
 * 史实年表编制与纪年换算内核（纯 JVM，功能侧冻结项；不联网、不读外部年表文件）。
 *
 * ## 职责边界（与既有内核的分工）
 *
 * - 对 W60 回放时间轴（`core/.../campaign/BattleReplayTimeline.kt`）：W60 管整局逐回合帧轴——
 *   回合 → 时间戳映射、关键帧识别、拖动定位与时点状态；本层只做历史事件按公元年 / 年号 / 干支
 *   编排成表、同年在位帝王标注、原著与史实年份冲突并列、缺年份区间估计。本层不持有回合帧、
 *   不读回放时钟、不产出关键帧。
 * - 对 W57 人物档案（`app/.../help/artifact/PersonProfileMerge.kt`）：W57 管人物字段级取信、
 *   同名消歧与人物字段冲突留痕；本层只编制事件年份与纪年换算，不合并人物档案、不做字段位次取信。
 * - 年表 UI（行卷、标注、筛选跳转）与真实全量年号表扩表另单；本内核只给不可变结论与纯函数。
 *
 * ## 口径与边界
 *
 * 事件由调用方以注入只读快照 [ChronicleEvent] 列表传入；换算所需年号条目、干支锚点均为内置常量
 * （依据见 [Contract.ERA_REGISTRY] 与 [Contract.GANZHI_ANCHOR_YEAR] 的 KDoc）。空表、年号未登记、
 * 公元年非法（≤0）、干支串非法、序年小于元年（改元无元年）、缺年份过半，一律落到 sealed 分支，
 * 禁 `null` 兜底、禁静默择一、禁空白态。
 *
 * 〔闰年 / 闰月口径〕本层按公元自然年与干支年层级换算，不处理农历闰月置闰、节气月建；
 * 日级日历与闰月编排属日历层另单，不在本年表内核内推算。
 */
interface ChronicleTableContract {

    /**
     * 内置年号在位条目（不可变）。
     *
     * @param era 年号名（如「贞观」）；换算与在位标注以此为键。
     * @param ruler 在位帝王可读名（仅标注回源，不参与换算裁决）。
     * @param firstYear 年号元年对应的公元年；序年 1 即落此年。
     * @param lastYear 年号在位末年对应的公元年；序年换算结果超出此年即拒绝。
     */
    data class EraEntry(
        val era: String,
        val ruler: String,
        val firstYear: Int,
        val lastYear: Int,
    )

    /**
     * 单条年表事件（注入只读快照；两种年份口径分列，不互相覆盖）。
     *
     * @param id 事件标识；空白即不可回源，整条拒绝。
     * @param label 事件可读短句；可直接进年表行。
     * @param era 帝王年号标注（如「贞观」）；null 表示无年号标注。
     * @param eraYear 年号序年（元年 = 1）；与 [era] 成对出现，改元当年序年重新自 1 起计。
     * @param originalYear 原著纪年公元年（一手记载口径）；null 表示原著未记公元年。
     * @param factualYear 史实纪年公元年（考订口径）；null 表示史实未考得公元年。
     */
    data class ChronicleEvent(
        val id: String,
        val label: String,
        val era: String? = null,
        val eraYear: Int? = null,
        val originalYear: Int? = null,
        val factualYear: Int? = null,
    )

    /**
     * 年份区间；两端为 null 表示该侧无上下文邻接事件，不补默认端点、不猜开放边界。
     *
     * @param lower 区间下限（含）；null = 早于首条已知事件，下限开放。
     * @param upper 区间上限（含）；null = 晚于末条已知事件，上限开放。
     */
    data class YearRange(
        val lower: Int?,
        val upper: Int?,
    )

    /**
     * 已编排成行的单条事件（不可变）；行表按 [year] 升序、同序按 [id] 确定性排序。
     *
     * @param id 事件标识，回指 [ChronicleEvent.id]。
     * @param label 事件可读短句。
     * @param year 排序主锚年：史实年优先，其次年号换算年，再次原著年；估计年取区间中位偏下。
     * @param originalYear 原著纪年公元年；无记载为 null。
     * @param factualYear 史实纪年公元年；无记载为 null。
     * @param reign 同年在位帝王标注；该年不在内置年号区间内为 null，不猜朝代。
     * @param ganzhi 主锚年对应的干支纪年串。
     * @param estimated 主锚年是否为区间估计值。
     * @param conflict 原著与史实两种年份是否不一致。
     */
    data class ChronicleRow(
        val id: String,
        val label: String,
        val year: Int,
        val originalYear: Int?,
        val factualYear: Int?,
        val reign: String?,
        val ganzhi: String,
        val estimated: Boolean,
        val conflict: Boolean,
    )

    /**
     * 原著 / 史实年份冲突记录：两说并列保留，不静默择一、不剥离记载口径。
     *
     * @param id 冲突事件标识。
     * @param originalYear 原著纪年公元年。
     * @param factualYear 史实纪年公元年。
     * @param note 冲突依据一句中文，说明两说分歧与并列口径。
     */
    data class YearConflict(
        val id: String,
        val originalYear: Int,
        val factualYear: Int,
        val note: String,
    )

    /**
     * 缺年份区间估计记录：由前后已知事件年份夹出区间，而非留空或填定值。
     *
     * @param id 事件标识。
     * @param label 事件可读短句。
     * @param range 上下文邻接事件夹出的年份区间。
     * @param note 估计口径一句中文，说明区间来源。
     */
    data class YearEstimate(
        val id: String,
        val label: String,
        val range: YearRange,
        val note: String,
    )

    /**
     * 五态封闭结论：成表 / 有冲突 / 含估计 / 拒绝 / 数据不足，互斥，禁 null 兜底。
     * 分支优先级：拒绝与数据不足先于冲突，冲突先于估计，全部确定无冲突才落成表。
     */
    sealed interface ChronicleResult {

        /** 完整成表：年份皆确定、无冲突；[events] 升序，[span] 为首末主锚年区间。 */
        data class Tabulated(
            val events: List<ChronicleRow>,
            val span: YearRange,
        ) : ChronicleResult

        /** 有冲突：[events] 已编排，[conflicts] 逐条原著 / 史实分歧并列留痕。 */
        data class Conflicted(
            val events: List<ChronicleRow>,
            val conflicts: List<YearConflict>,
        ) : ChronicleResult

        /** 含估计：[events] 已编排，[estimated] 逐条缺年份的区间估计；估计行不冒充定值。 */
        data class Estimated(
            val events: List<ChronicleRow>,
            val estimated: List<YearEstimate>,
        ) : ChronicleResult

        /** 拒绝：年号未登记 / 公元年非法 / 干支串非法 / 序年小于元年等硬伤；[reason] 带回中文理由。 */
        data class Rejected(val reason: String) : ChronicleResult

        /** 数据不足：事件表为空或缺年份过半；区别于「有数据但换算不成」的拒绝态。 */
        data class InsufficientData(val reason: String) : ChronicleResult
    }

    /** 判定规则与换算口径集中处（纯函数，阈值 / 常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 干支锚点公元年。
         *
         * 依据：通行干支纪年常识——1984 年农历为甲子年；本层不引外部干支表，自锚点起按
         * 十天干、十二地支循环推算。锚点集中此处，若 B 段考订需换锚点只改这一行。
         */
        const val GANZHI_ANCHOR_YEAR: Int = 1984

        /** 锚点年对应的干支串；与 [GANZHI_ANCHOR_YEAR] 成对，改锚点须同步改此值。 */
        const val GANZHI_ANCHOR_LABEL: String = "甲子"

        /** 十天干固定顺序；干支正逆推与合法性校验均按此序，禁散落另一处副本。 */
        val STEMS: List<String> = listOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")

        /** 十二地支固定顺序；与 [STEMS] 同位循环配成六十甲子。 */
        val BRANCHES: List<String> = listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")

        /** 六十甲子周期；干支纪年每 60 年一轮回。 */
        private const val GANZHI_CYCLE: Int = 60

        /**
         * 内置年号在位表。
         *
         * 依据：正史通行纪年常识（贞观 / 开元 / 天宝 / 洪武 / 康熙 / 乾隆各自元年与末年），
         * 仅覆盖本单夹具与演示所需条目；真实全量年号表（含改元、并立政权、年号复用）另单扩表，
         * 本层不联网、不读外部年表文件。扩表时条目按此结构追加，不改换算函数。
         */
        val ERA_REGISTRY: List<EraEntry> = listOf(
            EraEntry(era = "贞观", ruler = "唐太宗 李世民", firstYear = 627, lastYear = 649),
            EraEntry(era = "开元", ruler = "唐玄宗 李隆基", firstYear = 713, lastYear = 741),
            EraEntry(era = "天宝", ruler = "唐玄宗 李隆基", firstYear = 742, lastYear = 756),
            EraEntry(era = "洪武", ruler = "明太祖 朱元璋", firstYear = 1368, lastYear = 1398),
            EraEntry(era = "康熙", ruler = "清圣祖 玄烨", firstYear = 1662, lastYear = 1722),
            EraEntry(era = "乾隆", ruler = "清高宗 弘历", firstYear = 1736, lastYear = 1795),
        )

        /**
         * 编制入口：事件快照列表 → 五态结论；校验顺序见 [ChronicleResult] KDoc。
         * 本函数纯，不读时钟、不抛异常、不做网络读取。
         */
        fun build(events: List<ChronicleEvent>): ChronicleResult {
            // 闸门①：空表。无事件不算「年表平稳」，显式落数据不足，不出空白行卷。
            if (events.isEmpty()) {
                return ChronicleResult.InsufficientData("事件表为空，无可编制的年表")
            }

            // 闸门②：逐条字段硬伤；命中即拒绝，理由原样带回，不继续编排。
            val fieldIssue = validateEvents(events)
            if (fieldIssue != null) {
                return ChronicleResult.Rejected(fieldIssue)
            }

            val resolved = events.map { resolve(it) }
            val knownCount = resolved.count { it.year != null }
            val missingCount = resolved.size - knownCount

            // 闸门③：缺年份过半。少量缺失走区间估计；过半则上下文不足以夹出可靠区间，落数据不足。
            if (missingCount * 2 > resolved.size) {
                return ChronicleResult.InsufficientData(
                    "事件年份缺失过半：$missingCount / ${resolved.size}，上下文不足以夹出区间估计",
                )
            }

            // 缺年份按前后邻接已知事件夹区间；两端无邻接则端点开放，不补默认年。
            val estimates = buildEstimates(events, resolved)
            val estimateById = estimates.associateBy { it.id }

            val conflicts = mutableListOf<YearConflict>()
            val rows = resolved.map { r ->
                val event = r.event
                val estimate = estimateById[event.id]
                val year = r.year ?: anchorYearOf(estimate?.range)
                val reign = reignAt(year)
                val conflict = event.originalYear != null &&
                    event.factualYear != null &&
                    event.originalYear != event.factualYear
                if (conflict) {
                    conflicts += YearConflict(
                        id = event.id,
                        originalYear = event.originalYear!!,
                        factualYear = event.factualYear!!,
                        note = "原著纪年 ${event.originalYear} 与史实纪年 ${event.factualYear} 不一致，两说并列留痕，不静默择一",
                    )
                }
                ChronicleRow(
                    id = event.id,
                    label = event.label,
                    year = year,
                    originalYear = event.originalYear,
                    factualYear = event.factualYear,
                    reign = reign,
                    ganzhi = yearToGanzhi(year),
                    estimated = estimate != null,
                    conflict = conflict,
                )
            }.sortedWith(compareBy({ it.year }, { it.id }))

            return when {
                conflicts.isNotEmpty() -> ChronicleResult.Conflicted(events = rows, conflicts = conflicts)
                estimates.isNotEmpty() -> ChronicleResult.Estimated(events = rows, estimated = estimates)
                else -> {
                    val span = YearRange(rows.first().year, rows.last().year)
                    ChronicleResult.Tabulated(events = rows, span = span)
                }
            }
        }

        /**
         * 年号纪年换算公元年：序年 n → 条目元年 + n - 1（元年 = 首年，改元当年序年自 1 重计）。
         * 年号未登记、序年小于 1、换算结果超出在位末年均返回 null，交调用方走拒绝分支。
         */
        fun eraToYear(era: String, eraYear: Int): Int? {
            val entry = ERA_REGISTRY.firstOrNull { it.era == era } ?: return null
            if (eraYear < 1) return null
            val converted = entry.firstYear + eraYear - 1
            if (converted > entry.lastYear) return null
            return converted
        }

        /** 公元年查同年在位帝王；该年不在内置年号区间内返回 null，不猜朝代归属。 */
        fun reignAt(year: Int): String? =
            ERA_REGISTRY.firstOrNull { year in it.firstYear..it.lastYear }?.ruler

        /**
         * 公元年正推干支：干 = 锚点起序年差 mod 10，支 = 序年差 mod 12。
         * 入参须为公元正数年；非法年由 [build] 闸门拒绝，本函数不做平台依赖校验。
         */
        fun yearToGanzhi(year: Int): String {
            val diff = year - GANZHI_ANCHOR_YEAR
            val stem = STEMS[((diff % STEMS.size) + STEMS.size) % STEMS.size]
            val branch = BRANCHES[((diff % BRANCHES.size) + BRANCHES.size) % BRANCHES.size]
            return stem + branch
        }

        /**
         * 干支逆推公元年：先在六十甲子中定位序位，再按 [referenceYear] 就近取同周期年份。
         * 干支串非法（长度不对、干支字不在表内、干支 parity 不配）或参考年非正数年返回 null。
         */
        fun ganzhiToYear(label: String, referenceYear: Int): Int? {
            if (referenceYear <= 0) return null
            if (label.length != 2) return null
            val stemIdx = STEMS.indexOf(label[0].toString())
            val branchIdx = BRANCHES.indexOf(label[1].toString())
            if (stemIdx < 0 || branchIdx < 0) return null
            // 合法甲子干支同位次奇偶一致；奇偶相左（如甲丑）是不存在的配法。
            if (((stemIdx - branchIdx) % 2 + 2) % 2 != 0) return null

            val offset = (0 until GANZHI_CYCLE).firstOrNull {
                it % STEMS.size == stemIdx && it % BRANCHES.size == branchIdx
            } ?: return null

            var year = GANZHI_ANCHOR_YEAR + offset
            // 就近折到参考年前后半周期内；窗口外的同干支年份属另一轮甲子，不臆断归属。
            while (year > referenceYear + GANZHI_CYCLE / 2) year -= GANZHI_CYCLE
            while (year < referenceYear - GANZHI_CYCLE / 2 + 1) year += GANZHI_CYCLE
            return year
        }

        /** 逐条字段闸门：返回中文理由即硬伤；null = 字段齐备可进入编排。 */
        private fun validateEvents(events: List<ChronicleEvent>): String? {
            for (event in events) {
                if (event.id.isBlank()) {
                    return "存在事件标识空白的条目，年表无法回源定位"
                }
                // 年号与序年必须成对：有年号无年序 = 改元无元年；有序年无年号 = 纪年不可归属。
                if (event.era != null && event.eraYear == null) {
                    return "改元无元年：年号「${event.era}」未登记序年"
                }
                if (event.era == null && event.eraYear != null) {
                    return "序年 ${event.eraYear} 无对应年号标注，纪年不可归属"
                }
                if (event.eraYear != null && event.eraYear!! < 1) {
                    return "改元无元年：序年 ${event.eraYear} 小于元年（元年 = 1）"
                }
                if (event.era != null) {
                    val entry = ERA_REGISTRY.firstOrNull { it.era == event.era }
                        ?: return "年号「${event.era}」未登记，纪年无法换算"
                    val converted = entry.firstYear + event.eraYear!! - 1
                    if (converted > entry.lastYear) {
                        return "年号「${event.era}」序年 ${event.eraYear} 超出在位末年 ${entry.lastYear}"
                    }
                }
                if (event.originalYear != null && event.originalYear <= 0) {
                    return "原著纪年公元年非法（${event.originalYear} ≤ 0）"
                }
                if (event.factualYear != null && event.factualYear <= 0) {
                    return "史实纪年公元年非法（${event.factualYear} ≤ 0）"
                }
            }
            return null
        }

        /** 单事件年份取信：史实年 > 年号换算年 > 原著年；三者皆缺为 null，进入估计分支。 */
        private fun resolve(event: ChronicleEvent): Resolved {
            val eraYear = event.era?.let { era ->
                ERA_REGISTRY.firstOrNull { it.era == era }?.let { entry ->
                    entry.firstYear + (event.eraYear ?: 1) - 1
                }
            }
            val year = event.factualYear ?: eraYear ?: event.originalYear
            return Resolved(event = event, year = year)
        }

        /** 按原始顺序用前后已知事件夹区间；前无邻接下限开放，后无邻接上限开放。 */
        private fun buildEstimates(
            events: List<ChronicleEvent>,
            resolved: List<Resolved>,
        ): List<YearEstimate> {
            val years = resolved.map { it.year }
            val estimates = mutableListOf<YearEstimate>()
            for (index in events.indices) {
                if (years[index] != null) continue
                val event = events[index]
                val prev = years.take(index).lastOrNull { it != null }
                val next = years.drop(index + 1).firstOrNull { it != null }
                val range = YearRange(lower = prev?.let { it + 1 }, upper = next?.let { it - 1 })
                estimates += YearEstimate(
                    id = event.id,
                    label = event.label,
                    range = range,
                    note = "原著与史实均未记年，按前后邻接已知事件夹出区间估计，不作定值",
                )
            }
            return estimates
        }

        /** 估计锚年：双端齐全取中位偏下；单端取该端；双端开放（理论上已被过半闸门拦截）取 0 占位并标估计。 */
        private fun anchorYearOf(range: YearRange?): Int {
            range ?: return 0
            val lower = range.lower
            val upper = range.upper
            return when {
                lower != null && upper != null -> (lower + upper) / 2
                lower != null -> lower
                upper != null -> upper
                else -> 0
            }
        }

        /** 单事件换算中间结果：原始快照 + 已解得主锚年（null = 缺年份，待估计）。 */
        private data class Resolved(
            val event: ChronicleEvent,
            val year: Int?,
        )
    }
}

/**
 * 年表纯函数门面（归功能侧）：规则收口在 [ChronicleTableContract.Contract]，
 * 本对象只做门面转发。写法口径同 W60 回放门面：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object ChronicleTableAdvisor : ChronicleTableContract {

    /** 编制门面：委托 [ChronicleTableContract.Contract.build]，纯函数无附加状态。 */
    fun build(events: List<ChronicleTableContract.ChronicleEvent>): ChronicleTableContract.ChronicleResult =
        ChronicleTableContract.Contract.build(events)

    /** 年号换算门面：委托 [ChronicleTableContract.Contract.eraToYear]。 */
    fun eraToYear(era: String, eraYear: Int): Int? =
        ChronicleTableContract.Contract.eraToYear(era, eraYear)

    /** 在位帝王标注门面：委托 [ChronicleTableContract.Contract.reignAt]。 */
    fun reignAt(year: Int): String? =
        ChronicleTableContract.Contract.reignAt(year)

    /** 干支正推门面：委托 [ChronicleTableContract.Contract.yearToGanzhi]。 */
    fun yearToGanzhi(year: Int): String =
        ChronicleTableContract.Contract.yearToGanzhi(year)

    /** 干支逆推门面：委托 [ChronicleTableContract.Contract.ganzhiToYear]。 */
    fun ganzhiToYear(label: String, referenceYear: Int): Int? =
        ChronicleTableContract.Contract.ganzhiToYear(label, referenceYear)
}
