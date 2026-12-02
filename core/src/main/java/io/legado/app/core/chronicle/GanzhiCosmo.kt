package io.legado.app.core.chronicle

/**
 * 国学层干支 / 五行 / 卦气判定内核（纯 JVM 纯函数；不联网、不读时钟、不读历书、
 * 不引日期库、不引平台包）。
 *
 * 补四组纯判定：月建地支、五鼠遁时干支、五行归属与生克、十二消息卦卦气爻位。
 *
 * ## 职责边界（只读调用、互不回写）
 * - 年干支 / 日干支归 `help.chrono.Chronology` 与 [SexagenaryCycleContract]；本层不复算、
 *   不建六十甲子表，日干由调用方传入。
 * - 节气交节时刻 / 天文黄经 / 候次归节气层另单；本层只收「是否已过节令交接」布尔口径。
 * - 农历置闰归 [LunarMonthCalendarContract]；本层闰月仅作入参注记，不自行判闰。
 *
 * ## 口径与边界
 * 月建以节气为界（立春换寅月，正月建寅）；时干支以 23:00 北京时间换日起子时
 * （切片-27 冲突 6）。非法入参一律落 sealed 结论并带回理由，禁 null 兜底、禁就近猜测、
 * 禁静默择一。本层只出名称枚举与文案键，不内置中文展示句；五行单字「木火土金水」
 * 不进多字词命中门（切片-27 冲突 8）。
 */
interface GanzhiCosmoContract {

    /** 五行枚举：木 / 火 / 土 / 金 / 水；label 单字名，virtue 为《洪范》德行短语键。 */
    enum class Element(
        val label: String,
        val virtue: String,
    ) {
        WOOD("木", "曲直"),
        FIRE("火", "炎上"),
        EARTH("土", "稼穑"),
        METAL("金", "从革"),
        WATER("水", "润下"),
    }

    /** 两五行关系四态：相生 / 相克 / 同类 / 无关系。 */
    enum class Relation(val label: String) {
        SHENG("相生"),
        KE("相克"),
        SAME("同类"),
        NONE("无关系"),
    }

    /**
     * 子时跨日口径：23:00–24:00 夜子时归属。[NEXT_DAY] 为冲突 6 通行口径（23:00 换日，
     * 夜子时归次日日柱）；[SAME_DAY] 供取另一传承的调用方显式选择。
     */
    enum class ZiMode(val label: String) {
        NEXT_DAY("夜子时归次日"),
        SAME_DAY("夜子时归当日"),
    }

    /** 五行归属来源：天干字 / 地支字 / 多字词白名单。 */
    enum class SourceKind(val label: String) {
        STEM("天干"),
        BRANCH("地支"),
        WORD("多字词"),
    }

    /** 月建结论：解得 / 拒绝（越界或口径缺失），互斥，禁 null 兜底。 */
    sealed interface MonthJianResult {

        /**
         * 解得月建地支。
         * @param branch 月建地支名（如「寅」）。
         * @param pastJieqi 入参口径：是否已过当月节令交接。
         * @param leapMonth 入参标记：是否农历闰月；闰月承前一常月，本层不自行置闰。
         * @param note 口径注记一句；无附加口径时为空串。
         */
        data class Resolved(
            val branch: String,
            val pastJieqi: Boolean,
            val leapMonth: Boolean,
            val note: String,
        ) : MonthJianResult

        /** 不可受理：月份越界等硬伤；[reason] 带回中文理由，不落默认地支。 */
        data class Rejected(val reason: String) : MonthJianResult
    }

    /** 时干支结论：解得 / 拒绝。 */
    sealed interface HourGanzhiResult {

        /**
         * 解得时干支。
         * @param ganzhi 时干支两字（天干 + 地支，如「甲子」）。
         * @param branch 时辰地支名。
         * @param shichenIndex 时辰序位 0..11（子为 0，亥为 11）。
         * @param mode 子时跨日口径。
         * @param note 跨日 / 边界注记一句；无附加口径时为空串。
         */
        data class Resolved(
            val ganzhi: String,
            val branch: String,
            val shichenIndex: Int,
            val mode: ZiMode,
            val note: String,
        ) : HourGanzhiResult

        /** 不可受理：时辰越界、日干天干未知或干支字非法。 */
        data class Rejected(val reason: String) : HourGanzhiResult
    }

