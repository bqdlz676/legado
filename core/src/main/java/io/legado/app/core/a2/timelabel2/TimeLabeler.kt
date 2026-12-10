package io.legado.app.core.a2.timelabel2

/**
 * 时辰 / 干支 / 年号区间标签纯格式化内核。
 *
 * 职责边界：本层只把已经定型的下标、纪年、年份拼装成展示文案；公元年↔干支、
 * 年号折算公元年归 `chronicle2` 的换算层，本层不复算循环、不内置史料年表。
 * 纯函数、不可变入参出参；不读时钟、不联网、不做 IO。
 */
object TimeLabeler {

    private val BRANCHES = listOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")
    private val STEMS = listOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
    private val DIGITS = listOf("一", "二", "三", "四", "五", "六", "七", "八", "九")

    /**
     * 十二时辰落桶：子时跨 23:00–01:00，交界瞬间归后一时辰。
     *
     * @param hour 24 制小时；越界夹回 0..23 并标 [Mark2.CLAMPED]
     * @param minute 分钟；越界夹回 0..59 并标 [Mark2.CLAMPED]
     */
    fun shichen(hour: Int, minute: Int = 0): ShichenSlot {
        var mark = Mark2.PLAIN
        val safeHour = if (hour in 0..23) hour else {
            mark = Mark2.CLAMPED
            hour.coerceIn(0, 23)
        }
        if (minute !in 0..59) mark = Mark2.CLAMPED

        val index = ((safeHour + 1) / 2) % 12
        val startHour = (2 * index - 1 + 24) % 24
        val endHour = (startHour + 2) % 24
        val rangeText = "%02d:00–%02d:00".format(startHour, endHour)
        return ShichenSlot(
            index = index,
            branch = BRANCHES[index],
            label = BRANCHES[index] + "时",
            rangeText = rangeText,
            mark = mark,
        )
    }

    /**
     * 干支纪年标签：天干下标 0..9、地支下标 0..11；越界夹回末位并标 [Mark2.CLAMPED]。
     */
    fun ganZhi(stemIndex: Int, branchIndex: Int): GanZhiLabel2 {
        var mark = Mark2.PLAIN
        val safeStem = if (stemIndex in 0..9) stemIndex else {
            mark = Mark2.CLAMPED
            if (stemIndex < 0) STEMS.size - 1 else 9
        }
        val safeBranch = if (branchIndex in 0..11) branchIndex else {
            mark = Mark2.CLAMPED
            if (branchIndex < 0) BRANCHES.size - 1 else 11
        }
        val stem = STEMS[safeStem]
        val branch = BRANCHES[safeBranch]
        return GanZhiLabel2(stem = stem, branch = branch, label = stem + branch + "年", mark = mark)
    }

    /**
     * 年号纪年标签：年号内首年称「元年」，其余按中文数字拼「年号+中文数字+年」。
     *
     * @param name 年号名；空白判 [Mark2.INVALID]
     * @param reignYear 年号内纪年，1 起；<1 或超出段落长度判 [Mark2.INVALID]
     * @param startYear 年号起始公元年
     * @param endYear 年号结束公元年；早于起始年判 [Mark2.INVALID]
     */
    fun reignYear(name: String, reignYear: Long, startYear: Long, endYear: Long): ReignLabel {
        if (name.isBlank() || reignYear < 1L || startYear > endYear) {
            return ReignLabel(name = name, reignYearText = "", fullLabel = "", mark = Mark2.INVALID)
        }
        val segmentLength = endYear - startYear + 1L
        if (reignYear > segmentLength) {
            return ReignLabel(name = name, reignYearText = "", fullLabel = "", mark = Mark2.INVALID)
        }
        val yearText = if (reignYear == 1L) "元" else chineseNumeral(reignYear)
        val assumed = reignYear >= 100L
        return ReignLabel(
            name = name,
            reignYearText = yearText,
            fullLabel = name + yearText + "年",
            mark = if (assumed) Mark2.ASSUMED else Mark2.PLAIN,
        )
    }

    /**
     * 公元年份区间标签：两端齐备拼「start–end」；缺一端按开口推定；双缺判非法。
     */
    fun yearSpan(start: Long?, end: Long?): YearSpanLabel {
        if (start == null && end == null) return YearSpanLabel("", Mark2.INVALID)
        if (start == null || end == null) {
            val text = if (start == null) "–$end" else "$start–"
            return YearSpanLabel(text, Mark2.ASSUMED)
        }
        if (start > end) return YearSpanLabel("", Mark2.INVALID)
        return YearSpanLabel("$start–$end", Mark2.PLAIN)
    }

    /** 1..99 中文数字；≥100 回落「第N年」口径由调用方推定展示。 */
    internal fun chineseNumeral(n: Long): String {
        if (n in 2L..10L) return DIGITS[(n - 2).toInt()]
        if (n in 11L..19L) return "十" + DIGITS[(n - 11).toInt()]
        if (n in 20L..99L) {
            val tens = n / 10
            val ones = n % 10
            val tensText = DIGITS[(tens - 1).toInt()] + "十"
            return if (ones == 0L) tensText else tensText + DIGITS[(ones - 1).toInt()]
        }
        return n.toString()
    }
}
