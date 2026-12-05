package io.legado.app.core.a2.tz2

import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId

/**
 * 时区偏移内核：固定偏移解析与校验、ZoneId 偏移查询、夏令时跨越判定、本地 ↔ UTC 换算。
 *
 * 纯函数、不可变入参出参；不读系统时钟、不联网、不做 IO、不持线程、无可变全局。
 * 偏移口径：相对 UTC 的秒数，东正西负；合法带 ±18:00（与 [java.time.ZoneOffset] 同界）。
 * 本层只做偏移与换算，不做日历排版、不渲染钟面。
 */
object TzKernel2 {

    /** 合法偏移上界：±18:00，秒数。 */
    const val MAX_OFFSET_SECONDS: Int = 18 * 3600

    private val COLON_REGEX = Regex("^([+-])(\\d{1,2}):(\\d{2})$")
    private val COMPACT_REGEX = Regex("^([+-])(\\d{2})(\\d{2})$")

    /**
     * 偏移秒数合法性校验：落在 ±18:00 内为 [TzMark2.PLAIN]，越界为 [TzMark2.INVALID]。
     */
    fun validateOffset(seconds: Int): TzMark2 =
        if (seconds in -MAX_OFFSET_SECONDS..MAX_OFFSET_SECONDS) TzMark2.PLAIN else TzMark2.INVALID

    /**
     * 偏移秒数收口：越界夹回 ±18:00 端点并标 [TzMark2.CLAMPED]；合法原样返回。
     */
    fun normalizeOffset(seconds: Int): FixedOffset2 {
        if (validateOffset(seconds) == TzMark2.PLAIN) {
            return FixedOffset2(seconds, formatLabel(seconds), TzMark2.PLAIN)
        }
        val clamped = seconds.coerceIn(-MAX_OFFSET_SECONDS, MAX_OFFSET_SECONDS)
        return FixedOffset2(clamped, formatLabel(clamped), TzMark2.CLAMPED)
    }