    /** 五行归属结论：解得 / 总名 / 未命中。 */
    sealed interface WuxingResult {

        /**
         * 解得五行归属。
         * @param element 五行枚举。
         * @param source 命中来源（天干 / 地支 / 多字词）。
         * @param token 命中的原始入参词。
         */
        data class Resolved(
            val element: Element,
            val source: SourceKind,
            val token: String,
        ) : WuxingResult

        /** 总名词：如「五行」为体系总名，不归属某一行。 */
        data class GenericWord(val token: String) : WuxingResult

        /** 未命中：单字五行按冲突 8 不进词典，或词不在多字词白名单内。 */
        data class Missed(val reason: String) : WuxingResult
    }

    /** 卦气结论：解得卦名爻位 / 拒绝（表外日期）。 */
    sealed interface GuaqiResult {

        /**
         * 解得卦气条目。
         * @param guaName 消息卦名（复 / 临 / 泰 / 大壮 / 夬 / 乾 / 姤 / 遁 / 否 / 观 / 剥 / 坤）。
         * @param yaoStatus 六爻自下而上，true 阳爻、false 阴爻。
         * @param yangCount 阳爻数（0..6）。
         * @param rangeLabel 通行公历区间标签（兜底近似，非天文交节时刻）。
         * @param note 流派 / 闰日兜底注记一句。
         */
        data class Resolved(
            val guaName: String,
            val yaoStatus: List<Boolean>,
            val yangCount: Int,
            val rangeLabel: String,
            val note: String,
        ) : GuaqiResult

        /** 不可受理：月日越界或不成合法公历日期。 */
        data class Rejected(val reason: String) : GuaqiResult
    }

    /** 判定规则与常量表集中处（纯函数，阈值 / 常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 十天干固定顺序；与既有干支内核同序，禁散落另一处副本。 */
        val STEMS: List<String> = listOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")

        /** 十二地支固定顺序；子为 0、亥为 11。 */
        val BRANCHES: List<String> =
            listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")

        /** 月建表（公历月 1..12 索引）：已过当月节令交接后的建支，正月建寅。 */
        private val PAST_JIEQI_BRANCH: List<String> =
            listOf("丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥", "子")

        /** 未过节令交接时的建支：沿上一节令月建支，与上表同位错一月。 */
        private val BEFORE_JIEQI_BRANCH: List<String> =
            listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")

        /** 五鼠遁起子时干序位：甲己 0、乙庚 2、丙辛 4、丁壬 6、戊癸 8。 */
        private val HOUR_START_STEM: Map<Char, Int> = mapOf(
            '甲' to 0, '己' to 0,
            '乙' to 2, '庚' to 2,
            '丙' to 4, '辛' to 4,
            '丁' to 6, '壬' to 6,
            '戊' to 8, '癸' to 8,
        )

        /** 天干五行：甲乙木、丙丁火、戊己土、庚辛金、壬癸水。 */
        private val STEM_ELEMENT: Map<String, Element> = mapOf(
            "甲" to Element.WOOD, "乙" to Element.WOOD,
            "丙" to Element.FIRE, "丁" to Element.FIRE,
            "戊" to Element.EARTH, "己" to Element.EARTH,
            "庚" to Element.METAL, "辛" to Element.METAL,
            "壬" to Element.WATER, "癸" to Element.WATER,
        )

        /** 地支五行：寅卯木、巳午火、辰戌丑未土、申酉金、亥子水。 */
        private val BRANCH_ELEMENT: Map<String, Element> = mapOf(
            "寅" to Element.WOOD, "卯" to Element.WOOD,
            "巳" to Element.FIRE, "午" to Element.FIRE,
            "辰" to Element.EARTH, "戌" to Element.EARTH,
            "丑" to Element.EARTH, "未" to Element.EARTH,
            "申" to Element.METAL, "酉" to Element.METAL,
            "亥" to Element.WATER, "子" to Element.WATER,
        )

        /** 五行多字词白名单（冲突 8：单字不进；此处只收 ≥2 字词）。 */
        private val WORD_ELEMENT: Map<String, Element> = mapOf(
            "曲直" to Element.WOOD,
            "盛德在木" to Element.WOOD,
            "炎上" to Element.FIRE,
            "稼穑" to Element.EARTH,
            "从革" to Element.METAL,
            "润下" to Element.WATER,
        )

