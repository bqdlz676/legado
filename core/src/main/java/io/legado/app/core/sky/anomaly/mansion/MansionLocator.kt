package io.legado.app.core.sky.anomaly.mansion

/**
 * 二十八宿黄经定位内核（批号 W617 · 纯 JVM 纯函数，不抛异常给上层）。
 *
 * 〔口径冻结〕
 * - 入参黄经允许越界：负数与超 360° 多圈先归一到 [0, 360)；360.0 折回 0.0。
 * - 区间左闭右开：压在起度（含等号）归属本宿；`onBoundary` 标记是否恰好压界。
 * - 非法值（NaN / ±Infinity）落 [MansionOutcome.InvalidInput]，带回中文理由，不静默择一。
 * - 宿表为空落 [MansionOutcome.EmptyTable]，无可归属宿，不崩溃。
 */
sealed interface MansionOutcome {

    /**
     * 解得：黄经落在某一宿区间。
     *
     * @param name 宿名（逐字，如「角宿」）。
     * @param index 稳定序 0-based，与 [MansionCatalog.TABLE] 同位。
     * @param quadrantLabel 四方分组名（中文）。
     * @param longitudeDeg 归一后的黄经（度，∈ [0,360)）。
     * @param degreeInMansion 宿内度数：自本宿起度起算，落在 [0, 宿宽)。
     * @param startDeg 环带起度（含）。
     * @param endDeg 环带止度（不含）。
     * @param onBoundary 是否恰好压在宿界上（起度或止度）。
     */
    data class Resolved(
        val name: String,
        val index: Int,
        val quadrantLabel: String,
        val longitudeDeg: Double,
        val degreeInMansion: Double,
        val startDeg: Double,
        val endDeg: Double,
        val onBoundary: Boolean,
    ) : MansionOutcome

    /** 入参不可受理：NaN / ±Infinity；本层只收有限角度。 */
    data class InvalidInput(val reason: String) : MansionOutcome

    /** 宿表为空：无可归属的宿。 */
    data class EmptyTable(val reason: String) : MansionOutcome
}

/** 定位规则收口对象；纯函数，无内部可变状态。 */
object MansionLocator {

    /**
     * 黄经定位入口：黄经 → 封闭结论。
     *
     * @param longitudeDeg 黄经（度；允许越界，内部回绕到 [0,360)）。
     * @param table 宿表；默认 [MansionCatalog.TABLE]，测试可注入自定义表。
     */
    fun locate(longitudeDeg: Double, table: List<AnomalyMansion> = MansionCatalog.TABLE): MansionOutcome {
        // 闸门①：入参须为有限数值；NaN / ±Infinity 不落任何宿界段。
        if (!longitudeDeg.isFinite()) {
            return MansionOutcome.InvalidInput("黄经非有限值（NaN / 无穷），本层只收有限角度：$longitudeDeg")
        }
        // 闸门②：宿表为空，无可归属宿。
        if (table.isEmpty()) {
            return MansionOutcome.EmptyTable("宿表为空，无可归属的二十八宿")
        }
        val lon = normalizeLongitude(longitudeDeg)
            ?: return MansionOutcome.InvalidInput("黄经归一失败：$longitudeDeg")

        // 逐段命中：左闭右开；首命中一宿即返回，确定性不随遍历序漂移。
        val hitIndex = table.indices.firstOrNull { i -> covers(table[i].startDeg, table[i].endDeg, lon) }
            ?: return MansionOutcome.EmptyTable("黄经 $lon° 未落在任何宿界段内")

        val entry = table[hitIndex]
        val onBoundary = Math.abs(lon - entry.startDeg) <= MansionCatalog.EPS_DEG ||
            Math.abs(lon - entry.endDeg) <= MansionCatalog.EPS_DEG
        // 宿内度夹回 [0, 宿宽)：浮点压界噪声不得落成负度数。
        val span = entry.endDeg - entry.startDeg
        val degreeInMansion = (lon - entry.startDeg).coerceIn(0.0, span)
        return MansionOutcome.Resolved(
            name = entry.name,
            index = hitIndex,
            quadrantLabel = entry.quadrant.label,
            longitudeDeg = lon,
            degreeInMansion = degreeInMansion,
            startDeg = entry.startDeg,
            endDeg = entry.endDeg,
            onBoundary = onBoundary,
        )
    }

    /** 黄经归一到 [0,360)；NaN / 无穷返回 null，交上层落 [MansionOutcome.InvalidInput]。 */
    fun normalizeLongitude(longitudeDeg: Double): Double? {
        if (!longitudeDeg.isFinite()) return null
        val wrapped = longitudeDeg % MansionCatalog.FULL_CIRCLE_DEG
        return if (wrapped < 0.0) wrapped + MansionCatalog.FULL_CIRCLE_DEG else wrapped
    }

    /** 单段是否覆盖点位：左闭右开 [start, end)；吸收容差内的浮点噪声。 */
    private fun covers(startDeg: Double, endDeg: Double, lon: Double): Boolean =
        lon >= startDeg - MansionCatalog.EPS_DEG && lon < endDeg - MansionCatalog.EPS_DEG
}
