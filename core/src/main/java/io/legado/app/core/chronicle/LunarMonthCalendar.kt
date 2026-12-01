package io.legado.app.core.chronicle

/**
 * 农历月表与闰月（朔望大小月）推演内核（纯 JVM，自实现归并判定；不联网、不读外部历书、
 * 不读系统时钟、不引任何第三方历法库）。
 *
 * ## 要解决的问题
 *
 * 给定一回归年范围内的朔日序列与中气序列（日序数由调用方注入，本层不解释绝对历元），
 * 纯算术归并出农历月表：相邻两朔间隔定大月（30 天）/ 小月（29 天）；某月区间内不含中气
 * 即判为闰月，闰月月名沿用前一月；逐月带回月次、月名、是否闰月、大小月、朔日序数与所属中气。
 *
 * ## 天文近似口径（依据写在常量 KDoc，本层不做实时天文推算）
 *
 * 朔望月平均约 29.5306 天，故相邻朔间隔只可能为 29（小月）或 30（大月），大小月交替排布；
 * 置闰采用传统「无中气置闰法」：一个农历月从本月朔日起、至次月朔日前一日止，区间内不含十二
 * 中气之一者即为闰月，闰月序号承前一月（如四月后之闰月称「闰四月」）。本层只做序列归并与
 * 置闰判定，朔日时刻、中气交节时刻的天文推算与全量历年历表数据源另单提供；本层不内置万年历表。
 *
 * ## 职责边界（与既有内核的分工）
 *
 * - 对 W146 干支内核（[SexagenaryCycleContract]）：干支纪年、生肖、日柱、月建干支一律归
 *   W146；本层只产出月表骨架（月次 / 闰月标记 / 大小月 / 朔日 / 中气归属），不配干支、不算生肖。
 * - 对 W130 节气物候内核（[SolarTermPhenologyContract]）：二十四节气交节、七十二候与农事
 *   条目归 W130；本层只认十二中气（雨水、春分……大寒）作为置闰判据，不排候次、不出物候描述。
 * - 真实历书朔望时刻接入、公历 ↔ 农历日级换算、传统节日编排归日历层另单；本内核只给不可变
 *   月表与 sealed 结论，不持有视图状态、不渲染。
 *
 * ## 口径与边界
 *
 * 朔序列非升序、朔间隔越界（<29 或 >30 天）、年内月数越界（须 12 或 13）、中气序列长度不符
 * （一年恒十二中气）、中气乱序、一年双闰、首月即闰（无前月可承序），一律落
 * [MonthOutcome.InsufficientData] 带回中文理由，禁 `null` 兜底、禁就近猜测、禁静默择一、
 * 禁空白态。中气名缺失、中气未被任何月收纳等可保留月表骨架的异常落 [MonthOutcome.Degraded]；
 * 中气与朔日边界重合按半开区间口径裁定后成表落 [MonthOutcome.Adjusted]。
 */
interface LunarMonthCalendarContract {

    /**
     * 中气事件（不可变）：一个十二中气在日序数轴上的落点。
     *
     * @param ordinal 中气发生日序数（与朔日序数同一计数轴；本层不解释历元起点）。
     * @param name 中气名（雨水 / 春分 / 谷雨 / 小满 / 夏至 / 大暑 / 处暑 / 秋分 / 霜降 /
     *   小雪 / 冬至 / 大寒）；空白由上层闸门记降级，不臆补。
     */
    data class QiEvent(
        val ordinal: Long,
        val name: String,
    )

    /**
     * 单月条目（不可变）：月表逐行带出，供上层成农历年表与 UI 贴层使用。
     *
     * @param monthOrdinal 年内月次，1..13；闰年第 13 位即闰月在序列中的位置。
     * @param name 月名（常月「四月」；闰月「闰四月」）。
     * @param isLeap 是否闰月；无中气之月为闰月。
     * @param leapOf 闰月所承前一月的月次（[monthOrdinal] 值）；常月为 null。
     * @param days 本月天数：29 小月 / 30 大月，由相邻朔间隔直取。
     * @param isLongMonth 大月标记：间隔 30 为大月，29 为小月。
     * @param newMoonOrdinal 本月朔日序数；本月自该日起、至次月朔日前一日止。
     * @param principalQi 本月所属中气名；闰月恒为 null，常月中气名缺失时亦为 null（降级标注）。
     * @param qiOrdinal 本月中气发生日序数；闰月与中气缺失月为 null。
     */
    data class LunarMonth(
        val monthOrdinal: Int,
        val name: String,
        val isLeap: Boolean,
        val leapOf: Int?,
        val days: Int,
        val isLongMonth: Boolean,
        val newMoonOrdinal: Long,
        val principalQi: String?,
        val qiOrdinal: Long?,
    )