    /**
     * 解析固定偏移文本。
     *
     * 接受口径：`Z`、`UTC`、`UTC±HH:mm`、`±HH:mm`、`±HHmm`；空白输入按 UTC 零偏移兜底，
     * 标 [TzMark2.ASSUMED]。小时越界（>18）、分钟越界（>59）、18 点带分、格式不可解析均标
     * [TzMark2.INVALID]，秒数回 0，标签回写原始文本。
     */
    fun parseFixed(text: String?): FixedOffset2 {
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) {
            return FixedOffset2(0, "UTC+00:00", TzMark2.ASSUMED)
        }
        if (raw.equals("Z", ignoreCase = true) || raw.equals("UTC", ignoreCase = true)) {
            return FixedOffset2(0, "Z", TzMark2.PLAIN)
        }
        val body = if (raw.startsWith("UTC", ignoreCase = true)) raw.substring(3).trim() else raw
        val match = COLON_REGEX.matchEntire(body) ?: COMPACT_REGEX.matchEntire(body)
            ?: return FixedOffset2(0, raw, TzMark2.INVALID)
        val sign = match.groupValues[1]
        val hours = match.groupValues[2].toIntOrNull() ?: return FixedOffset2(0, raw, TzMark2.INVALID)
        val minutes = match.groupValues[3].toIntOrNull() ?: return FixedOffset2(0, raw, TzMark2.INVALID)
        if (hours > 18 || minutes > 59 || (hours == 18 && minutes != 0)) {
            return FixedOffset2(0, raw, TzMark2.INVALID)
        }
        val magnitude = hours * 3600 + minutes * 60
        val total = if (sign == "-") -magnitude else magnitude
        return FixedOffset2(total, formatLabel(total), TzMark2.PLAIN)
    }

    /**
     * 查询时区在某一纪元秒（UTC 口径）的偏移；未知时区标识标 [TzMark2.INVALID]，偏移回 0。
     * 夏令时标志由时区规则在该时刻直接判定。
     */
    fun zoneOffset(zoneId: String, epochSecond: Long): ZoneStamp2 =
        try {
            val zid = ZoneId.of(zoneId)
            val instant = Instant.ofEpochSecond(epochSecond)
            val rules = zid.rules
            val offset = rules.getOffset(instant)
            ZoneStamp2(
                zoneId = zoneId,
                offsetSeconds = offset.totalSeconds,
                dst = rules.isDaylightSavings(instant),
                mark = TzMark2.PLAIN,
            )
        } catch (_: IllegalArgumentException) {
            ZoneStamp2(zoneId, 0, false, TzMark2.INVALID)
        } catch (_: DateTimeException) {
            ZoneStamp2(zoneId, 0, false, TzMark2.INVALID)
        } catch (_: ArithmeticException) {
            ZoneStamp2(zoneId, 0, false, TzMark2.INVALID)
        }

    /**
     * UTC → 本地墙钟：wall = utc + offset。偏移非法时回执偏移回 0、换算按 0 偏移收口。
     */
    fun utcToLocal(utcEpoch: Long, offsetSeconds: Int): ClockPair2 {
        if (validateOffset(offsetSeconds) != TzMark2.PLAIN) {
            return ClockPair2(utcEpoch, utcEpoch, 0, TzMark2.INVALID)
        }
        return ClockPair2(
            wallEpochSecond = utcEpoch + offsetSeconds,
            utcEpochSecond = utcEpoch,
            offsetSeconds = offsetSeconds,
            mark = TzMark2.PLAIN,
        )
    }

    /**
     * 本地墙钟 → UTC：utc = local - offset。偏移非法时回执偏移回 0、换算按 0 偏移收口。
     */
    fun localToUtc(localEpoch: Long, offsetSeconds: Int): ClockPair2 {
        if (validateOffset(offsetSeconds) != TzMark2.PLAIN) {
            return ClockPair2(localEpoch, localEpoch, 0, TzMark2.INVALID)
        }
        return ClockPair2(
            wallEpochSecond = localEpoch,
            utcEpochSecond = localEpoch - offsetSeconds,
            offsetSeconds = offsetSeconds,
            mark = TzMark2.PLAIN,
        )
    }

    /**
     * 描述区间两端的偏移与夏令时跨越。
     *
     * - 起点晚于终点：标 [TzMark2.INVALID]。
     * - 未知时区：标 [TzMark2.INVALID]。
     * - 两端偏移不同：判定跨越规则转换点，标 [TzMark2.ASSUMED]（区间内部转换时刻本层不展开）。
     */
    fun describeSpan(zoneId: String, startEpoch: Long, endEpoch: Long): ZoneSpan2 {
        if (startEpoch > endEpoch) {
            return ZoneSpan2(zoneId, startEpoch, endEpoch, 0, 0, false, TzMark2.INVALID)
        }
        val start = zoneOffset(zoneId, startEpoch)
        val end = zoneOffset(zoneId, endEpoch)
        if (start.mark == TzMark2.INVALID || end.mark == TzMark2.INVALID) {
            return ZoneSpan2(zoneId, startEpoch, endEpoch, 0, 0, false, TzMark2.INVALID)
        }
        val crossed = start.offsetSeconds != end.offsetSeconds
        return ZoneSpan2(
            zoneId = zoneId,
            startEpoch = startEpoch,
            endEpoch = endEpoch,
            startOffset = start.offsetSeconds,
            endOffset = end.offsetSeconds,
            crossedDst = crossed,
            mark = if (crossed) TzMark2.ASSUMED else TzMark2.PLAIN,
        )
    }

    /** 偏移秒数归一化标签：`±HH:mm`；零偏移记 `+00:00`。 */
    internal fun formatLabel(seconds: Int): String {
        val sign = if (seconds < 0) "-" else "+"
        val abs = Math.abs(seconds)
        val hours = abs / 3600
        val minutes = (abs % 3600) / 60
        return sign + hours.toString().padStart(2, '0') + ":" + minutes.toString().padStart(2, '0')
    }
}
