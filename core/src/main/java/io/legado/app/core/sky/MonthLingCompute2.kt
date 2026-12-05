package io.legado.app.core.sky

import io.legado.app.core.chronicle.GanzhiCosmoContract
import io.legado.app.core.chronicle.JieqiSolverContract
import io.legado.app.core.chronicle.SexagenaryCycleContract

/**
 * FU-237 月令纯函数内核（纯 JVM 纯函数；不联网、不读时钟、不读历书文件、不引平台包）。
 *
 * ## 干什么 / 为什么
 *
 * 给定一个公历年月日，归出该日所属的：月令（孟春 / 仲春 / 季春……十二名目）、所属节气段
 * （当前节气名 + 下一节气名）、当月消息卦（复 / 临 / 泰 / 大壮 / 夬 / 乾 / 姤 / 遁 / 否 /
 * 观 / 剥 / 坤）、当月中气；另出「全年二十四节气近似表」生成函数。本件是历法牌 / 月令卡
 * （FU-239 / FU-240）与节气盘（FU-238）的日历侧纯计算源头，不做渲染、不持有视图状态。
 *
 * ## 与既有内核的分工（只读调用、互不回写）
 *
 * - 年干支换算归 FU-107 [SexagenaryCycleContract]：本件只调用其年干支结论，不重写六十甲子表。
 * - 消息卦爻位与卦名查表归 [GanzhiCosmoContract]：本件只取卦名，不另抄十二辟卦锚点表。
 * - 交节天文时刻 / 黄经反解归 [JieqiSolverContract]：本件只取其 24 节气名与锚黄经作单一来源，
 *   不反解交节瞬间；低精度天文求解仍走彼件。农历朔闰 / 无中气置闰不在本件口径内。
 *
 * ## 精度与误差（写进返回值，不只写在注释里）
 *
 * 交节日采用通行「平气近似锚点」（每月固定公历月日），**不是**天文定气交节时刻；定气因
 * 地球轨道椭圆与章动，相邻节气长度不等，平气固定锚点与历书交节日的标称误差带为
 * [Contract.TOLERANCE_DAYS] 天（±1 天，日级，不做钟点精度）。表内每条与解得结论都带回
 * [MonthLing.errorToleranceDays]；需要交节瞬间 / 进度相位的调用方走 JieqiSolver，不走本件。
 *
 * ## 口径与边界
 *
 * 节气月以近似锚点为界：半开区间 [本日锚点, 下一锚点)；1 月 1 日至小寒前一段归入上一年
 * 冬至（仲冬）段。非法日期（年月越界、日不存在、闰年误置 2/29）一律落 [Outcome.Rejected]，
 * 禁 `null` 兜底、禁就近夹取、禁静默纠正。
 */
interface MonthLingContract2 {

    /** 节气性质：节（月建之始，立春惊蛰清明……）/ 中气（每月所藏，雨水春分谷雨……）。 */
    enum class QiKind(val label: String) { JIE("节"), ZHONGQI("中气") }

    /**
     * 单条全年节气表条目（不可变）。
     *
     * @param index 年内序位 0..23，按公历时间从 小寒 到 冬至 排列。
     * @param name 节气名（立春 / 雨水……），与 [JieqiSolverContract] 24 名同源。
     * @param anchorMonth 近似锚点公历月 1..12。
     * @param anchorDay 近似锚点公历日 1..31。
     * @param kind 节 / 中气。
     * @param longitudeDeg 锚定太阳视黄经（度）；取自 JieqiSolver 节气表，本件不另算。
     * @param errorToleranceDays 交节日标称误差带（天）；日级近似，不代表钟点精度。
     */
    data class TermAnchor(
        val index: Int,
        val name: String,
        val anchorMonth: Int,
        val anchorDay: Int,
        val kind: QiKind,
        val longitudeDeg: Double,
        val errorToleranceDays: Double,
    )

    /**
     * 月令解得结论（不可变标量集）。
     *
     * @param year 入参公元年。
     * @param month 入参公历月 1..12。
     * @param day 入参公历日 1..31。
     * @param ganzhiYear 年干支两字（取自 FU-107）；年干支不可受理时为空串。
     * @param lingLabel 月令名目：孟春 / 仲春 / 季春 / 孟夏……季冬。
     * @param season 所属季：春 / 夏 / 秋 / 冬。
     * @param termName 当日所属节气段的节气名。
     * @param nextTermName 下一节气名（环序）。
     * @param guaName 当月消息卦名。
     * @param zhongQi 当月中气名。
     * @param errorToleranceDays 交节日标称误差带（天），与表条目同口径。
     * @param note 流派 / 边界注记一句；无附加口径时为空串。
     */
    data class MonthLing(
        val year: Int,
        val month: Int,
        val day: Int,
        val ganzhiYear: String,
        val lingLabel: String,
        val season: String,
        val termName: String,
        val nextTermName: String,
        val guaName: String,
        val zhongQi: String,
        val errorToleranceDays: Double,
        val note: String,
    )