        /** 五行总名词：命中不归属单行，落 [WuxingResult.GenericWord]。 */
        private val GENERIC_WORDS: Set<String> = setOf("五行")

        /** 冲突 8 明令不进词典的五行单字；作为未命中特例显式留痕。 */
        private val SINGLE_ELEMENT_CHARS: Set<String> = setOf("木", "火", "土", "金", "水")

        /** 相生环：木 → 火 → 土 → 金 → 水 → 木。 */
        private val SHENG_NEXT: Map<Element, Element> = mapOf(
            Element.WOOD to Element.FIRE,
            Element.FIRE to Element.EARTH,
            Element.EARTH to Element.METAL,
            Element.METAL to Element.WATER,
            Element.WATER to Element.WOOD,
        )

        /** 相克环：木 → 土 → 水 → 火 → 金 → 木。 */
        private val KE_NEXT: Map<Element, Element> = mapOf(
            Element.WOOD to Element.EARTH,
            Element.EARTH to Element.WATER,
            Element.WATER to Element.FIRE,
            Element.FIRE to Element.METAL,
            Element.METAL to Element.WOOD,
        )

        /**
         * 十二消息卦表（通行卦气说兜底；《易纬·稽览图》体系，仓内无该经，标「经典说体系，
         * 文献待补」，不挂假出处）。公历起日为近似锚点，非天文交节时刻。
         * @param yaoStatus 六爻自下而上。
         */
        private data class GuaqiEntry(
            val guaName: String,
            val startMonth: Int,
            val startDay: Int,
            val yaoStatus: List<Boolean>,
            val rangeLabel: String,
        )

        /** 消息卦序：复阳生 → 六阳乾 → 消至六阴坤；表内序即冬至后消长序。 */
        private val GUAQI_TABLE: List<GuaqiEntry> = listOf(
            GuaqiEntry("临", 1, 20, listOf(true, true, false, false, false, false), "大寒–立春前"),
            GuaqiEntry("泰", 2, 4, listOf(true, true, true, false, false, false), "立春–惊蛰前"),
            GuaqiEntry("大壮", 3, 6, listOf(true, true, true, true, false, false), "惊蛰–清明前"),
            GuaqiEntry("夬", 4, 5, listOf(true, true, true, true, true, false), "清明–立夏前"),
            GuaqiEntry("乾", 5, 6, listOf(true, true, true, true, true, true), "立夏–芒种前"),
            GuaqiEntry("姤", 6, 6, listOf(false, true, true, true, true, true), "芒种–小暑前"),
            GuaqiEntry("遁", 7, 7, listOf(false, false, true, true, true, true), "小暑–立秋前"),
            GuaqiEntry("否", 8, 8, listOf(false, false, false, true, true, true), "立秋–白露前"),
            GuaqiEntry("观", 9, 8, listOf(false, false, false, false, true, true), "白露–寒露前"),
            GuaqiEntry("剥", 10, 8, listOf(false, false, false, false, false, true), "寒露–立冬前"),
            GuaqiEntry("坤", 11, 8, listOf(false, false, false, false, false, false), "立冬–冬至前"),
            GuaqiEntry("复", 12, 22, listOf(true, false, false, false, false, false), "冬至–大寒前"),
        )

        private const val MIN_MONTH = 1
        private const val MAX_MONTH = 12
        private const val MIN_HOUR = 0
        private const val MAX_HOUR = 23
        private const val MAX_DAY = 31

        /**
         * 月建入口：公历月 + 节令交接口径 → 月建地支结论。纯函数，不读时钟、不抛异常。
         * @param month 公历月 1..12；越界落 [MonthJianResult.Rejected]。
         * @param pastJieqi 是否已过当月节令交接（true 取节后建支，false 取节前建支）。
         * @param leapMonth 是否农历闰月；true 注记「闰月承前一常月」，本层不自行置闰。
         */
        fun monthJian(month: Int, pastJieqi: Boolean, leapMonth: Boolean = false): MonthJianResult {
            if (month !in MIN_MONTH..MAX_MONTH) {
                return MonthJianResult.Rejected(
                    "公历月越界：$month，须落 $MIN_MONTH..$MAX_MONTH，不就近夹取",
                )
            }
            val index = month - 1
            val branch = if (pastJieqi) PAST_JIEQI_BRANCH[index] else BEFORE_JIEQI_BRANCH[index]
            val note = if (leapMonth) {
                "农历闰月：月建承前一常月（无中气置闰口径，闰月地支与前一常月相同）"
            } else {
                ""
            }
            return MonthJianResult.Resolved(branch, pastJieqi, leapMonth, note)
        }

