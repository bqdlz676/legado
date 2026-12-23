package io.legado.app.ui.book.read.ink

import io.legado.app.core.chronicle.GanzhiCosmoAdvisor
import io.legado.app.core.chronicle.GanzhiCosmoContract
import io.legado.app.core.chronicle.JieqiSolver
import io.legado.app.core.chronicle.JieqiSolverContract
import io.legado.app.core.chronicle.SexagenaryCycleAdvisor
import io.legado.app.core.chronicle.SexagenaryCycleContract
import io.legado.app.core.chronicle.anno2.YearGanzhi
import io.legado.app.core.chronicle.ganzhi.Ganzhi
import io.legado.app.core.chronicle.ganzhi.GanzhiConverter
import io.legado.app.core.chronicle.ganzhi.GanzhiParse
import io.legado.app.core.sky.PlanetEphemeris
import io.legado.app.core.sky.TwentyEightMansionsAdvisor
import io.legado.app.core.sky.TwentyEightMansionsContract
import io.legado.app.help.chrono.Chronology
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * 纪年体系桥接：把 core/chronicle 干支 / 节气内核与 core/sky 宿位内核的真实结论拍平成
 * 纪年页可渲染的槽位模型。纯 JVM：不读系统时钟、不联网、不抛穿透到页面；便于脱离 Compose 单测。
 *
 * 口径边界（每条结论回源内核件，不在本层另立干支表 / 节气表 / 宿表）：
 * - 干支年：公元年走 [SexagenaryCycleAdvisor.resolveYear]；公元前先按天文纪年归一年
 *   （历史 N 年 → 天文 -(N-1)，即 year + 1，与 `chronicle/anno2/Span.kt` 天文纪年口径一致），
 *   再交 [YearGanzhi] 六十甲子算术正推；公元 0 年不存在，落缺失槽位。
 * - 节气段：[JieqiSolver.solve] 定气求解，带回当前节气名、本段交节日与下一交节日；
 *   交节日 00:00 归入新节段（左闭区间），时刻到分，不做天文级钟点拆分。
 * - 星宿：chronicle 未提供「二十八宿值日轮值」推步件；本槽位走 sky 内核日躔黄经落宿
 *   （太阳所在宿 + 四象组），非传统值日轮宿；越出低精度根数年限（1800–2200）带降级注记。
 * - 任一槽位内核拒绝 / 数据不足：落缺失原因串，不造占位干支、不猜宿名、不留空白态。
 */

/** 干支年槽位：两字干支 + 生肖 + 年代口径标注；不可归属时 [ganzhi] 为空串、[reason] 留痕。 */
internal data class ChronicleGanzhiSlot(
    val ganzhi: String,
    val zodiac: String?,
    val eraText: String,
    val reason: String?,
)

/** 节气段槽位：当前节气名 + 本段区间（交节日 → 下一交节日）+ 段内进度；不可归属 [reason] 留痕。 */
internal data class ChronicleTermSlot(
    val termName: String,
    val rangeText: String,
    val progress01: Double?,
    val dayLabel: String?,
    val reason: String?,
)

/** 当值宿槽位：宿名 + 四象组 + 降级 / 口径注记；未解得 [reason] 留痕。 */
internal data class ChronicleMansionSlot(
    val name: String?,
    val group: String?,
    val note: String?,
    val reason: String?,
)

/**
 * 月建 / 置闰槽位：地支名（或「待补」占位）+ 口径注记；内核拒绝 / 序列未接时 [reason] 留痕。
 * [label] 为槽位名（月建 / 闰月），供面板行复用同一排版口径。
 */
internal data class ChronicleSlot(
    val label: String,
    val text: String,
    val note: String?,
    val reason: String?,
)

/** 一个纪年节点的纪年体系画像；[missingSlots] 汇总未落槽位的中文原因，供兜底行消费。 */
internal data class ChronicleYearProfile(
    val year: Int,
    val ganzhi: ChronicleGanzhiSlot,
    val term: ChronicleTermSlot,
    val mansion: ChronicleMansionSlot,
    val monthJian: ChronicleSlot,
    val leap: ChronicleSlot,
) {
    val missingSlots: List<String> = listOfNotNull(
        ganzhi.reason?.let { "干支年：$it" },
        term.reason?.let { "节气：$it" },
        mansion.reason?.let { "星宿：$it" },
        monthJian.reason?.let { "月建：$it" },
        leap.reason?.let { "闰月：$it" },
    )
}