    /**
     * 四态封闭结论：确定性成表 / 边界校正后成表 / 降级保留骨架 / 数据不足拒绝，互斥，禁 null 兜底。
     * 分支优先级：硬伤先落 [InsufficientData]；可保留骨架的异常落 [Degraded]；
     * 边界重合裁定落 [Adjusted]；全部口径自洽才落 [Built]。
     */
    sealed interface MonthOutcome {

        /**
         * 确定性成表：12 月无闰或 13 月单闰，朔间隔全部合法，中气齐全且归属明确。
         *
         * @param months 月表，按朔序升序；条目不可变。
         */
        data class Built(val months: List<LunarMonth>) : MonthOutcome

        /**
         * 边界校正后成表：中气日序数与某朔日重合，按半开区间口径 [本月朔, 次月朔) 裁定归属
         * （重合于次月朔日者归后一月），校正处记入 [reason]；裁定规则确定、可复算。
         *
         * @param months 校正后的月表，按朔序升序。
         * @param reason 校正依据一句中文，列出重合朔位与归月口径，回源用。
         */
        data class Adjusted(
            val months: List<LunarMonth>,
            val reason: String,
        ) : MonthOutcome

        /**
         * 降级保留骨架：月表大小月 / 闰月 / 朔日仍可成，但存在中气名缺失、中气未被任何月收纳、
         * 一月含两中气等异常；[months] 照常带回，异常月中气字段留空，不臆补中气名。
         *
         * @param months 降级月表，按朔序升序。
         * @param reason 降级依据一句中文，列明异常月次与缺失项。
         */
        data class Degraded(
            val months: List<LunarMonth>,
            val reason: String,
        ) : MonthOutcome

        /**
         * 数据不足 / 不可受理：朔序列不足、朔中气长度不符、朔间隔越界、月数越界、中气乱序、
         * 双闰、首月置闰；[reason] 带回中文理由，不就近截断、不落默认月表。
         */
        data class InsufficientData(val reason: String) : MonthOutcome
    }

    /** 判定规则与置闰口径集中处（纯函数，阈值 / 常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 平年年内月数：十二月，十二中气一一对应。 */
        const val MIN_MONTHS: Int = 12

        /** 闰年年内月数上限：十三月，其中一个闰月无中气，中气仍为十二。 */
        const val MAX_MONTHS: Int = 13

        /** 一年十二中气：与二十四节气同位的偶数节气；置闰判据只认这十二位。 */
        const val EXPECTED_QI_COUNT: Int = 12

        /** 小月天数：朔间隔 29 天为小月。 */
        const val SHORT_MONTH_DAYS: Int = 29

        /** 大月天数：朔间隔 30 天为大月。 */
        const val LONG_MONTH_DAYS: Int = 30

        /** 朔间隔下限（含）：短于 29 天不合朔望月近似口径，显式拒绝。 */
        const val MIN_SYNODIC_INTERVAL: Int = 29

        /** 朔间隔上限（含）：长于 30 天不合朔望月近似口径，显式拒绝。 */
        const val MAX_SYNODIC_INTERVAL: Int = 30

