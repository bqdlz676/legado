package io.legado.app.core.sky

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.floor

/**
 * FU-237 月令纯函数内核（纯 JVM，零平台依赖；不读系统时钟，年份一律由入参注入）。
 *
 * 〔口径冻结〕
 * - 月令按**节气段**划分，而非公历月：每一段由一个「节」（立春 / 惊蛰 / 清明 / 立夏 / 芒种 /
 *   小暑 / 立秋 / 白露 / 寒露 / 立冬 / 大雪 / 小寒）开启；其后续「中气」仍属同一月令段。
 * - 交节日当天归新节：边界含端点——日期等于某交节日 00:00 即归入该节开启的段（KDoc 写明，
 *   测试用端点用例卡住）。近似时刻落在当日内，不做天文级时刻拆分。
 * - 十二消息卦按节气段映射（复→临→泰→大壮→夬→乾→姤→遁→否→观→剥→坤）：
 *   子月复、丑月临、寅月泰、卯月大壮、辰月夬、巳月乾、午月姤、未月遁、申月否、酉月观、
 *   戌月剥、亥月坤。
 * - 节气时刻用低精度太阳黄经近似（平太阳黄经 + 百年节气常数表，寿星公式口径），
 *   **误差 ≤1 天**；误差口径必须写进 [YueLingOf.accuracyNote]，调用方不得据此做精确历算。
 * - 跨年：12 月下旬大雪之后已属子月段；1 月上旬小寒之前仍属上一年子月段，段归属跨公历年。
 * - 非法月日（月份越界、日超当月长度、闰年 2/29 之外的 2/29 等）返回 `null`，禁静默纠正。
 *
 * 本件纯函数、确定性：同入参两次调用结果一致；不持有可变全局状态，不做 I/O，不碰随机。
 */
object YueLing {

    /** 一日毫秒数（固定 24h；本件日期比较一律走 UTC 日界，不涉夏令时）。 */
    private const val DAY_MS: Long = 24L * 60L * 60L * 1000L

    /** 精度说明（固化常量，随结果带出，禁止在结果里省略误差声明）。 */
    const val ACCURACY_NOTE: String =
        "低精度太阳黄经近似（平太阳黄经 + 节气百年常数表），交节时刻误差 ≤1 天；" +
            "交节日归属以近似日界为准，不含天文精确时刻。"

    /** 二十四节气在公历年内的时序条目（小寒 → 冬至）。 */
    private data class TermMeta(
        val name: String,
        val month: Int,
        /** 百年公式常数 C（21 世纪口径；其他世纪误差放大，仍以 ACCURACY_NOTE 为准）。 */
        val c: Double,
        /** 是否为开启月令段的「节」；中气不切段。 */
        val isOpening: Boolean,
    )

    /** 月令段条目（仅 12 个「节」）。 */
    private data class SegmentMeta(
        val openingName: String,
        val month: Int,
        val branch: String,
        val monthOrder: Int,
        val hexagram: String,
    )

    /** 二十四节气时序表（公历年内由小寒排到冬至），常数 C 为 21 世纪节气近似公式系数。 */
    private val TERMS: List<TermMeta> = listOf(
        TermMeta("小寒", 1, 5.4055, true),
        TermMeta("大寒", 1, 20.12, false),
        TermMeta("立春", 2, 3.93, true),
        TermMeta("雨水", 2, 18.73, false),
        TermMeta("惊蛰", 3, 5.63, true),
        TermMeta("春分", 3, 20.646, false),
        TermMeta("清明", 4, 4.81, true),
        TermMeta("谷雨", 4, 20.1, false),
        TermMeta("立夏", 5, 5.52, true),
        TermMeta("小满", 5, 21.04, false),
        TermMeta("芒种", 6, 5.678, true),
        TermMeta("夏至", 6, 21.37, false),
        TermMeta("小暑", 7, 7.108, true),
        TermMeta("大暑", 7, 22.83, false),
        TermMeta("立秋", 8, 7.5, true),
        TermMeta("处暑", 8, 23.13, false),
        TermMeta("白露", 9, 7.646, true),
        TermMeta("秋分", 9, 23.042, false),
        TermMeta("寒露", 10, 8.318, true),
        TermMeta("霜降", 10, 23.438, false),
        TermMeta("立冬", 11, 7.438, true),
        TermMeta("小雪", 11, 22.36, false),
        TermMeta("大雪", 12, 7.18, true),
        TermMeta("冬至", 12, 21.94, false),
    )

    /**
     * 十二月令段（按立春起排 monthOrder 1..12）。
     * 卦序：泰寅、大壮卯、夬辰、乾巳、姤午、遁未、否申、观酉、剥戌、坤亥、复子、临丑。
     */
    private val SEGMENTS: List<SegmentMeta> = listOf(
        SegmentMeta("立春", 2, "寅", 1, "泰"),
        SegmentMeta("惊蛰", 3, "卯", 2, "大壮"),
        SegmentMeta("清明", 4, "辰", 3, "夬"),
        SegmentMeta("立夏", 5, "巳", 4, "乾"),
        SegmentMeta("芒种", 6, "午", 5, "姤"),
        SegmentMeta("小暑", 7, "未", 6, "遁"),
        SegmentMeta("立秋", 8, "申", 7, "否"),
        SegmentMeta("白露", 9, "酉", 8, "观"),
        SegmentMeta("寒露", 10, "戌", 9, "剥"),
        SegmentMeta("立冬", 11, "亥", 10, "坤"),
        SegmentMeta("大雪", 12, "子", 11, "复"),
        SegmentMeta("小寒", 1, "丑", 12, "临"),
    )

