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
 * 公元前纪年（已修，不要再用「一期不支持」的旧说法）：
 * - 显示层：年干支在公元前回退空串，四态记 Degraded，历法牌隐藏年干支行（T7 第 4 条）；
 * - 推算层：月干必须按真年干起五虎遁，否则公元前每个月都会从甲起（见 [calendarYearOf]）；
 *   例：前 400 年 = 天文 −399 年 → 辛巳年 → 丙辛寻庚起 → 寅月庚寅、午月甲午。
 * 适用条件：本层不读时区库、只收固定偏移 Int，故不存在夏令时跳变；偏移脏值钳在 ±18 不抛。
 */
object GanzhiCosmo {

    /**
     * 天干（与 `Chronology.GAN` 同序；其成员为 private，本层按月建 / 时干推算自留副本）。
     * internal 的原因：这是「同值不同源」的第二份表，必须由测试与 `Chronology.yearGanzhi` 逐位对账，
     * 否则上游改序或改名，本层会静默错位而所有自洽用例照样绿。
     */
    internal const val GAN = "甲乙丙丁戊己庚辛壬癸"

    /** 地支（与 `Chronology.ZHI` 同序；子为 0，寅为 2）。internal 理由同上。 */
    internal const val ZHI = "子丑寅卯辰巳午未申酉戌亥"

    /**
     * 时区偏移的安全入口：超出 ±18 的脏值钳到边界，而不是抛 `DateTimeException`。
     * 为什么钳而不抛：`derive` 是 UI 每帧都会走的派生入口，任何一条脏参数（比如从持久化读到的 24）
     * 都不该把道相整块打崩；真需要报错由外层 [CosmoState.deriveResult] 收口成 Failed 态。
     */
    private fun zone(offsetHours: Int): ZoneOffset =
        ZoneOffset.ofHours(offsetHours.coerceIn(-18, 18))

    /** 五鼠遁：日干 → 子时起干（甲己还加甲 / 乙庚丙作初 / 丙辛从戊起 / 丁壬庚子居 / 戊癸壬子）。 */
    private val ZI_STEM_BY_DAY_STEM: IntArray = intArrayOf(0, 2, 4, 6, 8, 0, 2, 4, 6, 8)

    /** 五虎遁：年干 → 正月（寅月）起干（甲己之年丙作首 / 乙庚之年戊为头 / 丙辛寻庚起 / 丁壬壬位流 / 戊癸甲寅）。 */
    private val YIN_STEM_BY_YEAR_STEM: IntArray = intArrayOf(2, 4, 6, 8, 0, 2, 4, 6, 8, 0)

    /** 立春锚角（定气：太阳视黄经 315°）；年柱定界用，与节气表「立春 315°」同源。 */
    private const val LICHUN_LONGITUDE_DEG: Double = 315.0

    /**
     * 年干支（立春为界；§4.6.2.6 `yearGanzhi`）。
     * 正月立春之前仍属上一年干支；定界用太阳视黄经 315°（定气），不再用「2 月 4 日」日切近似：
     * 立春实际落在 2 月 3 日 22 时或 2 月 4 日 4 时，日切会让年柱最多错 24 小时，且与月柱（按 [Jieqi.jieqiAtExact] 交节即换）打架。
     * 公元前纪年一期不支持，返回空串，由历法牌隐藏年干支行（T7 第 4 条）。
     */
    fun yearGanzhi(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): String {
        val calendarYear = calendarYearOf(utcMillis, zoneOffsetHours)
        if (calendarYear <= 0) return ""
        return Chronology.yearGanzhi(calendarYear)
    }

    /**
     * 该时刻所属干支年（立春为界，可为负 = 公元前）。
     *
     * 为什么单拆一个函数：年柱在公元前要隐藏（显示空串），但月干的「五虎遁」起点仍需要这一年的年干。
     * 旧实现让年柱为空 → 月干退化为从甲起，公元前任何月份的月干都是错的，只是没人看到。
     * 拆出来之后：显示层拿 [yearGanzhi]（空串即隐藏），推算层拿本函数（真值即正确）。
     */
    internal fun calendarYearOf(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): Int {
        val local = Instant.ofEpochMilli(utcMillis).atZone(zone(zoneOffsetHours)).toLocalDate()
        val astroYear = local.year
        // 立春定界：二月初八之前不是「固定 2 月 4 日」，而是看太阳视黄经是否已过 315°。
        // 为什么必须这么改：立春交节在 2 月 3 日（如 2021-02-03 22:58）或 2 月 4 日下午（如 2026-02-04 04:02）
        // 都会漂一天；月干支已按交节即换（jieqiAtExact），年干支若仍按日切，会在这几小时里出现
        // 「年柱还是上一年、月柱已经进寅」的自相矛盾——正是本轮修掉的同类缺陷。
        val beforeLichun = if (local.monthValue < 2) {
            true
        } else if (local.monthValue > 2) {
            false
        } else if (local.dayOfMonth in 1..8) {
            Jieqi.solarLongitudeDeg(utcMillis) < LICHUN_LONGITUDE_DEG
        } else {
            false
        }
        return if (beforeLichun) astroYear - 1 else astroYear
    }