        /**
         * 十二月名固定顺序；月名与闰月承名均按此序，禁散落另一处副本。
         * 末月用「腊月」、十一月用「冬月」为传统农历月名通行口径。
         */
        val MONTH_NAMES: List<String> =
            listOf("正月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "冬月", "腊月")

        /** 十二中气固定顺序；中气名校验与回源排序按此序，禁散落另一处副本。 */
        val PRINCIPAL_QI_ORDER: List<String> =
            listOf("雨水", "春分", "谷雨", "小满", "夏至", "大暑", "处暑", "秋分", "霜降", "小雪", "冬至", "大寒")

        /**
         * 月表推演入口：朔日序列 + 中气序列 → 四态结论。
         * 本函数纯：不读时钟、不抛异常、不做网络读取、不查外部历表。
         *
         * @param newMoons 朔日序数升序列表；须 ≥3 个朔日方可成 12 月以上年表。
         * @param principalQi 十二中气事件列表；日期须升序，与朔序列同一计数轴。
         */
        fun build(newMoons: List<Long>, principalQi: List<QiEvent>): MonthOutcome {
            // 闸门①：朔序列不足——两个朔日之间只成一月，不足以构成一回归年月表。
            if (newMoons.size < 2) {
                return MonthOutcome.InsufficientData(
                    "朔日序列不足：实得 ${newMoons.size} 个朔日，至少 2 个方可成月，不臆补朔日",
                )
            }
            // 闸门②：中气序列为空——无置闰判据，不出默认月表。
            if (principalQi.isEmpty()) {
                return MonthOutcome.InsufficientData(
                    "中气序列为空：无中气可归属，无法判定置闰，不臆补中气",
                )
            }
            val monthsCount = newMoons.size - 1
            // 闸门③：年内月数越界；农历平年 12 月、闰年 13 月，其余月数不受理。
            if (monthsCount !in MIN_MONTHS..MAX_MONTHS) {
                return MonthOutcome.InsufficientData(
                    "年内月数越界：实得 $monthsCount 月，须落 $MIN_MONTHS..$MAX_MONTHS，不夹取到平 / 闰年",
                )
            }
            // 闸门④：朔中气长度不符；一年恒十二中气，闰年多出的是无中气闰月而非多出中气。
            if (principalQi.size != EXPECTED_QI_COUNT) {
                return MonthOutcome.InsufficientData(
                    "朔中气序列长度不符：$monthsCount 月对应中气须为 $EXPECTED_QI_COUNT 位，" +
                        "实得 ${principalQi.size} 位，不就近裁剪",
                )
            }
            // 闸门⑤：朔序列非严格升序；朔日乱序不成月表。
            for (i in 1 until newMoons.size) {
                if (newMoons[i] <= newMoons[i - 1]) {
                    return MonthOutcome.InsufficientData(
                        "朔序列非升序：第 $i 个朔日序数 ${newMoons[i]} 不晚于前一朔日 ${newMoons[i - 1]}",
                    )
                }
            }
            // 闸门⑥：朔间隔越界；朔望月近似 29.53 天，相邻朔只可 29 / 30，越界先拒绝不就近归整。
            for (i in 0 until monthsCount) {
                val gap = (newMoons[i + 1] - newMoons[i]).toInt()
                if (gap !in MIN_SYNODIC_INTERVAL..MAX_SYNODIC_INTERVAL) {
                    return MonthOutcome.InsufficientData(
                        "朔间隔越界：第 ${i + 1} 月朔间隔 $gap 天，须落 " +
                            "$MIN_SYNODIC_INTERVAL..$MAX_SYNODIC_INTERVAL，不就近夹取",
                    )
                }
            }
            // 闸门⑦：中气日期非升序；乱序中气归属无确定性口径。
            for (j in 1 until principalQi.size) {
                if (principalQi[j].ordinal <= principalQi[j - 1].ordinal) {
                    return MonthOutcome.InsufficientData(
                        "中气序列非升序：第 $j 位中气「${principalQi[j].name}」序数 " +
                            "${principalQi[j].ordinal} 不晚于前一位 ${principalQi[j - 1].ordinal}",
                    )
                }
            }

            return assemble(newMoons, principalQi, monthsCount)
        }

        /**
         * 归并装配：闸门通过后，按半开区间 [朔_i, 朔_{i+1}) 把中气归入各月，判闰月并成表。
         * 纯函数：遍历序确定，不依赖哈希表迭代序；边界异常按 [MonthOutcome] 四态分流。
         */
        private fun assemble(
            newMoons: List<Long>,
            principalQi: List<QiEvent>,
            monthsCount: Int,
        ): MonthOutcome {
            val monthQiIndex = arrayOfNulls<Int>(monthsCount)
            val consumed = BooleanArray(principalQi.size)
            val degradedNotes = mutableListOf<String>()
            val adjustedNotes = mutableListOf<String>()

            // 边界重合预检：中气序数与任一朔日重合，按半开区间口径裁定归属，记校正注记。
            principalQi.forEach { qi ->
                if (newMoons.any { it == qi.ordinal }) {
                    adjustedNotes += "中气「${qi.name}」序数 ${qi.ordinal} 与朔日重合，" +
                        "按半开区间 [本月朔, 次月朔) 口径裁定归属"
                }
            }

            for (i in 0 until monthsCount) {
                val start = newMoons[i]
                val end = newMoons[i + 1]
                val hits = principalQi.indices.filter {
                    principalQi[it].ordinal >= start && principalQi[it].ordinal < end
                }
                when {
                    hits.size == 1 -> {
                        monthQiIndex[i] = hits[0]
                        consumed[hits[0]] = true
                    }
                    hits.size > 1 -> {
                        // 一月含两中气：异常情形，取首位归属，其余挂降级注记，不静默丢弃。
                        monthQiIndex[i] = hits[0]
                        hits.forEach { consumed[it] = true }
                        degradedNotes += "第 ${i + 1} 月含 ${hits.size} 个中气，归属歧义，暂取首位「${principalQi[hits[0]].name}」"
                    }
                    // hits 为空：该月无中气，置闰判定在下方统一处理。
                }
            }

            // 未被任何月收纳的中气：落在月表覆盖区间之外，挂降级注记，不臆断归属。
            principalQi.forEachIndexed { j, qi ->
                if (!consumed[j]) {
                    degradedNotes += "中气「${qi.name}」序数 ${qi.ordinal} 未落入任何月区间，归属悬空"
                }
            }

            // 置闰判定：无中气之月为闰月。
            val leapIndices = (0 until monthsCount).filter { monthQiIndex[it] == null }
            // 闸门⑧：一年双闰；传统无中气置闰法一年至多一闰，双闰不合口径，拒绝成表。
            if (leapIndices.size > 1) {
                return MonthOutcome.InsufficientData(
                    "一年双闰：第 ${leapIndices.joinToString("、") { "${it + 1}" }} 月均无中气，" +
                        "传统口径一年至多一闰，不臆定闰月归属",
                )
            }
            // 闸门⑨：首月即闰；闰月序号须承前一月，正月之前无前列月可承，超界拒绝。
            if (leapIndices.size == 1 && leapIndices[0] == 0) {
                return MonthOutcome.InsufficientData(
                    "闰月超界：首月（正月）无中气须置闰，但无前一月可承闰月序号，口径不受理",
                )
            }

            val months = buildMonths(newMoons, principalQi, monthQiIndex, leapIndices, degradedNotes)

            return when {
                degradedNotes.isNotEmpty() -> MonthOutcome.Degraded(
                    months = months,
                    reason = degradedNotes.joinToString("；"),
                )
                adjustedNotes.isNotEmpty() -> MonthOutcome.Adjusted(
                    months = months,
                    reason = adjustedNotes.joinToString("；"),
                )
                else -> MonthOutcome.Built(months = months)
            }
        }

        /**
         * 逐月拼装月表条目；闰月承前一月月名，常月按位置取 [MONTH_NAMES]。
         * 中气名空白的常月：中气字段留 null 并挂降级注记，不臆补。
         */
        private fun buildMonths(
            newMoons: List<Long>,
            principalQi: List<QiEvent>,
            monthQiIndex: Array<Int?>,
            leapIndices: List<Int>,
            degradedNotes: MutableList<String>,
        ): List<LunarMonth> {
            val leapSet = leapIndices.toSet()
            val out = mutableListOf<LunarMonth>()
            var civilMonthNo = 0
            var previousCivilName: String? = null
            for (i in 0 until newMoons.size - 1) {
                val days = (newMoons[i + 1] - newMoons[i]).toInt()
                val qiIdx = monthQiIndex[i]
                val isLeap = leapSet.contains(i)
                // 闰月承前一月：前一月 0 基序位 i-1，其 1 基序列月次为 i。
                val leapOf = if (isLeap) i else null
                // 常月按「常月位次」取名（闰月不占月名位次）；闰月名承前一常月名。
                val name = when {
                    isLeap -> "闰" + (previousCivilName ?: MONTH_NAMES.first())
                    else -> {
                        civilMonthNo += 1
                        val civilName = MONTH_NAMES[civilMonthNo - 1]
                        previousCivilName = civilName
                        civilName
                    }
                }
                var qiName: String? = null
                var qiOrdinal: Long? = null
                if (qiIdx != null) {
                    val qi = principalQi[qiIdx]
                    if (qi.name.isBlank()) {
                        degradedNotes += "第 ${i + 1} 月中气名缺失，中气字段留空不臆补"
                    } else {
                        qiName = qi.name
                    }
                    qiOrdinal = qi.ordinal
                }
                out += LunarMonth(
                    monthOrdinal = i + 1,
                    name = name,
                    isLeap = isLeap,
                    leapOf = leapOf,
                    days = days,
                    isLongMonth = days == LONG_MONTH_DAYS,
                    newMoonOrdinal = newMoons[i],
                    principalQi = qiName,
                    qiOrdinal = qiOrdinal,
                )
            }
            return out
        }
    }
}

/**
 * 农历月表纯函数门面（归功能侧）：规则收口在 [LunarMonthCalendarContract.Contract]，
 * 本对象只做门面转发。写法口径同 W130 / W146 门面：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object LunarMonthCalendarAdvisor : LunarMonthCalendarContract {

    /** 月表推演门面：委托 [LunarMonthCalendarContract.Contract.build]，纯函数无附加状态。 */
    fun build(
        newMoons: List<Long>,
        principalQi: List<LunarMonthCalendarContract.QiEvent>,
    ): LunarMonthCalendarContract.MonthOutcome =
        LunarMonthCalendarContract.Contract.build(newMoons, principalQi)
}