        /**
         * 时干支入口：时辰 + 当日天干（或当日干支两字）→ 五鼠遁时干支结论。纯函数。
         * @param hour 时辰钟点 0..23；23 点为夜子时，0 点为早子时。
         * @param dayGanzhi 当日天干单字或干支两字（取首字天干）；未知 / 非法落拒绝。
         * @param mode 子时跨日口径，默认 [ZiMode.NEXT_DAY]（冲突 6：23:00 换日）。
         */
        fun hourGanzhi(hour: Int, dayGanzhi: String, mode: ZiMode = ZiMode.NEXT_DAY): HourGanzhiResult {
            if (hour !in MIN_HOUR..MAX_HOUR) {
                return HourGanzhiResult.Rejected(
                    "时辰越界：$hour 点，须落 $MIN_HOUR..$MAX_HOUR，不就近归时辰",
                )
            }
            val stemChar = dayGanzhi.trim().firstOrNull()
                ?: return HourGanzhiResult.Rejected("日干为空：天干未知，无法起子时，不默认取甲")
            val startStem = HOUR_START_STEM[stemChar]
                ?: return HourGanzhiResult.Rejected(
                    "日干天干「$stemChar」不在十天干表内，五鼠遁无起子时口径",
                )
            val branchIndex = hourToBranchIndex(hour)
            val branch = BRANCHES[branchIndex]
            val stemIndex = (startStem + branchIndex) % STEMS.size
            val note = when {
                hour == 23 && mode == ZiMode.NEXT_DAY ->
                    "夜子时 23:00–24:00 按换日口径归次日日柱；日干支推进由日干支层处理"
                hour == 23 && mode == ZiMode.SAME_DAY ->
                    "夜子时按「归当日」口径裁定；日柱不随夜子时推进"
                else -> ""
            }
            return HourGanzhiResult.Resolved(
                ganzhi = STEMS[stemIndex] + branch,
                branch = branch,
                shichenIndex = branchIndex,
                mode = mode,
                note = note,
            )
        }

        /** 干支字五行归属：天干 / 地支单字 → 五行；自由文本词请走 [elementOfWord]。 */
        fun elementOfGanzhiChar(token: String): WuxingResult {
            val ch = token.trim()
            if (ch.length != 1) {
                return WuxingResult.Missed("干支字「$token」须为单字；多字词请走多字词白名单入口")
            }
            STEM_ELEMENT[ch]?.let { return WuxingResult.Resolved(it, SourceKind.STEM, ch) }
            BRANCH_ELEMENT[ch]?.let { return WuxingResult.Resolved(it, SourceKind.BRANCH, ch) }
            return WuxingResult.Missed("干支字「$ch」不在天干 / 地支表内，五行无法归属")
        }

        /**
         * 自由文本五行词入口：仅多字词白名单命中（冲突 8）。单字五行显式不命中，
         * 不假高亮；不在白名单内落未命中。
         */
        fun elementOfWord(word: String): WuxingResult {
            val token = word.trim()
            if (token.isEmpty()) return WuxingResult.Missed("词为空，无五行可归属")
            if (token.length == 1 && SINGLE_ELEMENT_CHARS.contains(token)) {
                return WuxingResult.Missed(
                    "单字「$token」按冲突 8 不进全局词典：五行单字不在正文高亮 / 气泡命中门内",
                )
            }
            if (GENERIC_WORDS.contains(token)) return WuxingResult.GenericWord(token)
            WORD_ELEMENT[token]?.let { return WuxingResult.Resolved(it, SourceKind.WORD, token) }
            return WuxingResult.Missed("词「$token」不在五行多字词白名单内，不臆断五行归属")
        }

        /**
         * 两五行关系判定：同类 / 相生 / 相克 / 无关系四态。按 [a] 对 [b] 主动向，
         * a 生 b、a 克 b；反向不互换。
         */
        fun relation(a: Element, b: Element): Relation {
            if (a == b) return Relation.SAME
            if (SHENG_NEXT[a] == b) return Relation.SHENG
            if (KE_NEXT[a] == b) return Relation.KE
            return Relation.NONE
        }

