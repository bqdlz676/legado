package io.legado.app.core.chronicle

/**
 * 干支纪年与生肖换算内核（纯 JVM，自实现算术；不联网、不读外部年表文件、不引日期库）。
 *
 * ## 要解决的问题
 *
 * 给定公元自然年，正推该年的干支（十天干 × 十二地支配成六十甲子）与对应生肖；
 * 给定干支串，校验合法性并反查最近年份、列出指定区间内全部同干支年份；
 * 校验干支与生肖是否相配。天干、地支、生肖顺序与取模均为本层内置常量，
 * 不依赖 `java.time` 或任何第三方历法库。
 *
 * ## 职责边界（与既有内核的分工）
 *
 * - 对 W75 年表（[ChronicleTableContract]）：W75 是事件成表内核——事件按公元年 / 年号编排成行、
 *   同年帝王标注、原著与史实冲突并列；其内部另有一份 1984 甲子锚点的干支正逆推。本层是独立的
 *   干支 / 生肖纯算术换算件，锚点取通行口径「公元 4 年为甲子」（4 与 1984 相差 1980，恰为 60 的
 *   整数倍，两锚点等价）；W75 成表需要干支生肖标注时可调用本层，两套换算互不读写、各自维护常量。
 * - 对 W105 政权并行纪年（[RegimeCalendarContract]）：W105 只管同年在多政权下的年号与年次对照，
 *   不算干支、不配生肖；本层不排并立政权、不查年号在位区间。
 * - 月建（节气月干支）与日柱（日干支）不在本件：本层只按公元自然年归年干支，日级干支、
 *   节气换月建属日历 / 节气层另单。按干支日推算的传统节日（如端午、重阳等日级节庆）亦不在本件。
 *
 * ## 口径与边界
 *
 * 公元年须为正整数；年份 ≤0（含公元前、公元 0 年）显式落 [CycleResult.OutOfRange]，不做公元前折算、
 * 不占位。干支串非法（长度不对、干支字不在表内、干支奇偶不配）、生肖字非法、区间倒置、区间跨度过大、
 * 区间内无匹配年，一律落到 sealed 分支并带回中文理由，禁 `null` 兜底、禁就近猜测、禁静默择一、禁空白态。
 * 本层只按公元自然年换算，不处理农历闰月置闰；农历年与公历年的日级交界归属归日历层另单。
 */
interface SexagenaryCycleContract {

    /**
     * 四态封闭结论：解得 / 多候选歧义 / 越出可受理年份 / 数据不足或非法入参，互斥，禁 null 兜底。
     * 分支优先级：年份越界与入参硬伤先于歧义；区间内唯一命中落 [Resolved]；命中 ≥2 个同年份候选
     * 落 [Ambiguous] 并列不择优；无匹配或字段硬伤落 [InsufficientData]。
     */
    sealed interface CycleResult {

        /**
         * 解得：干支与生肖均已确定。
         *
         * @param ganzhi 干支串（如「甲子」）；生肖单查场景天干不锁定时留空串，见 [Contract.resolveZodiac]。
         * @param zodiac 生肖名（如「鼠」）。
         */
        data class Resolved(
            val ganzhi: String,
            val zodiac: String,
        ) : CycleResult

        /**
         * 多候选歧义：同一干支 60 年一轮，给定区间 / 参考年附近命中 ≥2 个等权候选；
         * [years] 按年份升序全部并列保留，不按远近 / 强弱择优。
         *
         * @param years 候选年份升序列表。
         * @param reason 歧义依据一句中文，说明并列口径。
         */
        data class Ambiguous(
            val years: List<Int>,
            val reason: String,
        ) : CycleResult

        /**
         * 越出可受理年份：公元年 ≤0，或区间端点 ≤0；本层不收公元前纪年。
         *
         * @param year 触发越界的年份（非法端点原值带回，便于回源定位）。
         * @param reason 越界依据一句中文。
         */
        data class OutOfRange(
            val year: Int,
            val reason: String,
        ) : CycleResult

