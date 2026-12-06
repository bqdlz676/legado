package io.legado.app.ui2.statspage.state

/**
 * 热力图网格装配与分箱裁决。纯 JVM 纯 Kotlin，零 Compose 依赖，可单测。
 *
 * 网格口径：7 行（星期）× [weeks] 列（周），格号按列优先编号：slot = col * 7 + row。
 * 日序到行列的折行由 [weekStart] 决定：day 0 落在第 [weekStart] 行，其后逐日顺延。
 */

/** 热度档位总数：0..4 五级。 */
const val HEAT_LEVEL_COUNT: Int = 5

/**
 * 把逐日序列铺成 7 × [weeks] 的格子。
 *
 * 输出 `Pair(方格序号, 当日分钟)`；[daily] 未覆盖的日期补 0，分钟为负按 0 计。
 * 输出格数恒等于 `weeks × 7`；[weeks] ≤ 0 时返回空表，不抛异常。
 *
 * @param daily 逐日序列，dayIndex 为非负整数日序；同日重复出现时后者覆盖前者。
 * @param weekStart 每周起始行偏移（0 = 第 0 行起排）；越界值折到 0..6。
 * @param weeks 周数列数；必须 ≥0。
 */
fun cells(
    daily: List<DayPoint>,
    weekStart: Int,
    weeks: Int,
): List<Pair<Int, Int>> {
    val safeWeeks = weeks.coerceAtLeast(0)
    val start = ((weekStart % 7) + 7) % 7
    val byIndex = daily.associate { it.dayIndex to it.minutes.coerceAtLeast(0) }
    return List(safeWeeks * 7) { slot ->
        val col = slot / 7
        val row = slot % 7
        val dayIndex = col * 7 + ((row - start + 7) % 7)
        slot to (byIndex[dayIndex] ?: 0)
    }
}

/**
 * 分钟分五级（0..4）。相对最大值线性分箱：`level = floor(minutes × 5 / maxMinutes)`，封顶 4。
 *
 * 兜底规则：
 *  - [maxMinutes] ≤ 0（空表 / 极值缺失）：全部落 0 级，不除零；
 *  - 分钟为负按 0 计；
 *  - 分钟超过 [maxMinutes] 的越界值夹到 4 级，不溢出档位。
 */
fun levelOf(minutes: Int, maxMinutes: Int): Int {
    val m = minutes.coerceAtLeast(0)
    if (maxMinutes <= 0 || m == 0) return 0
    val level = (m.toFloat() / maxMinutes * HEAT_LEVEL_COUNT).toInt()
    return level.coerceIn(0, HEAT_LEVEL_COUNT - 1)
}