        /**
         * 卦气入口：公历月日 → 消息卦名与六爻爻位（通行卦气说兜底）。纯函数；
         * 区间按半开 [起日, 下一卦起日) 归属。
         * @param month 公历月 1..12。
         * @param day 公历日 1..31；2 月 29 闰日按相邻区间兜底归属并加注记。
         */
        fun guaqi(month: Int, day: Int): GuaqiResult {
            if (month !in MIN_MONTH..MAX_MONTH) {
                return GuaqiResult.Rejected("公历月越界：$month，须落 $MIN_MONTH..$MAX_MONTH")
            }
            if (day !in 1..MAX_DAY) {
                return GuaqiResult.Rejected("公历日越界：$month 月 $day 日，须落 1..$MAX_DAY")
            }
            val entry = locateEntry(month, day)
                ?: return GuaqiResult.Rejected("日期 $month/$day 落在卦气表覆盖区间之外，不臆配卦名")
            val leapNote = if (month == 2 && day == 29) {
                "闰日按相邻通行卦气区间兜底归属；流派差异未验证，条目标「通行卦气说」"
            } else {
                "通行卦气说兜底；卦配月法存在流派差异，本层不做唯一正统断言"
            }
            return GuaqiResult.Resolved(
                guaName = entry.guaName,
                yaoStatus = entry.yaoStatus,
                yangCount = entry.yaoStatus.count { it },
                rangeLabel = entry.rangeLabel,
                note = leapNote,
            )
        }

        /** 时辰钟点 → 地支序位：23 点与 0 点同属子时；其余按两小时一支顺排。 */
        private fun hourToBranchIndex(hour: Int): Int = when (hour) {
            23, 0 -> 0
            else -> ((hour + 1) / 2) % BRANCHES.size
        }

        /** 定位卦气条目：年内最后一个起日不晚于当日者；早于 1/20 或晚于 12/22 归复卦。 */
        private fun locateEntry(month: Int, day: Int): GuaqiEntry? {
            val today = month * 100 + day
            val beforeFirst = today < (GUAQI_TABLE.first().startMonth * 100 + GUAQI_TABLE.first().startDay)
            if (beforeFirst) return GUAQI_TABLE.last()
            return GUAQI_TABLE.lastOrNull { it.startMonth * 100 + it.startDay <= today }
        }
    }
}

/**
 * 国学干支 / 五行 / 卦气纯函数门面（归功能侧）：规则收口在
 * [GanzhiCosmoContract.Contract]，本对象只做门面转发，全限定嵌套类型不绕行。
 */
object GanzhiCosmoAdvisor : GanzhiCosmoContract {

    /** 月建门面：委托 [Contract.monthJian]，纯函数无附加状态。 */
    fun monthJian(month: Int, pastJieqi: Boolean, leapMonth: Boolean = false): GanzhiCosmoContract.MonthJianResult =
        GanzhiCosmoContract.Contract.monthJian(month, pastJieqi, leapMonth)

    /** 时干支门面：委托 [Contract.hourGanzhi]。 */
    fun hourGanzhi(
        hour: Int,
        dayGanzhi: String,
        mode: GanzhiCosmoContract.ZiMode = GanzhiCosmoContract.ZiMode.NEXT_DAY,
    ): GanzhiCosmoContract.HourGanzhiResult =
        GanzhiCosmoContract.Contract.hourGanzhi(hour, dayGanzhi, mode)

    /** 干支字五行门面：委托 [Contract.elementOfGanzhiChar]。 */
    fun elementOfGanzhiChar(token: String): GanzhiCosmoContract.WuxingResult =
        GanzhiCosmoContract.Contract.elementOfGanzhiChar(token)

    /** 多字词五行门面：委托 [Contract.elementOfWord]。 */
    fun elementOfWord(word: String): GanzhiCosmoContract.WuxingResult =
        GanzhiCosmoContract.Contract.elementOfWord(word)

    /** 生克关系门面：委托 [Contract.relation]。 */
    fun relation(a: GanzhiCosmoContract.Element, b: GanzhiCosmoContract.Element): GanzhiCosmoContract.Relation =
        GanzhiCosmoContract.Contract.relation(a, b)

    /** 卦气门面：委托 [Contract.guaqi]。 */
    fun guaqi(month: Int, day: Int): GanzhiCosmoContract.GuaqiResult =
        GanzhiCosmoContract.Contract.guaqi(month, day)
}
