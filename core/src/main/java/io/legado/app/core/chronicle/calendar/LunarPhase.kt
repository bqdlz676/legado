package io.legado.app.core.chronicle.calendar

import io.legado.app.core.data.parse.CalendarTables
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * 月相结论：最近朔望时刻 + 月龄 + 月相名 + 亮度近似。
 *
 * 口径回源：`calendar/new_moons.tsv`（datetime_local / lunation_index / synodic_month_len）；
 * 月龄按「距上一朔天数」近似，月相名 / 亮度由月龄占朔望月比例分段，不做实时天文推算。
 */
data class LunarPhase(
    /** 距给定日期最近的朔时刻（本地，UTC+8）；无朔可依为 null。 */
    val nearestNewMoon: LocalDateTime?,
    /** 月龄：距上一朔的天数（0 = 当日朔日）；无上一朔可依为 null。 */
    val ageDays: Double?,
    /** 月相名（八段近似）；无朔可依为 null。 */
    val phaseName: String?,
    /** 亮度近似 0.0–1.0（朔 0、望 1）；无朔可依为 null。 */
    val brightness: Double?,
    /** 距最近一朔的自然日距（绝对值）；无朔可依为 null。 */
    val daysFromNearest: Int?,
)

/**
 * 月相查询器：绑定一份 [CalendarTables]，朔望时刻全部回源同一张表，不二次推算。
 *
 * 边界：朔望表实测覆盖 1900 … 2100；表外日期最近朔返回 null 字段，不外推朔望月。
 * 月龄为按日近似（时刻到分，日级折零头），精确相位角归天文星历另单。
 */
class LunarPhaseCalendar(private val tables: CalendarTables) {

    /** 八段月相分界：以月龄占朔望月比例为档界；档界集中此处可调。 */
    private val stageBounds = listOf(1, 3, 5, 7, 9, 11, 13).map { it / 16.0 }

    /** 八段月相名，与档界前后分段一一对应。 */
    private val stageNames = listOf(
        "朔月", "蛾眉月", "上弦月", "盈凸月",
        "满月", "亏凸月", "下弦月", "残月",
    )

    /**
     * 查某日龄相：最近朔 + 距今天数 → 月相名与亮度近似；表空 / 无有效朔时各字段为 null。
     * 本函数纯：不读时钟、不抛异常、不联网。
     */
    fun phaseAt(date: LocalDate): LunarPhase {
        val nearest = tables.newMoonNear(date) ?: return LunarPhase(null, null, null, null, null)
        val nearestTime = nearest.dateTime ?: return LunarPhase(null, null, null, null, null)

        // 上一朔用于算月龄；缺失时月龄 / 月相 / 亮度不可归属，不按平均朔望月硬推。
        val before = tables.moonBefore(date)
        val after = tables.moonAfter(date)
        val synodic = before?.synodicMonthLen ?: after?.synodicMonthLen ?: DEFAULT_SYNODIC

        // 上一朔时刻为空属脏行：月龄不可归属，落 null，不抛空指针。
        val ageDays = before?.dateTime?.let {
            ChronoUnit.DAYS.between(it.toLocalDate(), date).toDouble()
        }
        val daysFromNearest = abs(ChronoUnit.DAYS.between(nearestTime.toLocalDate(), date)).toInt()

        val fraction = ageDays?.let { age ->
            // 比例裁到 0–1：临界月龄略超一个朔望月时，分段不越界。
            (age / synodic).coerceIn(0.0, 1.0)
        }
        val phaseName = fraction?.let { phaseNameOf(it) }
        val brightness = fraction?.let { illuminationOf(it) }

        return LunarPhase(
            nearestNewMoon = nearestTime,
            ageDays = ageDays,
            phaseName = phaseName,
            brightness = brightness,
            daysFromNearest = daysFromNearest,
        )
    }

    /** 朔望月序号：最近一朔的 lunation_index；无有效朔返回 null。 */
    fun lunationOf(date: LocalDate): Int? = tables.newMoonNear(date)?.lunationIndex

    /** 月龄比例 → 八段月相名；落档按比例从小到大，档界归属上段。 */
    private fun phaseNameOf(fraction: Double): String {
        val stage = stageBounds.indexOfFirst { fraction < it }
            .let { if (it < 0) stageNames.size - 1 else it }
        return stageNames[stage]
    }

    /** 亮度近似：照明度 = (1 − cos(2π·f)) / 2；朔 f=0 为 0，望 f=0.5 为 1。 */
    private fun illuminationOf(fraction: Double): Double =
        (1.0 - cos(2.0 * PI * fraction)) / 2.0

    companion object {
        /** 朔望月平均长度（日）：表内月长缺失时的兜底均值，只用于月龄比例近似。 */
        private const val DEFAULT_SYNODIC: Double = 29.5306

        /** 装配口径：测试 / 生产注入同一份表，查询口径不分叉。 */
        fun from(tables: CalendarTables): LunarPhaseCalendar = LunarPhaseCalendar(tables)
    }
}
