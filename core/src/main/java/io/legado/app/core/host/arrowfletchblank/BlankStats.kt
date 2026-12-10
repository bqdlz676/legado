package io.legado.app.core.host.arrowfletchblank

/**
 * 兜底台账统计层（blank 包）。
 * 只聚合 [BlankOutcome]，不重新辨认；空台账返回零值分布，不抛、不 null。
 */
class BlankStats {

    /**
     * 兜底汇总结果。
     * @param kindCounts 六类脏输入各自计数，类别齐备缺项补 0
     * @param statusCounts 三种处置状态各自计数
     * @param rejectedCount 要件缺失被拒的条目数
     * @param clampedCount 夹回区间后估算的条目数
     * @param defaultCount 回退安全默认值的条目数
     * @param rescueRate 可出估算的条目占比（拒绝条目不计入可估算），0.0–1.0
     */
    data class BlankSummary(
        val kindCounts: Map<BlankKind, Int>,
        val statusCounts: Map<BlankStatus, Int>,
        val rejectedCount: Int,
        val clampedCount: Int,
        val defaultCount: Int,
        val rescueRate: Double
    )

    /**
     * 汇总整批兜底结果。六类与三态都列名补零，报表不缺档。
     */
    fun summarize(outcomes: List<BlankOutcome>): BlankSummary {
        val kindCounts = BlankKind.values().associateWith { kind -> outcomes.count { it.kind == kind } }
        val statusCounts = BlankStatus.values().associateWith { status -> outcomes.count { it.status == status } }
        val rejected = outcomes.count { it.status == BlankStatus.REJECTED }
        val clamped = outcomes.count { it.status == BlankStatus.CLAMPED }
        val defaults = outcomes.count { it.status == BlankStatus.SAFE_DEFAULT }
        val rescueRate = if (outcomes.isEmpty()) 0.0 else (clamped + defaults).toDouble() / outcomes.size
        return BlankSummary(
            kindCounts = kindCounts,
            statusCounts = statusCounts,
            rejectedCount = rejected,
            clampedCount = clamped,
            defaultCount = defaults,
            rescueRate = round2(rescueRate)
        )
    }

    /**
     * 取指定类别的全部兜底条目，供单类复盘抽档。
     * 为什么按类别过滤：复盘要单类回溯，混在整批里无法把同类脏输入单独拉出来比对。
     */
    fun byKind(outcomes: List<BlankOutcome>, kind: BlankKind): List<BlankOutcome> {
        return outcomes.filter { it.kind == kind }
    }

    /**
     * 零估算条目数：张力、蓄能、射程三项全为 0，对应要件缺失被拒的条目。
     */
    fun zeroEstimateCount(outcomes: List<BlankOutcome>): Int {
        return outcomes.count {
            it.tensionKgf == 0.0 && it.storedEnergyJ == 0.0 && it.effectiveRangeM == 0.0
        }
    }

    /**
     * 各类别占比表。分母为全部条目；空台账各项记 0.0。
     * 为什么六类齐备补零：报表按固定类别列对齐，缺档补 0 才不会漏列某类脏输入。
     */
    fun kindShare(outcomes: List<BlankOutcome>): Map<BlankKind, Double> {
        if (outcomes.isEmpty()) {
            return BlankKind.values().associateWith { 0.0 }
        }
        return BlankKind.values().associateWith { kind ->
            round2(outcomes.count { it.kind == kind }.toDouble() / outcomes.size)
        }
    }

    /**
     * 可估算条目数：夹回与默认两类合计，拒绝条目不计入。
     * 该数与台账可出数值的条目对应，供回查有多少脏输入仍留了注记。
     */
    fun rescuableCount(outcomes: List<BlankOutcome>): Int {
        return outcomes.count { it.status != BlankStatus.REJECTED }
    }

    /**
     * 可估算条目的平均张力。拒绝条目张力为 0 不纳入均值，避免把缺件也算进弓力；
     * 无可估算条目记 0.0。
     */
    fun averageRescuedTension(outcomes: List<BlankOutcome>): Double {
        val rescuable = outcomes.filter { it.status != BlankStatus.REJECTED }
        if (rescuable.isEmpty()) return 0.0
        return round2(rescuable.sumOf { it.tensionKgf } / rescuable.size)
    }

    /**
     * 估算值有限的条目数。兜底链若漏拦 NaN/无穷，这里能在台账层先暴露。
     */
    fun finiteEstimateCount(outcomes: List<BlankOutcome>): Int {
        return outcomes.count {
            it.tensionKgf.isFinite() && it.storedEnergyJ.isFinite() && it.effectiveRangeM.isFinite()
        }
    }

    /**
     * 拒绝条目注记分布。按 note 归类，定位是空弓臂多还是零弦长多。
     */
    fun rejectedReasons(outcomes: List<BlankOutcome>): Map<String, Int> {
        return outcomes
            .filter { it.status == BlankStatus.REJECTED }
            .groupingBy { it.note }
            .eachCount()
    }

    /**
     * 指定状态的条目数。按处置状态直取计数，便于回查拒绝/夹回/默认各有多少条。
     */
    fun countByStatus(outcomes: List<BlankOutcome>, status: BlankStatus): Int {
        return outcomes.count { it.status == status }
    }

    /** 两位修约：占比只需要百分比量级 */
    private fun round2(value: Double): Double {
        return Math.round(value * 100.0) / 100.0
    }
}
