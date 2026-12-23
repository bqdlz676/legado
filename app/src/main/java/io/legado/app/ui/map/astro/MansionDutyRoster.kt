package io.legado.app.ui.map.astro

import io.legado.app.core.chronicle.calendar.GanzhiDayQuery
import io.legado.app.core.chronicle.calendar.GanzhiDayResult
import io.legado.app.core.data.parse.CalendarTables
import io.legado.app.core.sky.TwentyEightMansionsContract
import java.time.LocalDate

/**
 * 二十八宿值日轮步件（七元甲子配日，纯 JVM 装配件，不碰 Android / 资产 / 网络）。
 *
 * 〔规则出处〕《钦定协纪辨方书·卷一·二十八宿配日》引《考原》：
 * 「日有六十，宿有二十八，四百二十日而一周……一元甲子日起虚，二元甲子起奎，
 * 三元甲子起毕，四元甲子起鬼，五元甲子起翼，六元甲子起氐，七元甲子起箕，
 * 至七元尽而甲子又起虚，周而复始。但一元起于何年月日，则不可得而考矣。」
 *
 * 〔七元起宿锚定 core 环带表序（角 0 … 轸 27）〕
 *  一元虚(10)、二元奎(14)、三元毕(18)、四元鬼(22)、五元翼(26)、六元氐(2)、七元箕(6)。
 *
 * 〔元位复原口径〕一元起于何年月日史料不可考，故本件不锚物理历元；按传统旬首法，
 * 以「本旬甲子日的七曜（星期）」定位元位：七元起宿动物之曜依次为
 * 日(虚鼠)、木(奎狼)、月(毕乌)、金(鬼羊)、火(翼蛇)、土(氐貉)、水(箕豹)，
 * 即甲子日曜日属一元、木曜日属二元、月曜日属三元、金曜日属四元、火曜日属五元、
 * 土曜日属六元、水曜日属七元。旬首甲子星期由当日星期与六十甲子序位回推，不需历元。
 *
 * 〔轮步〕日干支走 core 历法日表逐日查表取序位 1–60；当日宿序 =
 * (本元起宿序位 + 序位−1) mod 28；次日顺推一宿。每日一宿，28 日一周，420 日大循环。
 *
 * 〔兜底口径〕日表未装载 / 越界 / 缺行 → [DutyResult.Missing]，不按六十甲子外推、不猜宿名；
 * 吉凶宜忌属传统术数说法，本件不内置吉凶结论（无文献出处），页面只展示宿名 / 象属 / 当值关系。
 */
internal object MansionDutyRoster {

    /** 七元起宿环带表序：一元虚、二元奎、三元毕、四元鬼、五元翼、六元氐、七元箕。 */
    private val START_INDEX = intArrayOf(10, 14, 18, 22, 26, 2, 6)

    /**
     * 星期索引 0=日曜 … 6=土曜（与 java [DayOfWeek] 换算后对齐）→ 元位 0–6。
     * 日曜→一元、木曜→二元、月曜→三元、金曜→四元、火曜→五元、土曜→六元、水曜→七元。
     */
    private val WEEKDAY_TO_YUAN = intArrayOf(0, 2, 4, 6, 1, 3, 5)

    private const val MANSION_COUNT = 28

    /** 规则出处一行，供页面脚注回源。 */
    const val RULE_SOURCE: String =
        "《钦定协纪辨方书·卷一·二十八宿配日》引《考原》：七元甲子配日，一元起虚、二元奎、三元毕、四元鬼、五元翼、六元氐、七元箕；一元起年月日不可考，按旬首甲子七曜定位元位。"

    sealed interface DutyResult {

        /** 解得：当日值日宿 + 次日值日宿 + 日干支 / 元序留痕。 */
        data class Resolved(
            val date: LocalDate,
            val ganzhi: String,
            /** 元序 1–7（一元 … 七元）。 */
            val yuan: Int,
            val today: TwentyEightMansionsContract.Contract.MansionEntry,
            val tomorrow: TwentyEightMansionsContract.Contract.MansionEntry,
        ) : DutyResult

        /** 缺表 / 越界 / 缺行：不外推。 */
        data class Missing(val reason: String) : DutyResult
    }

    /** 由公历日期推值日宿；内核拒入 / 空表落 [DutyResult.Missing]，不抛穿透到页面。 */
    fun resolve(date: LocalDate): DutyResult {
        val tables = runCatching { CalendarTables.fromRegistry() }.getOrNull()
            ?: return DutyResult.Missing("历法表未装载，日干支不可查；不按六十甲子外推值日宿")
        val day = when (val out = GanzhiDayQuery.from(tables).of(date)) {
            is GanzhiDayResult.Resolved -> out.day
            is GanzhiDayResult.Missing -> return DutyResult.Missing("日干支缺表：${out.reason}")
        }
        val ordinal = day.ordinal
        if (ordinal !in 1..60) return DutyResult.Missing("日干支序位 $ordinal 不在 1–60，值日宿不可归属")

        // 当日星期：java DayOfWeek Mon=1…Sun=7；换算为 0=日曜 … 6=土曜。
        val weekday = date.dayOfWeek.value % 7
        // 旬首甲子（序位 1）距当日 ordinal−1 日，回推其星期。
        val jiaziWeekday = ((weekday - (ordinal - 1)) % 7 + 7) % 7
        val yuan = WEEKDAY_TO_YUAN[jiaziWeekday]
        val start = START_INDEX[yuan]
        val todayIdx = (start + ordinal - 1) % MANSION_COUNT
        val tomorrowIdx = (todayIdx + 1) % MANSION_COUNT
        val table = TwentyEightMansionsContract.Contract.TABLE
        return DutyResult.Resolved(
            date = date,
            ganzhi = day.ganzhi,
            yuan = yuan + 1,
            today = table[todayIdx],
            tomorrow = table[tomorrowIdx],
        )
    }
}