        /**
         * 数据不足 / 不可受理：干支字非法、生肖字非法、干支奇偶不配、区间倒置、区间跨度过大、
         * 区间内无匹配年；[reason] 带回中文理由，不就近截断、不落默认干支。
         */
        data class InsufficientData(val reason: String) : CycleResult
    }

    /** 判定规则与换算口径集中处（纯函数，阈值 / 常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 干支锚点公元年：公元 4 年为甲子年（通行干支纪年口径）。
         *
         * 依据：公元 4 年农历甲子；与 W75 内置锚点 1984 甲子相差 1980 年，1980 = 60 × 33，
         * 两锚点等价。锚点集中此处，若考订需换锚点只改这一行；换锚点须同步核对 [ANCHOR_LABEL]。
         */
        const val ANCHOR_YEAR: Int = 4

        /** 锚点年对应的干支串；与 [ANCHOR_YEAR] 成对，改锚点须同步改此值。 */
        const val ANCHOR_LABEL: String = "甲子"

        /** 十天干固定顺序；干支正逆推与合法性校验均按此序，禁散落另一处副本。 */
        val STEMS: List<String> = listOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")

        /** 十二地支固定顺序；与 [STEMS] 同位循环配成六十甲子。 */
        val BRANCHES: List<String> =
            listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")

        /**
         * 十二生肖固定顺序；与 [BRANCHES] 同位对应（子鼠、丑牛……亥猪）。
         * 生肖只锁地支，不锁天干：同一地支配五个天干，故生肖单查不产出唯一干支。
         */
        val ZODIACS: List<String> =
            listOf("鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪")

        /** 六十甲子周期；干支纪年每 60 年一轮回。 */
        const val GANZHI_CYCLE: Int = 60

        /**
         * 反查区间跨度上限（含两端）。
         *
         * 为什么设上限：跨度过大时区间内同干支候选年份成批出现，枚举返回既无决策价值又放大
         * 调用方遍历成本；超过此跨度先拒绝并提示收窄区间，而不是静默截断。阈值集中此处可调。
         */
        const val MAX_SPAN: Int = 6000

        /**
         * 公元年正推入口：公元年 → 四态结论。
         * 本函数纯：不读时钟、不抛异常、不做网络读取。
         *
         * @param year 公元年（须为正整数；≤0 落 [CycleResult.OutOfRange]）。
         */
        fun resolveYear(year: Int): CycleResult {
            // 闸门①：年份非法。本层只收公元正数年，公元前不折算、不占位。
            if (year <= 0) {
                return CycleResult.OutOfRange(
                    year = year,
                    reason = "公元年非法（$year ≤ 0），本层不做公元前纪年折算",
                )
            }
            val ganzhi = yearToGanzhi(year)
            return CycleResult.Resolved(ganzhi = ganzhi, zodiac = zodiacOfYear(year))
        }

        /**
         * 干支串校验入口：干支 → 四态结论；合法则带回相配生肖，非法落 [CycleResult.InsufficientData]。
         * 本函数纯：不读时钟、不抛异常。
         *
         * @param label 干支串（须为两字：天干 + 地支，且奇偶相配）。
         */
        fun resolveGanzhi(label: String): CycleResult {
            val parsed = parseGanzhi(label)
                ?: return CycleResult.InsufficientData(illegalGanzhiReason(label))
            val (stemIdx, branchIdx) = parsed
            return CycleResult.Resolved(
                ganzhi = STEMS[stemIdx] + BRANCHES[branchIdx],
                zodiac = ZODIACS[branchIdx],
            )
        }

        /**
         * 生肖单查入口：生肖名 → 四态结论。
         *
         * 生肖只对应地支、不锁天干，故 [CycleResult.Resolved.ganzhi] 留空串；需要完整干支请走
         * [resolveYear] 或 [resolveGanzhi]。生肖字不在内置生肖表内落 [CycleResult.InsufficientData]。
         */
        fun resolveZodiac(zodiac: String): CycleResult {
            val branchIdx = ZODIACS.indexOf(zodiac)
            if (branchIdx < 0) {
                return CycleResult.InsufficientData(
                    "生肖字「$zodiac」不在内置生肖表内，生肖无法归属",
                )
            }
            return CycleResult.Resolved(ganzhi = "", zodiac = ZODIACS[branchIdx])
        }

