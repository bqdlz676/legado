package io.legado.app.ui.map.globe.astro.cosmo

/**
 * N-020 国学宇宙观层 · 十二消息卦表（纯 JVM 内核）。
 *
 * 出处：切片-27 T3（435–441 行，字段 / 卦序 / 出处 / 单测锚点）。
 * 卦序：复 → 临 → 泰 → 大壮 → 夬 → 乾 → 姤 → 遁 → 否 → 观 → 剥 → 坤，
 * 爻变连续复阳至六阳再消至六阴（T3 第 4 条）。
 * 出处口径：卦气说本《易纬》体系。库内确有《易纬·乾凿度》（`app/src/main/assets/books/周易干凿度.txt:29`），
 * 该行两段分别列出 复→临→泰→大壮→夬 与 姤→遁→否→观→剥 的消长次第，并给出「泰贞寅」「否贞申」两个月支锚点；
 * 乾坤为辟卦，其月支配对（乾巳坤亥）属通行卦气说，不在该行明文内，条目按「经典说体系 + 库内锚点」双标，
 * 不做唯一正统断言（T3 第 3/5 条）。断言见 `CosmoProvenanceTest`。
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

    /**
     * 十二消息卦表（月建起子；爻位自下而上，阳爻 true）。
     *
     * 月建对齐为什么必须从子月起：通行卦气说以「复」配子月（仲冬、冬至一阳生），
     * 全表按 复→临→泰→大壮→夬→乾→姤→遁→否→观→剥→坤 顺序挂 子→亥 十二支。
     * 旧表把「复」挂在寅月，整表错位两个月，结果是冬至显示「剥」、立春显示「复」，
     * 与切片-27 §4.1「冬至…复卦」示例和 T3 卦序同时冲突（月令卡会读错当令卦）。
     */
    val GUAQI_TABLE: List<GuaQi> = listOf(
        GuaQi("子", "复", listOf(true, false, false, false, false, false), "大雪→小寒"),
        GuaQi("丑", "临", listOf(true, true, false, false, false, false), "小寒→立春"),
        GuaQi("寅", "泰", listOf(true, true, true, false, false, false), "立春→惊蛰"),
        GuaQi("卯", "大壮", listOf(true, true, true, true, false, false), "惊蛰→清明"),
        GuaQi("辰", "夬", listOf(true, true, true, true, true, false), "清明→立夏"),
        GuaQi("巳", "乾", listOf(true, true, true, true, true, true), "立夏→芒种"),
        GuaQi("午", "姤", listOf(false, true, true, true, true, true), "芒种→小暑"),
        GuaQi("未", "遁", listOf(false, false, true, true, true, true), "小暑→立秋"),
        GuaQi("申", "否", listOf(false, false, false, true, true, true), "立秋→白露"),
        GuaQi("酉", "观", listOf(false, false, false, false, true, true), "白露→寒露"),
        GuaQi("戌", "剥", listOf(false, false, false, false, false, true), "寒露→立冬"),
        GuaQi("亥", "坤", listOf(false, false, false, false, false, false), "立冬→大雪"),
    )

    /**
     * 按月建取消息卦；月建为 12 支闭合枚举，查不到回退「坤」（纯阴兜底，不抛异常）。
     *
     * 为什么兜底取坤而不是取复：十二支是闭合枚举，真正的「未知月建」只可能来自上游脏数据
     * （空串、把「子月」当键、干支整串没拆）。这类输入最安全的呈现是**纯阴 = 全阴爻、无阳动**——
     * 它看上去就是「没有当令、没有消长方向」，不会像取复那样暗示「一阳生、正在回阳」这条有方向的信息。
     * 谁要换成复，得先说清「脏数据凭什么代表冬至」。
     */
    fun guaOf(monthBranch: String): GuaQi =
        GUAQI_TABLE.firstOrNull { it.monthBranch == monthBranch } ?: GUAQI_TABLE.last()

    /** 阳爻条数（卦条连续推进读数用；闭区间 0..6，幂等）。 */
    fun yangCount(gua: GuaQi): Int = gua.yaoStatus.count { it }
}
