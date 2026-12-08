package io.legado.app.ui.map.globe.astro.cosmo

import io.legado.app.help.chrono.Chronology
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * N-020 国学宇宙观层 · 月建 / 时干支纯函数（纯 JVM 内核）。
 *
 * 出处：切片-27 T7（466–471 行）、冲突 6（147–152 行，时区与换日边界）、§4.6.5（月建 / 时干支签名）。
 * 复用口径：年干支 / 日干支调既有 [Chronology.yearGanzhi] / [Chronology.dayGanzhi]，公式全仓只此一处，
 * 本层不重写（§2.1.7）；月建、时干支为契约单新增纯函数（冲突 6 第 4 条未验证项，不假装已有）。
 * 历法口径：干支 / 月建 / 换日一律按本地日历（默认北京时间 UTC+8）；`utcMillis` 只作物理时钟输入，
 * 不直接推干支。日干支以子时 23:00（本地）换日；月干支以节气（立春换寅月）为界；
 * 年干支以立春为界（仅历法牌展示，不做命理语义）。
 * 未验证：公元前纪年干支换算一期不支持，入参回退隐藏年干支行（T7 第 4 条）。
 */
object GanzhiCosmo {

    /** 天干（与 `Chronology.GAN` 同序；其成员为 private，本层按月建 / 时干推算自留副本）。 */
    private const val GAN = "甲乙丙丁戊己庚辛壬癸"

    /** 地支（与 `Chronology.ZHI` 同序；子为 0，寅为 2）。 */
    private const val ZHI = "子丑寅卯辰巳午未申酉戌亥"

    /** 五鼠遁：日干 → 子时起干（甲己还加甲 / 乙庚丙作初 / 丙辛从戊起 / 丁壬庚子居 / 戊癸壬子）。 */
    private val ZI_STEM_BY_DAY_STEM: IntArray = intArrayOf(0, 2, 4, 6, 8, 0, 2, 4, 6, 8)

    /** 五虎遁：年干 → 正月（寅月）起干（甲己之年丙作首 / 乙庚之年戊为头 / 丙辛寻庚起 / 丁壬壬位流 / 戊癸甲寅）。 */
    private val YIN_STEM_BY_YEAR_STEM: IntArray = intArrayOf(2, 4, 6, 8, 0, 2, 4, 6, 8, 0)

    /**
     * 年干支（立春为界；§4.6.2.6 `yearGanzhi`）。
     * 正月立春之前仍属上一年干支；立春交节按低精度 2 月 4 日近似，容差 ±1 天（冲突 5 / 冲突 6）。
     * 公元前纪年一期不支持，返回空串，由历法牌隐藏年干支行（T7 第 4 条）。
     */
    fun yearGanzhi(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): String {
        val local = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.ofHours(zoneOffsetHours)).toLocalDate()
        val astroYear = local.year
        if (astroYear <= 0) return ""
        val beforeLichun = local.monthValue < 2 || (local.monthValue == 2 && local.dayOfMonth < 4)
        val calendarYear = if (beforeLichun) astroYear - 1 else astroYear
        return Chronology.yearGanzhi(calendarYear)
    }

    /**
     * 日干支（23:00 本地换日；§4.6.2.6 `dayGanzhi`）。
     * 23:00 之后入次日子时，日干支随次日；23:00 前仍属当日（冲突 6 第 1 条单测锚点）。
     */
    fun dayGanzhi(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): String {
        val dateTime = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.ofHours(zoneOffsetHours))
        val day = if (dateTime.hour >= 23) dateTime.toLocalDate().plusDays(1) else dateTime.toLocalDate()
        return Chronology.dayGanzhi(day)
    }

    /**
     * 月建干支（节气为界；§4.6.5 `fun monthGanzhi(utcMillis: Long)`）。
     * 月支由太阳黄经定气锚位推得（立春寅月…），月干由五虎遁从年干起推；
     * 低精度公式，交节时刻容差 ±1 天，单测只断言节气区间归属（冲突 5）。
     */
    fun monthGanzhi(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): String {
        val longitude = Jieqi.solarLongitudeDeg(utcMillis)
        val jieqi = Jieqi.jieqiAt(longitude)
        val monthBranch = jieqi.monthBranch
        val yearGz = yearGanzhi(utcMillis, zoneOffsetHours)
        val yearStemIndex = if (yearGz.isEmpty()) 0 else GAN.indexOf(yearGz[0]).coerceAtLeast(0)
        val yinStem = YIN_STEM_BY_YEAR_STEM[yearStemIndex]
        val branchIndex = ZHI.indexOf(monthBranch)
        val stemIndex = ((yinStem + (branchIndex - 2)) % 10 + 10) % 10
        return "${GAN[stemIndex]}${ZHI[branchIndex]}"
    }

    /**
     * 时干支（23:00 本地换日起子时；§4.6.5 `fun hourGanzhi(utcMillis: Long)`）。
     * 时支按本地钟点：23–1 子、1–3 丑 … 21–23 亥；时干由五鼠遁从日干起推。
     * 取不到日干支（公元前回退）时返回 null，历法牌可只显年月日（§4.6.2.6 `hourGanzhi: String?`）。
     */
    fun hourGanzhi(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): String? {
        val dateTime = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.ofHours(zoneOffsetHours))
        val day = if (dateTime.hour >= 23) dateTime.toLocalDate().plusDays(1) else dateTime.toLocalDate()
        val dayGz = Chronology.dayGanzhi(day)
        if (dayGz.isEmpty()) return null
        val dayStemIndex = GAN.indexOf(dayGz[0]).coerceAtLeast(0)
        val hour = dateTime.hour
        // 23 点归子时；其余按 (hour+1)/2 落支。
        val branchIndex = if (hour == 23) 0 else (hour + 1) / 2
        val ziStem = ZI_STEM_BY_DAY_STEM[dayStemIndex]
        val stemIndex = ((ziStem + branchIndex) % 10 + 10) % 10
        return "${GAN[stemIndex]}${ZHI[branchIndex]}"
    }

    /** 供契约派生取本地日期（子时换日已计入）；隔离在本层，外部不重复换算。 */
    internal fun localDateForDay(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): LocalDate {
        val dateTime = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.ofHours(zoneOffsetHours))
        return if (dateTime.hour >= 23) dateTime.toLocalDate().plusDays(1) else dateTime.toLocalDate()
    }
}