    /** 单条节气估算结果：日期毫秒戳（UTC 日界）+ 名称。 */
    private data class TermStamp(val name: String, val ms: Long)

    /**
     * 计算 [year] 年二十四节气的近似时刻（毫秒时间戳，UTC 零点口径）。
     * @return 24 条 `节气名 → epoch 毫秒`，公历年内时序单调递增；近似精度见 [ACCURACY_NOTE]。
     */
    fun solarTerms(year: Int): List<Pair<String, Long>> =
        TERMS.map { meta -> termStamp(year, meta) }.map { it.name to it.ms }

    /**
     * 给定公历年月日，返回当日所属月令段；非法月日返回 `null`（禁静默纠正）。
     *
     * @param year 公历年（入参注入，内核不读系统时钟）。
     * @param month 公历月 1..12。
     * @param day 公历日；2/29 仅闰年合法。
     * @return 月令段结果；月日非法时 `null`。
     */
    fun of(year: Int, month: Int, day: Int): YueLingOf? {
        if (!isValidDate(year, month, day)) return null
        val dateMs = LocalDate.of(year, month, day)
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        // 取前一年、本年、后一年的「节」锚点，吸收跨年段（1 月上旬仍属上年子月）。
        val anchors = listOf(year - 1, year, year + 1)
            .flatMap { y -> openingStamps(y) }
            .sortedBy { it.ms }

        // 归属按日界比较（不含交节当日的近似钟点）：交节日当天归新节，与 KDoc 端点口径一致。
        val dateDay = dateMs / DAY_MS
        val current = anchors.lastOrNull { it.ms / DAY_MS <= dateDay } ?: return null
        val next = anchors.firstOrNull { it.ms / DAY_MS > dateDay }
        val daysToNext = if (next != null) {
            floor((next.ms - dateMs).toDouble() / DAY_MS.toDouble()).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val segment = SEGMENTS.first { it.openingName == current.name }
        return YueLingOf(
            monthOrder = segment.monthOrder,
            name = "${segment.branch}月",
            solarTerm = segment.openingName,
            nextTermInDays = daysToNext,
            hexagram = segment.hexagram,
            accuracyNote = ACCURACY_NOTE,
        )
    }

    /** 估算某条节气在 [year] 年内的近似时刻戳。 */
    private fun termStamp(year: Int, meta: TermMeta): TermStamp {
        val y = year % 100
        val raw = y * 0.2422 + meta.c - floor((y - 1) / 4.0)
        val maxDay = monthLength(meta.month, isLeap(year))
        val dayOfMonth = floor(raw).toInt().coerceIn(1, maxDay)
        val hour = ((raw - floor(raw)) * 24.0).coerceIn(0.0, 23.99)
        val dateTime = LocalDateTime.of(
            year, meta.month, dayOfMonth,
            hour.toInt(), ((hour % 1.0) * 60).toInt(),
        )
        return TermStamp(meta.name, dateTime.toInstant(ZoneOffset.UTC).toEpochMilli())
    }

    /** 某年全部「节」的近似锚点（时序表顺序）。 */
    private fun openingStamps(year: Int): List<TermStamp> =
        TERMS.filter { it.isOpening }.map { termStamp(year, it) }

    /** 月日合法性校验：月份 1..12；日落在当月长度内；闰年判定按公历规则。 */
    private fun isValidDate(year: Int, month: Int, day: Int): Boolean {
        if (month !in 1..12) return false
        if (day < 1) return false
        return day <= monthLength(month, isLeap(year))
    }

    /** 当月长度；month 已在 1..12。 */
    private fun monthLength(month: Int, leap: Boolean): Int = when (month) {
        2 -> if (leap) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }

    /** 公历闰年：四年一闰，百年不闰，四百年再闰。 */
    private fun isLeap(year: Int): Boolean =
        year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
}

/**
 * 月令段结果（不可变纯数据）。
 * @param monthOrder 月令序 1..12，立春段为 1（寅月），小寒段为 12（丑月）。
 * @param name 地支月名，如「寅月」。
 * @param solarTerm 开启本段的节气名（节）。
 * @param nextTermInDays 距下一节交节日的整天数（向下取整；当天为 0）。
 * @param hexagram 本段对应的十二消息卦。
 * @param accuracyNote 近似算法与误差口径声明（见 [YueLing.ACCURACY_NOTE]）。
 */
data class YueLingOf(
    val monthOrder: Int,
    val name: String,
    val solarTerm: String,
    val nextTermInDays: Int,
    val hexagram: String,
    val accuracyNote: String,
)
