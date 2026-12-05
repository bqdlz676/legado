package io.legado.app.core.a2.hmsfmt2

import kotlin.math.abs

/**
 * 时分秒核心件：`ss` / `mm:ss` / `hh:mm:ss` / `d:hh:mm:ss` 解析与零填位生成。
 *
 * 口径：冒号段数推定档位（0 段秒、1 段分:秒、2 段时:分:秒、3 段天:时:分:秒）；
 * 首尾空白、显式正号、整段负号按推定接受；分 / 秒段越界夹回 0..59 标 CLAMPED；
 * 空串、非数字段、段数越界判 INVALID；负时长总秒数留负，标 ASSUMED。
 *
 * 纯函数 + 不可变回执：无 IO、无线程、无可变全局。
 */
object HmsCore2 {

    /** 解析时分秒串；段数 0..3，非法串在 [HmsOut2.issue] 留下标留痕。 */
    fun parse(text: String): HmsOut2 {
        if (text.isBlank()) {
            return invalid(text, HmsIssueKind2.EMPTY, -1, "空串或去空白后为空")
        }
        val trimmed = text.trim()
        val assumedWhitespace = trimmed != text

        var body = trimmed
        var negative = false
        var plusSign = false
        when {
            body.startsWith("-") -> { negative = true; body = body.substring(1) }
            body.startsWith("+") -> { plusSign = true; body = body.substring(1) }
        }
        if (body.isEmpty()) {
            return invalid(text, HmsIssueKind2.BAD_SHAPE, -1, "符号后缺时间段")
        }

        val segments = body.split(":")
        if (segments.size > 3) {
            return invalid(text, HmsIssueKind2.BAD_SHAPE, -1, "冒号段数超出 0..3")
        }

        val bodyOffset = trimmed.length - body.length
        segments.forEachIndexed { si, seg ->
            val segStart = segStart(segments, si)
            if (seg.isEmpty()) {
                return invalid(text, HmsIssueKind2.BAD_SHAPE, offsetOf(text, trimmed, bodyOffset + segStart), "空时间段")
            }
            seg.forEachIndexed { ci, c ->
                if (!c.isDigit()) {
                    return invalid(
                        text, HmsIssueKind2.ILLEGAL_CHAR,
                        offsetOf(text, trimmed, bodyOffset + segStart + ci), "段内非数字字符：$c",
                    )
                }
            }
        }

        var clamped = false
        fun subHour(value: Int): Int {
            if (value > HmsRules2.SUB_HOUR_MAX) {
                clamped = true
                return HmsRules2.clampSubHour(value)
            }
            return value
        }

        var day: Int? = null
        var hour: Int? = null
        var min: Int? = null
        var sec: Int? = null

        when (segments.size) {
            0 -> sec = segments[0].toInt()
            1 -> { min = subHour(segments[0].toInt()); sec = subHour(segments[1].toInt()) }
            2 -> {
                hour = segments[0].toInt()
                min = subHour(segments[1].toInt())
                sec = subHour(segments[2].toInt())
            }
            3 -> {
                day = segments[0].toInt()
                hour = segments[1].toInt()
                min = subHour(segments[2].toInt())
                sec = subHour(segments[3].toInt())
            }
        }

        var total = (day ?: 0) * HmsRules2.SECONDS_PER_DAY +
            (hour ?: 0) * HmsRules2.SECONDS_PER_HOUR +
            (min ?: 0) * HmsRules2.SECONDS_PER_MINUTE +
            (sec ?: 0)
        if (negative) total = -total

        val textOut = buildText(day, hour, min, sec, negative)
        val issue = if (clamped) {
            HmsIssue2(HmsIssueKind2.BAD_RANGE, -1, "分 / 秒段越界，已夹回 0..59")
        } else {
            null
        }
        val mark = when {
            clamped -> HmsMark2.CLAMPED
            negative || plusSign || assumedWhitespace -> HmsMark2.ASSUMED
            else -> HmsMark2.PLAIN
        }
        return HmsOut2(
            raw = text, days = day, hours = hour, minutes = min, seconds = sec,
            totalSeconds = total.toLong(), text = textOut, negative = negative,
            mark = mark, issue = issue,
        )
    }