        /**
         * 干支与生肖一致性校验：两者相配落 [CycleResult.Resolved]；任一非法或不相配落
         * [CycleResult.InsufficientData]，带回中文理由，不静默改配。
         *
         * @param ganzhi 干支串（两字）。
         * @param zodiac 生肖名（单字）。
         */
        fun checkConsistency(ganzhi: String, zodiac: String): CycleResult {
            val parsed = parseGanzhi(ganzhi)
                ?: return CycleResult.InsufficientData(illegalGanzhiReason(ganzhi))
            val branchIdx = parsed.second
            val zodiacIdx = ZODIACS.indexOf(zodiac)
            if (zodiacIdx < 0) {
                return CycleResult.InsufficientData(
                    "生肖字「$zodiac」不在内置生肖表内，一致性校验无法进行",
                )
            }
            if (zodiacIdx != branchIdx) {
                return CycleResult.InsufficientData(
                    "干支「$ganzhi」属地支「${BRANCHES[branchIdx]}」（生肖${ZODIACS[branchIdx]}），" +
                        "与所给生肖「$zodiac」不相配",
                )
            }
            return CycleResult.Resolved(ganzhi = STEMS[parsed.first] + BRANCHES[branchIdx], zodiac = zodiac)
        }

        /**
         * 区间反查入口：干支 + 闭区间 [lower, upper] → 四态结论；区间内全部匹配年升序列出。
         * 区间内唯一命中落 [CycleResult.Resolved]；≥2 命中落 [CycleResult.Ambiguous] 并列；
         * 无匹配落 [CycleResult.InsufficientData]。本函数纯：不读时钟、不抛异常。
         *
         * @param label 干支串（两字，奇偶相配）。
         * @param lower 区间下限（含，须为正整数）。
         * @param upper 区间上限（含，须为正整数）。
         */
        fun findYears(label: String, lower: Int, upper: Int): CycleResult {
            // 闸门①：端点年份非法；本层不收公元前纪年。
            if (lower <= 0 || upper <= 0) {
                val bad = if (lower <= 0) lower else upper
                return CycleResult.OutOfRange(
                    year = bad,
                    reason = "区间端点非法（$bad ≤ 0），本层不做公元前纪年折算",
                )
            }
            // 闸门②：区间倒置；下限晚于上限不是可求解的区间。
            if (lower > upper) {
                return CycleResult.InsufficientData(
                    "区间倒置：下限 $lower 晚于上限 $upper，无可枚举的年份范围",
                )
            }
            // 闸门③：跨度过大；候选成批出现无决策价值，先拒绝并提示收窄区间。
            if (upper - lower > MAX_SPAN) {
                return CycleResult.InsufficientData(
                    "区间跨度 ${upper - lower} 年超过上限 $MAX_SPAN 年，请收窄查询区间",
                )
            }
            val parsed = parseGanzhi(label)
                ?: return CycleResult.InsufficientData(illegalGanzhiReason(label))

            val matches = yearsMatching(parsed.first, parsed.second, lower, upper)
            return when (matches.size) {
                0 -> CycleResult.InsufficientData(
                    "区间 $lower–$upper 内无干支「$label」对应的年份",
                )
                1 -> CycleResult.Resolved(ganzhi = label, zodiac = ZODIACS[parsed.second])
                else -> CycleResult.Ambiguous(
                    years = matches,
                    reason = "干支「$label」每 $GANZHI_CYCLE 年一轮，区间内命中 ${matches.size} 个候选年份，并列保留不择优",
                )
            }
        }