    /**
     * 日干支（23:00 本地换日；§4.6.2.6 `dayGanzhi`）。
     * 23:00 之后入次日子时，日干支随次日；23:00 前仍属当日（冲突 6 第 1 条单测锚点）。
     */
    fun dayGanzhi(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): String {
        // 换日口径全对象只有一处：[localDateForDay]。此前 dayGanzhi / hourGanzhi / localDateForDay
        // 各写一份 `if (hour >= 23) plusDays(1)`，改一处漏两处就是「日柱换了、时柱没换」的同帧矛盾。
        return Chronology.dayGanzhi(localDateForDay(utcMillis, zoneOffsetHours))
    }

    /**
     * 月建干支（节气为界；§4.6.5 `fun monthGanzhi(utcMillis: Long)`）。
     * 月支由太阳黄经定气锚位推得（立春寅月…），月干由五虎遁从年干起推；
     * 低精度公式，交节时刻容差 ±1 天，单测只断言节气区间归属（冲突 5）。
     */
    fun monthGanzhi(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): String {
        val longitude = Jieqi.solarLongitudeDeg(utcMillis)
        // 月建按「交节即换」取（jieqiAtExact），不用最近锚角：最近锚角会提前 7.5° 改月，
        // 与年干支的 λ≥315 界自相矛盾（详见 Jieqi.jieqiAtExact 注释）。
        val monthBranch = Jieqi.jieqiAtExact(longitude).monthBranch
        // 月干起点必须用「真年干」而不是显示层年柱：公元前年柱为空，但年干客观存在，
        // 用空串退化到甲会把公元前所有月份的月干算错（旧实现即如此）。
        val calendarYear = calendarYearOf(utcMillis, zoneOffsetHours)
        val yearGzForStem = Chronology.yearGanzhi(calendarYear)
        val yearStemIndex = GAN.indexOf(yearGzForStem[0]).coerceAtLeast(0)
        val yinStem = YIN_STEM_BY_YEAR_STEM[yearStemIndex]
        val branchIndex = ZHI.indexOf(monthBranch)
        // 月序从寅月数起：寅=0…亥=9、子=10、丑=11。为什么不能直接用 (branchIndex-2)：
        // 子（0）、丑（1）两月减出来是负数，Kotlin `%` 保符号，会把子月算成「寅前二」、丑月算成「寅前一」，
        // 月干整整错两位（乙巳年丑月会算成丁丑，实为己丑）。先 +12 取月序再推干，冬月才对。
        val monthOrder = (branchIndex - 2 + 12) % 12
        val stemIndex = ((yinStem + monthOrder) % 10 + 10) % 10
        return "${GAN[stemIndex]}${ZHI[branchIndex]}"
    }

    /**
     * 时干支（23:00 本地换日起子时；§4.6.5 `fun hourGanzhi(utcMillis: Long)`）。
     * 时支按本地钟点：23–1 子、1–3 丑 … 21–23 亥；时干由五鼠遁从日干起推。
     *
     * 可空口径已撤回（规格 386 行逐字 `fun hourGanzhi(utcMillis: Long): String`，非空）：
     * 日干支按前推格里历对任意年份（含公元前）都有定义，`Chronology.dayGanzhi` 恒返两字符，
     * 所以「返回 null」从来没有真实分支，只会把可空传染给 UI、逼出一层假的空态。
     * 现在改回非空：若真拿到非两字符（上游换实现），落甲时而不是抛——派生层不许抛，也不许空。
     */
    fun hourGanzhi(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): String {
        val dateTime = Instant.ofEpochMilli(utcMillis).atZone(zone(zoneOffsetHours))
        // 换日口径复用 [localDateForDay]（唯一实现），本函数不再自己加减日。
        val dayGz = Chronology.dayGanzhi(localDateForDay(utcMillis, zoneOffsetHours))
        val dayStemIndex = if (dayGz.length == 2) GAN.indexOf(dayGz[0]).coerceAtLeast(0) else 0
        val hour = dateTime.hour
        // 23 点归子时；其余按 (hour+1)/2 落支。
        val branchIndex = if (hour == 23) 0 else (hour + 1) / 2
        val ziStem = ZI_STEM_BY_DAY_STEM[dayStemIndex]
        val stemIndex = ((ziStem + branchIndex) % 10 + 10) % 10
        return "${GAN[stemIndex]}${ZHI[branchIndex]}"
    }

    /**
     * 供契约派生取本地日期（子时换日已计入）；**全对象唯一的换日口径**，外部不重复换算。
     * 为什么把它提到唯一：日柱、时柱、契约派生三处都要问「这一天是哪天」，
     * 各写一份 `hour >= 23 → 次日` 时，改一处漏两处就会出现同帧里日柱与时柱对不上的矛盾。
     */
    internal fun localDateForDay(utcMillis: Long, zoneOffsetHours: Int = CosmoParams.DEFAULT_ZONE_OFFSET_HOURS): LocalDate {
        val dateTime = Instant.ofEpochMilli(utcMillis).atZone(zone(zoneOffsetHours))
        return if (dateTime.hour >= 23) dateTime.toLocalDate().plusDays(1) else dateTime.toLocalDate()
    }
}
