package io.legado.app.ui.map.globe.astro.cosmo

/**
 * N-020 国学宇宙观层 · 十二消息卦表（纯 JVM 内核）。
 *
 * 出处：切片-27 T3（435–441 行，字段 / 卦序 / 出处 / 单测锚点）。
 * 卦序：复 → 临 → 泰 → 大壮 → 夬 → 乾 → 姤 → 遁 → 否 → 观 → 剥 → 坤，
 * 爻变连续复阳至六阳再消至六阴（T3 第 4 条）。
 * 出处口径：卦气说本《易纬·稽览图》体系，仓内无该经，条目只标「经典说体系，文献待补」，
 * 不挂假出处；流派差异（卦配月法有不同传承）条目标「通行卦气说」，不做唯一正统断言（T3 第 3/5 条）。
 * 适用条件：左缘消息卦条当令卦高亮读数；卦条随直射点纬度连续推进，不吸附、不跳卦（冲突 14 第 1 条）。
 */
object Guaqi {

    /**
     * 一条消息卦（T3 第 2 条字段：monthBranch / guaName / yaoStatus / jieqiRange）。
     * @param yaoStatus 六爻自下而上，阳爻 true / 阴爻 false；
     * @param jieqiRange 起止节气（卦气月份区间，文案展示用）。
     */
    data class GuaQi(
        val monthBranch: String,
        val guaName: String,
        val yaoStatus: List<Boolean>,
        val jieqiRange: String,
    )

    /** 十二消息卦表（月建起寅；爻位自下而上，阳爻 true）。 */
    val GUAQI_TABLE: List<GuaQi> = listOf(
        GuaQi("寅", "复", listOf(true, false, false, false, false, false), "立春→惊蛰"),
        GuaQi("卯", "临", listOf(true, true, false, false, false, false), "惊蛰→清明"),
        GuaQi("辰", "泰", listOf(true, true, true, false, false, false), "清明→立夏"),
        GuaQi("巳", "大壮", listOf(true, true, true, true, false, false), "立夏→芒种"),
        GuaQi("午", "夬", listOf(true, true, true, true, true, false), "芒种→小暑"),
        GuaQi("未", "乾", listOf(true, true, true, true, true, true), "小暑→立秋"),
        GuaQi("申", "姤", listOf(false, true, true, true, true, true), "立秋→白露"),
        GuaQi("酉", "遁", listOf(false, false, true, true, true, true), "白露→寒露"),
        GuaQi("戌", "否", listOf(false, false, false, true, true, true), "寒露→立冬"),
        GuaQi("亥", "观", listOf(false, false, false, false, true, true), "立冬→大雪"),
        GuaQi("子", "剥", listOf(false, false, false, false, false, true), "大雪→小寒"),
        GuaQi("丑", "坤", listOf(false, false, false, false, false, false), "小寒→立春"),
    )

    /** 按月建取消息卦；月建为 12 支闭合枚举，查不到回退「坤」（纯阴兜底，不抛异常）。 */
    fun guaOf(monthBranch: String): GuaQi =
        GUAQI_TABLE.firstOrNull { it.monthBranch == monthBranch } ?: GUAQI_TABLE.last()

    /** 阳爻条数（卦条连续推进读数用；闭区间 0..6，幂等）。 */
    fun yangCount(gua: GuaQi): Int = gua.yaoStatus.count { it }
}