        /**
         * 最近年份反查：干支 + 参考年 → 四态结论；取距参考年最近的同干支年份。
         * 参考年恰为两个候选正中（等距 30 年）落 [CycleResult.Ambiguous] 并列；唯一最近落
         * [CycleResult.Resolved]。需要具体年份值时用 [nearestYearOf] 纯算术函数。
         */
        fun nearestYear(label: String, referenceYear: Int): CycleResult {
            if (referenceYear <= 0) {
                return CycleResult.OutOfRange(
                    year = referenceYear,
                    reason = "参考年非法（$referenceYear ≤ 0），本层不做公元前纪年折算",
                )
            }
            val parsed = parseGanzhi(label)
                ?: return CycleResult.InsufficientData(illegalGanzhiReason(label))

            val nearest = nearestYearOf(label, referenceYear)
                ?: return CycleResult.InsufficientData(
                    "干支「$label」在六十甲子中无对应序位",
                )
            // 等距判定：参考年到最近候选与上一轮 / 下一轮候选距离相等时，两个候选并列歧义。
            val prev = nearest - GANZHI_CYCLE
            val next = nearest + GANZHI_CYCLE
            val dNearest = Math.abs(nearest - referenceYear)
            val tiedYears = listOf(prev, nearest, next)
                .filter { Math.abs(it - referenceYear) == dNearest }
                .sorted()
            if (tiedYears.size >= 2) {
                return CycleResult.Ambiguous(
                    years = tiedYears,
                    reason = "参考年 $referenceYear 恰为两个同干支候选正中，等距 ${dNearest} 年，并列不择优",
                )
            }
            return CycleResult.Resolved(ganzhi = label, zodiac = ZODIACS[parsed.second])
        }

        /**
         * 最近年份纯算术反查：干支串合法时返回距 [referenceYear] 最近的同干支公元年；
         * 干支非法或参考年非正整数返回 null，交调用方走 sealed 分支。与 W75 逆推口径一致：
         * 先在六十甲子中定位序位，再按参考年就近折到前后半周期内。
         */
        fun nearestYearOf(label: String, referenceYear: Int): Int? {
            if (referenceYear <= 0) return null
            val parsed = parseGanzhi(label) ?: return null
            val offset = cycleOffset(parsed.first, parsed.second) ?: return null

            var year = ANCHOR_YEAR + offset
            val half = GANZHI_CYCLE / 2
            // 就近折到参考年前后半周期内；窗口外的同干支年份属另一轮甲子，不臆断归属。
            while (year > referenceYear + half) year -= GANZHI_CYCLE
            while (year < referenceYear - half + 1) year += GANZHI_CYCLE
            return year
        }

        /**
         * 公元年正推干支（底层纯算术；入参合法性由上层闸门保证）。
         * 干 = 锚点起序年差 mod 10，支 = 序年差 mod 12；负数取模先归一到非负。
         */
        fun yearToGanzhi(year: Int): String {
            val diff = year - ANCHOR_YEAR
            val stem = STEMS[((diff % STEMS.size) + STEMS.size) % STEMS.size]
            val branch = BRANCHES[((diff % BRANCHES.size) + BRANCHES.size) % BRANCHES.size]
            return stem + branch
        }

        /** 公元年对应生肖：由地支序位直取 [ZODIACS]；入参合法性由上层闸门保证。 */
        fun zodiacOfYear(year: Int): String {
            val diff = year - ANCHOR_YEAR
            val branchIdx = ((diff % BRANCHES.size) + BRANCHES.size) % BRANCHES.size
            return ZODIACS[branchIdx]
        }

        /**
         * 干支串解析：返回 (天干序位, 地支序位)；非法返回 null。
         * 校验项：长度恰为 2、首字在天干表、次字在地支表、干支奇偶相配（甲子同位次奇偶一致，
         * 奇偶相左如「甲丑」是不存在的配法）。
         */
        private fun parseGanzhi(label: String): Pair<Int, Int>? {
            if (label.length != 2) return null
            val stemIdx = STEMS.indexOf(label[0].toString())
            val branchIdx = BRANCHES.indexOf(label[1].toString())
            if (stemIdx < 0 || branchIdx < 0) return null
            // 合法甲子干支同位次奇偶一致；奇偶相左即不存在的配法。
            if (((stemIdx - branchIdx) % 2 + 2) % 2 != 0) return null
            return stemIdx to branchIdx
        }