    /** 由总秒数生成零填位规范形；AUTO 按时长量级选档，负总秒数留负号。 */
    fun format(totalSeconds: Long, style: HmsStyle2 = HmsStyle2.AUTO): HmsOut2 {
        val negative = totalSeconds < 0
        val d = HmsRules2.decompose(totalSeconds)
        val resolved = when (style) {
            HmsStyle2.AUTO -> when {
                d.days > 0 -> HmsStyle2.D_HH_MM_SS
                abs(totalSeconds) >= HmsRules2.SECONDS_PER_HOUR -> HmsStyle2.HH_MM_SS
                abs(totalSeconds) >= HmsRules2.SECONDS_PER_MINUTE -> HmsStyle2.MM_SS
                else -> HmsStyle2.SS
            }
            else -> style
        }
        val textOut = when (resolved) {
            HmsStyle2.SS -> HmsRules2.pad2(d.seconds)
            HmsStyle2.MM_SS -> "${HmsRules2.pad2(d.minutes)}:${HmsRules2.pad2(d.seconds)}"
            HmsStyle2.HH_MM_SS -> "${HmsRules2.pad2(d.hours)}:${HmsRules2.pad2(d.minutes)}:${HmsRules2.pad2(d.seconds)}"
            HmsStyle2.D_HH_MM_SS -> "${d.days}:${HmsRules2.pad2(d.hours)}:${HmsRules2.pad2(d.minutes)}:${HmsRules2.pad2(d.seconds)}"
        }
        val signedText = if (negative) "-$textOut" else textOut
        return HmsOut2(
            raw = totalSeconds.toString(),
            days = d.days, hours = d.hours, minutes = d.minutes, seconds = d.seconds,
            totalSeconds = totalSeconds, text = signedText, negative = negative,
            mark = if (negative) HmsMark2.ASSUMED else HmsMark2.PLAIN, issue = null,
        )
    }

    /** 规范形判定：通过态（PLAIN / ASSUMED / CLAMPED）返 true，INVALID 返 false。 */
    fun isValid(text: String): Boolean = parse(text).mark != HmsMark2.INVALID

    /** 按段位拼零填位规范形；天数段不填位，时 / 分 / 秒段两位填位。 */
    private fun buildText(day: Int?, hour: Int?, min: Int?, sec: Int?, negative: Boolean): String {
        val body = when {
            day != null -> "$day:${HmsRules2.pad2(hour!!)}:${HmsRules2.pad2(min!!)}:${HmsRules2.pad2(sec!!)}"
            hour != null -> "${HmsRules2.pad2(hour)}:${HmsRules2.pad2(min!!)}:${HmsRules2.pad2(sec!!)}"
            min != null -> "${HmsRules2.pad2(min)}:${HmsRules2.pad2(sec!!)}"
            else -> HmsRules2.pad2(sec!!)
        }
        return if (negative) "-$body" else body
    }

    /** 段起始下标：前序段长度 + 冒号数累计。 */
    private fun segStart(segments: List<String>, index: Int): Int {
        var start = 0
        for (i in 0 until index) start += segments[i].length + 1
        return start
    }

    /** 原文下标回查：trimmed 内 0 基位置映射回原文 0 基下标。 */
    private fun offsetOf(raw: String, trimmed: String, trimmedIndex: Int): Int {
        val start = raw.indexOf(trimmed)
        return if (start < 0) -1 else start + trimmedIndex
    }

    private fun invalid(raw: String, kind: HmsIssueKind2, at: Int, detail: String): HmsOut2 =
        HmsOut2(
            raw = raw, days = null, hours = null, minutes = null, seconds = null,
            totalSeconds = null, text = null, negative = false,
            mark = HmsMark2.INVALID, issue = HmsIssue2(kind, at, detail),
        )
}
