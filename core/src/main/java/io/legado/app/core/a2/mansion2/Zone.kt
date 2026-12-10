package io.legado.app.core.a2.mansion2

/**
 * 二十八宿分度：按各宿度数累计落区间（纯 JVM 内核，零平台依赖）。
 *
 * 为什么分度收口在本件：宿度到累计区间是纯数值口径，上层只拿区间回执；
 * 本件不读星表、不绑历法类型，周天常数调整只改这一件。
 */
object Zone {

    /** 古周天度数：二十八宿合计 365.25 度（回归年日数），归一以此为满圈。 */
    const val CIRCLE_DEG: Double = 365.25

    /** 总和偏差容忍阈值：宿度合计与满圈差超过 0.5 度判 drift 并按比例归一。 */
    const val DRIFT_TOLERANCE: Double = 0.5

    /**
     * 单宿区间回执（不可变纯数据）。
     *
     * @param name 宿名
     * @param degrees 归一后宿度
     * @param start 区间起点（累计度）
     * @param end 区间终点（累计度）
     */
    data class MansionZone(
        val name: String,
        val degrees: Double,
        val start: Double,
        val end: Double,
    )

    /**
     * 分度结果（不可变纯数据）。
     *
     * @param zones 各宿累计区间，保留输入顺序
     * @param drift 宿度总和偏离满圈超阈值，已按比例归一
     * @param invalidCount 度数非法（负数 / 非有限）被取 0 的条数
     * @param totalDegrees 归一后总度数
     */
    data class ZoneResult(
        val zones: List<MansionZone>,
        val drift: Boolean,
        val invalidCount: Int,
        val totalDegrees: Double,
    )

    /**
     * 按宿度累计落区间。
     *
     * 口径：
     * 1. 度数为负或非有限 → 该宿取 0，计入 invalidCount，不拖垮累计；
     * 2. 总和与 365.25 偏差 >0.5 标 drift，各宿度数乘 CIRCLE_DEG/总和按比例归一；
     * 3. 总和为 0（全空或全非法）不做归一，避免除零；
     * 4. 归一后从 0 起累计出每宿 [start, end) 区间。
     */
    fun divide(entries: List<Pair<String, Double>>): ZoneResult {
        var invalidCount = 0
        val raw = entries.map { (name, degree) ->
            if (!degree.isFinite() || degree < 0.0) {
                invalidCount++
                name to 0.0
            } else {
                name to degree
            }
        }

        val sum = raw.sumOf { it.second }
        // 仅超出满圈（超上限）才按比例归一；不足满圈属欠报，保留原宿度累计，不放大到周天。
        val drift = sum > CIRCLE_DEG + DRIFT_TOLERANCE
        val factor = when {
            sum <= 0.0 -> 1.0
            drift -> CIRCLE_DEG / sum
            else -> 1.0
        }

        var cursor = 0.0
        val zones = raw.map { (name, degree) ->
            val normalized = degree * factor
            val start = cursor
            cursor += normalized
            MansionZone(name, normalized, start, cursor)
        }
        return ZoneResult(zones, drift = drift, invalidCount = invalidCount, totalDegrees = cursor)
    }
}