    /** 两态封闭结论：解得 / 拒绝，互斥，禁 null 兜底。 */
    sealed interface Outcome {

        /** 解得：月令、节气段、卦、中气均已确定。 */
        data class Resolved(val ling: MonthLing) : Outcome

        /** 不可受理：日期非法或不成合法公历日；[reason] 带回中文理由，不就近纠正。 */
        data class Rejected(val reason: String) : Outcome
    }

    /** 判定规则与常量表集中处（纯函数，阈值 / 常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 交节日标称误差带（天）：平气固定锚点对历书定气交节日的日级容差；不做钟点精度。 */
        const val TOLERANCE_DAYS: Double = 1.0

        /** 可受理公元年下界：与 FU-107 年干支口径一致，不收公元前纪年。 */
        const val MIN_YEAR: Int = 1

        /** 可受理公元年上界：民用公历量程兜底；超出按越界拒绝。 */
        const val MAX_YEAR: Int = 9999

        /** 节气总数：二十四节气。 */
        const val TERM_COUNT: Int = 24

        /**
         * 二十四节气近似锚点表（公历时间序：小寒 → 冬至）。
         * 锚月 / 锚日为通行平气近似值；黄经只作回源标注，归属判定不依赖黄经。
         * 节 / 中气划分：奇数位（小寒、立春……）为节，偶数位为中气。
         */
        private val ANCHORS: List<Triple<String, Int, Int>> = listOf(
            Triple("小寒", 1, 6),
            Triple("大寒", 1, 20),
            Triple("立春", 2, 4),
            Triple("雨水", 2, 19),
            Triple("惊蛰", 3, 6),
            Triple("春分", 3, 21),
            Triple("清明", 4, 5),
            Triple("谷雨", 4, 20),
            Triple("立夏", 5, 6),
            Triple("小满", 5, 21),
            Triple("芒种", 6, 6),
            Triple("夏至", 6, 21),
            Triple("小暑", 7, 7),
            Triple("大暑", 7, 23),
            Triple("立秋", 8, 8),
            Triple("处暑", 8, 23),
            Triple("白露", 9, 8),
            Triple("秋分", 9, 23),
            Triple("寒露", 10, 8),
            Triple("霜降", 10, 23),
            Triple("立冬", 11, 7),
            Triple("小雪", 11, 22),
            Triple("大雪", 12, 7),
            Triple("冬至", 12, 22),
        )

        /** 节气 → 月令名目（孟仲季 + 季名）；两节气共一节气月。 */
        private val TERM_TO_LING: Map<String, Pair<String, String>> = mapOf(
            "立春" to ("孟春" to "春"), "雨水" to ("孟春" to "春"),
            "惊蛰" to ("仲春" to "春"), "春分" to ("仲春" to "春"),
            "清明" to ("季春" to "春"), "谷雨" to ("季春" to "春"),
            "立夏" to ("孟夏" to "夏"), "小满" to ("孟夏" to "夏"),
            "芒种" to ("仲夏" to "夏"), "夏至" to ("仲夏" to "夏"),
            "小暑" to ("季夏" to "夏"), "大暑" to ("季夏" to "夏"),
            "立秋" to ("孟秋" to "秋"), "处暑" to ("孟秋" to "秋"),
            "白露" to ("仲秋" to "秋"), "秋分" to ("仲秋" to "秋"),
            "寒露" to ("季秋" to "秋"), "霜降" to ("季秋" to "秋"),
            "立冬" to ("孟冬" to "冬"), "小雪" to ("孟冬" to "冬"),
            "大雪" to ("仲冬" to "冬"), "冬至" to ("仲冬" to "冬"),
            "小寒" to ("季冬" to "冬"), "大寒" to ("季冬" to "冬"),
        )

        /** 月令名目 → 当月中气；中气归属同节气月。 */
        private val LING_TO_ZHONGQI: Map<String, String> = mapOf(
            "孟春" to "雨水", "仲春" to "春分", "季春" to "谷雨",
            "孟夏" to "小满", "仲夏" to "夏至", "季夏" to "大暑",
            "孟秋" to "处暑", "仲秋" to "秋分", "季秋" to "霜降",
            "孟冬" to "小雪", "仲冬" to "冬至", "季冬" to "大寒",
        )