        /** 干支序位 → 六十甲子内偏移（0..59）；奇偶不配的组合无偏移，返回 null。 */
        private fun cycleOffset(stemIdx: Int, branchIdx: Int): Int? =
            (0 until GANZHI_CYCLE).firstOrNull {
                it % STEMS.size == stemIdx && it % BRANCHES.size == branchIdx
            }

        /** 枚举闭区间内同干支年份；升序，确定性排序不随遍历序漂移。 */
        private fun yearsMatching(stemIdx: Int, branchIdx: Int, lower: Int, upper: Int): List<Int> {
            val offset = cycleOffset(stemIdx, branchIdx) ?: return emptyList()
            val first = ANCHOR_YEAR + offset
            val out = mutableListOf<Int>()
            // 从 ≥ lower 的第一轮候选起枚举，步长一个甲子周期。
            var year = first
            while (year < lower) year += GANZHI_CYCLE
            while (year <= upper) {
                out += year
                year += GANZHI_CYCLE
            }
            return out
        }

        /** 干支非法的中文理由；按长度 / 字表 / 奇偶不配分别回源。 */
        private fun illegalGanzhiReason(label: String): String = when {
            label.length != 2 -> "干支串「$label」长度不为 2（干支须为一天干一地支两字）"
            STEMS.indexOf(label.firstOrNull()?.toString() ?: "") < 0 ->
                "干支首字「${label.firstOrNull()}」不在十天干表内"
            BRANCHES.indexOf(label.getOrNull(1)?.toString() ?: "") < 0 ->
                "干支次字「${label.getOrNull(1)}」不在十二地支表内"
            else -> "干支「$label」奇偶不配，六十甲子中不存在此配法"
        }
    }
}

/**
 * 干支生肖换算纯函数门面（归功能侧）：规则收口在 [SexagenaryCycleContract.Contract]，
 * 本对象只做门面转发。写法口径同 W75 / W105 门面：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object SexagenaryCycleAdvisor : SexagenaryCycleContract {

    /** 公元年正推门面：委托 [SexagenaryCycleContract.Contract.resolveYear]，纯函数无附加状态。 */
    fun resolveYear(year: Int): SexagenaryCycleContract.CycleResult =
        SexagenaryCycleContract.Contract.resolveYear(year)

    /** 干支校验门面：委托 [SexagenaryCycleContract.Contract.resolveGanzhi]。 */
    fun resolveGanzhi(label: String): SexagenaryCycleContract.CycleResult =
        SexagenaryCycleContract.Contract.resolveGanzhi(label)

    /** 生肖单查门面：委托 [SexagenaryCycleContract.Contract.resolveZodiac]。 */
    fun resolveZodiac(zodiac: String): SexagenaryCycleContract.CycleResult =
        SexagenaryCycleContract.Contract.resolveZodiac(zodiac)

    /** 一致性校验门面：委托 [SexagenaryCycleContract.Contract.checkConsistency]。 */
    fun checkConsistency(ganzhi: String, zodiac: String): SexagenaryCycleContract.CycleResult =
        SexagenaryCycleContract.Contract.checkConsistency(ganzhi, zodiac)

    /** 区间反查门面：委托 [SexagenaryCycleContract.Contract.findYears]。 */
    fun findYears(label: String, lower: Int, upper: Int): SexagenaryCycleContract.CycleResult =
        SexagenaryCycleContract.Contract.findYears(label, lower, upper)

    /** 最近年份反查门面：委托 [SexagenaryCycleContract.Contract.nearestYear]。 */
    fun nearestYear(label: String, referenceYear: Int): SexagenaryCycleContract.CycleResult =
        SexagenaryCycleContract.Contract.nearestYear(label, referenceYear)

    /** 最近年份纯算术门面：委托 [SexagenaryCycleContract.Contract.nearestYearOf]。 */
    fun nearestYearOf(label: String, referenceYear: Int): Int? =
        SexagenaryCycleContract.Contract.nearestYearOf(label, referenceYear)
}
