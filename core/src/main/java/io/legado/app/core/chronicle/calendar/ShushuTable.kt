package io.legado.app.core.chronicle.calendar

import io.legado.app.core.data.parse.CalendarTables

/**
 * 术数查表器：纳音 / 旬空 / 建除 / 五行四类，全部回源 `shushu_tables.tsv`。
 *
 * 口径回源：
 *  - `nayin`：键为双甲子（如「甲子乙丑」），值为纳音五行名（如「海中金」）；
 *  - `xun_kong`：键为旬名（如「甲子旬」），值为该旬所空两支（如「戌/亥」）；
 *  - `jianchu`：键为建除名（建除满平定执破危成收开闭），值为序位 1–12；
 *  - `wuxing`：键为天干 / 地支单字，值为五行（木火土金水）。
 *
 * 本件只查表、不推步：旬空按六十甲子序位定旬首回表，不另立干支算术口径；未命中返回 null。
 */
class ShushuTable(private val tables: CalendarTables) {

    /** 十二地支固定顺序；与序位 1–12 同位对应，禁散落另一处副本。 */
    private val branches = listOf(
        "子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥",
    )

    /**
     * 纳音：按干支在纳音双甲子键中命中；未命中返回 null。
     */
    fun nayinOf(ganzhi: String): String? = tables
        .shushuByKind("nayin")
        .firstOrNull { it.key.contains(ganzhi) }
        ?.value

    /**
     * 旬空：按六十甲子序位定旬首，回旬空表取所空两支；干支 / 旬首未命中返回 null。
     */
    fun xunkongOf(ganzhi: String): String? {
        val ordinal = jiaziOrdinal(ganzhi) ?: return null
        // 每旬十甲：序位 1–10 为甲子旬、11–20 甲戌旬……旬首序位 = 取整回十。
        val firstOrdinal = ((ordinal - 1) / 10) * 10 + 1
        val firstGanzhi = jiaziGanzhiAt(firstOrdinal) ?: return null
        return tables.shushuByKind("xun_kong")
            .firstOrNull { it.key == "${firstGanzhi}旬" }
            ?.value
    }

    /**
     * 建除：按日支序位直取建除名序（子=建、丑=除……亥=闭）；日支非法返回 null。
     * 〔边界〕正月建寅的月建推步（节气月建换日支）属节气月建另单，本件不排月建。
     */
    fun jianchuOf(dayBranch: String): String? {
        val index = branches.indexOf(dayBranch)
        if (index < 0) return null
        val ordinal = index + 1
        return tables.shushuByKind("jianchu")
            .firstOrNull { it.value == ordinal.toString() }
            ?.key
    }

    /**
     * 五行：天干 / 地支单字直查五行；未命中返回 null。
     */
    fun wuxingOf(stemOrBranch: String): String? = tables
        .shushuByKind("wuxing")
        .firstOrNull { it.key == stemOrBranch }
        ?.value

    /** 干支 → 六十甲子序位（1–60）；六十甲子表缺行返回 null。 */
    private fun jiaziOrdinal(ganzhi: String): Int? =
        tables.shushuOf(ganzhi)?.value?.toIntOrNull()?.takeIf { it in 1..60 }

    /** 序位 → 六十甲子干支串；六十甲子表缺行返回 null。 */
    private fun jiaziGanzhiAt(ordinal: Int): String? = tables
        .shushuByKind("liushi_jiazi")
        .firstOrNull { it.value == ordinal.toString() }
        ?.key

    companion object {
        /** 装配口径：测试 / 生产注入同一份表，查询口径不分叉。 */
        fun from(tables: CalendarTables): ShushuTable = ShushuTable(tables)
    }
}