        /**
         * 解得入口：公历年月日 → 月令两态结论。纯函数，不读时钟、不抛运行时异常。
         *
         * @param year 公元年；须落 [MIN_YEAR, MAX_YEAR]，越界落 [Outcome.Rejected]。
         * @param month 公历月 1..12。
         * @param day 公历日；须为该年月真实存在的日（含闰年 2/29）。
         */
        fun resolve(year: Int, month: Int, day: Int): Outcome {
            if (year !in MIN_YEAR..MAX_YEAR) {
                return Outcome.Rejected("公元年 $year 越界：须落 $MIN_YEAR..$MAX_YEAR，不就近夹取")
            }
            if (month !in 1..12) {
                return Outcome.Rejected("公历月越界：$month，须落 1..12，不就近夹取")
            }
            val maxDay = daysInMonth(year, month)
            if (day !in 1..maxDay) {
                return Outcome.Rejected(
                    "公历日非法：$year 年 $month 月只有 $maxDay 天，$day 日不存在，不静默纠正",
                )
            }

            val anchorIndex = locateAnchor(month, day)
            val termName = ANCHORS[anchorIndex].first
            val nextTermName = ANCHORS[(anchorIndex + 1) % TERM_COUNT].first
            val (lingLabel, season) = TERM_TO_LING.getValue(termName)
            val zhongQi = LING_TO_ZHONGQI.getValue(lingLabel)

            // 卦名查表复用既有卦气内核（FU-237 不另抄辟卦锚点表）；其拒绝态降级为注记，不改判。
            val guaResult = GanzhiCosmoContract.Contract.guaqi(month, day)
            val guaName = when (guaResult) {
                is GanzhiCosmoContract.GuaqiResult.Resolved -> guaResult.guaName
                is GanzhiCosmoContract.GuaqiResult.Rejected -> ""
            }
            val guaNote = if (guaName.isEmpty()) "消息卦查表未命中，卦名留空，不臆配" else ""

            // 年干支复用 FU-107；其越界 / 非法态年干支留空串并注记，不影响月令结论。
            val ganzhiResult = SexagenaryCycleContract.Contract.resolveYear(year)
            val ganzhiYear = when (ganzhiResult) {
                is SexagenaryCycleContract.CycleResult.Resolved -> ganzhiResult.ganzhi
                else -> ""
            }
            val ganzhiNote = if (ganzhiYear.isEmpty()) "年干支 FU-107 未受理，年干支留空" else ""

            val note = listOf(guaNote, ganzhiNote)
                .filter { it.isNotEmpty() }
                .joinToString("；")

            val ling = MonthLing(
                year = year,
                month = month,
                day = day,
                ganzhiYear = ganzhiYear,
                lingLabel = lingLabel,
                season = season,
                termName = termName,
                nextTermName = nextTermName,
                guaName = guaName,
                zhongQi = zhongQi,
                errorToleranceDays = TOLERANCE_DAYS,
                note = note,
            )
            return Outcome.Resolved(ling)
        }

        /**
         * 全年二十四节气近似表生成函数：按公历时间序返回 24 条近似锚点条目；
         * 每条带回误差带 [TermAnchor.errorToleranceDays]。[year] 保留作未来天文历表接入位，
         * 本期平气近似锚点不随年漂移。
         */
        fun termTable(year: Int): List<TermAnchor> {
            if (year !in MIN_YEAR..MAX_YEAR) return emptyList()
            return ANCHORS.mapIndexed { index, (name, anchorMonth, anchorDay) ->
                val longitude = JieqiSolverContract.Contract.TERMS
                    .firstOrNull { it.name == name }
                    ?.anchorLongitudeDeg ?: Double.NaN
                TermAnchor(
                    index = index,
                    name = name,
                    anchorMonth = anchorMonth,
                    anchorDay = anchorDay,
                    kind = if (index % 2 == 0) QiKind.JIE else QiKind.ZHONGQI,
                    longitudeDeg = longitude,
                    errorToleranceDays = TOLERANCE_DAYS,
                )
            }
        }

        /** 定位当日所属锚点：年内最后一个锚点不晚于当日者；早于 1/6 归冬至（上年段）。 */
        private fun locateAnchor(month: Int, day: Int): Int {
            val today = month * 100 + day
            val first = ANCHORS.first().let { it.second * 100 + it.third }
            if (today < first) return ANCHORS.size - 1
            return ANCHORS.indices.lastOrNull {
                val (_, m, d) = ANCHORS[it]
                m * 100 + d <= today
            } ?: ANCHORS.size - 1
        }

        /** 该年月天数；闰年 2 月 29 天，纯算术格里高利历规则，不引日期库。 */
        private fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> 0
        }

        /** 闰年判定：四年一闰、百年不闰、四百年再闰。 */
        private fun isLeapYear(year: Int): Boolean =
            (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
    }
}

/**
 * FU-237 月令纯函数门面（归功能侧）：规则收口在 [MonthLingContract2.Contract]，
 * 本对象只做门面转发，全限定嵌套类型不绕行。
 */
object MonthLingCompute2 : MonthLingContract2 {

    /** 月令解得门面：委托 [MonthLingContract2.Contract.resolve]。 */
    fun resolve(year: Int, month: Int, day: Int): MonthLingContract2.Outcome =
        MonthLingContract2.Contract.resolve(year, month, day)

    /** 全年节气表门面：委托 [MonthLingContract2.Contract.termTable]。 */
    fun termTable(year: Int): List<MonthLingContract2.TermAnchor> =
        MonthLingContract2.Contract.termTable(year)
}