/** 桥接装配纯逻辑：纪年节点公元年 → 三槽位画像；反查干支 → 最近公元年。 */
internal object InkChronicleBridge {

    /** 本地时区偏移（分钟）：东八 = 480，与节气日标签既有口径一致。 */
    private const val ZONE_OFFSET_MINUTES: Int = 480

    /** 节点年锚点日：年中 6 月 21 日，节气段明确、避开年初年末跨年交界。 */
    private const val ANCHOR_MONTH: Int = 6
    private const val ANCHOR_DAY: Int = 21

    private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /**
     * 由纪年节点公元年装配画像。[year] 为 null（锚点未定年）回退纪年基准年
     * [Chronology.PRESENT_BASE]，保证箭头与槽位永远有可渲染的年份，不出空状态。
     */
    fun build(year: Int?): ChronicleYearProfile {
        val baseYear = year ?: Chronology.PRESENT_BASE
        val millis = anchorDateOf(baseYear)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        return ChronicleYearProfile(
            year = baseYear,
            ganzhi = resolveGanzhi(baseYear),
            term = resolveTerm(millis),
            mansion = resolveMansion(millis, baseYear),
            monthJian = resolveMonthJian(),
            leap = resolveLeap(),
        )
    }

    /** 锚点日构造：公元 0 年与越界年份由干支槽位闸门拒绝，日期构造本身不抛异常。 */
    private fun anchorDateOf(year: Int): LocalDate = LocalDate.of(year, ANCHOR_MONTH, ANCHOR_DAY)

    private fun resolveGanzhi(year: Int): ChronicleGanzhiSlot {
        if (year == 0) {
            return ChronicleGanzhiSlot(
                ganzhi = "",
                zodiac = null,
                eraText = eraTextOf(year),
                reason = "公元纪年无 0 年，干支年不可归属",
            )
        }
        // 公元前：历史纪年 N → 天文 -(N-1)；与 anno2/Span 天文纪年口径同一套算法。
        val astroYear = if (year < 0) year + 1 else year
        return if (year > 0) {
            when (val result = SexagenaryCycleAdvisor.resolveYear(year)) {
                is SexagenaryCycleContract.CycleResult.Resolved ->
                    ChronicleGanzhiSlot(result.ganzhi, result.zodiac, eraTextOf(year), null)
                is SexagenaryCycleContract.CycleResult.Ambiguous ->
                    ChronicleGanzhiSlot("", null, eraTextOf(year), "干支年多候选歧义：${result.reason}")
                is SexagenaryCycleContract.CycleResult.OutOfRange ->
                    ChronicleGanzhiSlot("", null, eraTextOf(year), result.reason)
                is SexagenaryCycleContract.CycleResult.InsufficientData ->
                    ChronicleGanzhiSlot("", null, eraTextOf(year), result.reason)
            }
        } else {
            val ganzhi = YearGanzhi.of(astroYear)
                ?: return ChronicleGanzhiSlot(
                    "",
                    null,
                    eraTextOf(year),
                    "公元前 $(-year) 年干支算术越界，不可归属",
                )
            val zodiac = SexagenaryCycleContract.Contract.ZODIACS[ganzhi.index % 12]
            ChronicleGanzhiSlot(ganzhi.label, zodiac, eraTextOf(year), null)
        }
    }

    private fun eraTextOf(year: Int): String = when {
        year > 0 -> "公元$year 年"
        year < 0 -> "公元前${-year} 年"
        else -> "公元 0 年（不存在）"
    }

    private fun resolveTerm(millis: Long): ChronicleTermSlot {
        return when (val outcome = JieqiSolver.solve(
            utcMillis = millis,
            zoneOffsetMinutes = ZONE_OFFSET_MINUTES,
            followLocalDay = true,
            snap = JieqiSolverContract.SnapRequest(enabled = false, radiusDeg = 0.0),
        )) {
            is JieqiSolverContract.JieqiOutcome.Resolved -> {
                val snapshot = outcome.snapshot
                val range = "${formatDate(snapshot.startUtcMillis)} → ${formatDate(snapshot.nextUtcMillis)}"
                ChronicleTermSlot(
                    termName = snapshot.termName,
                    rangeText = range,
                    progress01 = snapshot.progress01,
                    dayLabel = snapshot.dayLabel,
                    reason = null,
                )
            }
            is JieqiSolverContract.JieqiOutcome.InsufficientData ->
                ChronicleTermSlot("节气待定", "", null, null, outcome.reason)
        }
    }

    private fun resolveMansion(millis: Long, year: Int): ChronicleMansionSlot {
        val outcome = runCatching {
            PlanetEphemeris.solve(listOf(PlanetEphemeris.BodyId.SUN), millis)
        }.getOrElse {
            return ChronicleMansionSlot(null, null, null, "太阳宿位解算异常：${it.message ?: "未知错误"}")
        }
        val solved = outcome as? PlanetEphemeris.EphemerisResult.Solved
            ?: return ChronicleMansionSlot(
                null,
                null,
                null,
                "太阳宿位未解得（${outcome::class.simpleName}）",
            )
        val position = solved.positions.firstOrNull()
            ?: return ChronicleMansionSlot(null, null, null, "太阳位置序列为空，宿位不可归属")

        val note = buildList {
            if (position.degraded) {
                add("年份 $year 超出低精度根数年限 1800–2200，宿位仅定性参考")
            }
            addAll(solved.notes)
        }.joinToString("；")

        val mansion = TwentyEightMansionsAdvisor.resolve(position.eclipticLongitudeDeg)
        return when (mansion) {
            is TwentyEightMansionsContract.MansionResult.Resolved ->
                ChronicleMansionSlot(mansion.name, mansion.group, note.ifBlank { null }, null)
            else ->
                ChronicleMansionSlot(null, null, note.ifBlank { null }, "黄经落宿未命中有效宿段")
        }
    }

    /**
     * 月建：交 [GanzhiCosmoAdvisor.monthJian] 按锚点月（6 月）节后建支。
     * 锚点 6/21 已过芒种节令交接，故 [pastJieqi] 取 true；置闰序列未接出，[leapMonth] 恒 false，
     * 不臆标闰月。内核拒绝（月份越界等）落「月建待定」并回带原因。
     */
    private fun resolveMonthJian(): ChronicleSlot = when (
        val r = GanzhiCosmoAdvisor.monthJian(
            month = ANCHOR_MONTH,
            pastJieqi = true,
            leapMonth = false,
        )
    ) {
        is GanzhiCosmoContract.MonthJianResult.Resolved -> ChronicleSlot(
            label = "月建",
            text = r.branch,
            note = r.note.ifBlank { "锚点 ${ANCHOR_MONTH} 月已交节，按节后建支" },
            reason = null,
        )
        is GanzhiCosmoContract.MonthJianResult.Rejected -> ChronicleSlot(
            label = "月建",
            text = "月建待定",
            note = null,
            reason = r.reason,
        )
    }

    /**
     * 置闰 / 闰月注记：当前接线层未取出当年朔望序列与十二中气年表（[LunarMonthCalendarContract]
     * 需调用方注入朔日序数与中气事件；表查询侧只提供就近朔日，不提供年内月表），无年级置闰判据。
     * 本槽位如实标「闰月待补」，不臆置闰、不猜闰几月；待年表序列接入后回填「本年闰 X 月」。
     */
    private fun resolveLeap(): ChronicleSlot = ChronicleSlot(
        label = "闰月",
        text = "闰月待补",
        note = null,
        reason = "置闰需当年朔望序列与十二中气年表；序列未接出，本层不臆置闰，待接入回填「本年闰X月」",
    )

    private fun formatDate(millis: Long): String =
        Instant.ofEpochMilli(millis)
            .atZone(ZoneOffset.ofHours(8))
            .toLocalDate()
            .format(DAY_FORMAT)

    /**
     * 反查：干支串 + 参考年 → 距参考年最近的同干支公元年；干支非法 / 参考年越界返 null。
     * 依据 [GanzhiConverter.toYear] 六十甲子就近折半周期，不按周期硬凑参考年之前的旧轮。
     */
    fun reverseYear(ganzhiLabel: String, nearYear: Int): Int? {
        val ganzhi: Ganzhi = GanzhiParse.parse(ganzhiLabel) ?: return null
        return GanzhiConverter().toYear(ganzhi, nearYear)
    }
}
