package io.legado.app.core.host.tallyblank

/**
 * 空态兜底汇总 Stats：按类别与恢复状态计数，算修复占比并做完整性自检，纯函数。
 * 为什么带完整性自检：兜底链路最容易悄悄产出 NaN 或负面积，
 * 汇总时统一复核一遍，坏结果在统计层就能暴露，而不是流到界面。
 * 适用条件：输入为 Host 产出的 BlankMeasure 列表；空列表返回零值汇总。
 */
data class BlankStats(
    val totalCount: Int,
    val recoveredCount: Int,
    val clampedCount: Int,
    val fallbackCount: Int,
    val repairRatio: Double,
    val countsByKind: Map<BlankKind, Int>,
    val integrityOk: Boolean
)

class TallyblankStats {

    /**
     * 汇总一批兜底结果：按状态与类别分别计数；修复占比 = 压回与回退之和 / 总数；
     * 完整性要求每条结果面积、堆高非负且全部数值有限，任一不满足即判 false。
     */
    fun summarize(measures: List<BlankMeasure>): BlankStats {
        if (measures.isEmpty()) {
            return emptyStats()
        }
        var recovered = 0
        var clamped = 0
        var fallback = 0
        val byKind = mutableMapOf<BlankKind, Int>()
        var integrity = true
        for (m in measures) {
            when (m.status) {
                BlankStatus.RECOVERED -> recovered += 1
                BlankStatus.CLAMPED -> clamped += 1
                BlankStatus.FALLBACK -> fallback += 1
            }
            byKind[m.kind] = (byKind[m.kind] ?: 0) + 1
            if (!isSound(m)) integrity = false
        }
        val repaired = clamped + fallback
        return BlankStats(
            totalCount = measures.size,
            recoveredCount = recovered,
            clampedCount = clamped,
            fallbackCount = fallback,
            repairRatio = repaired.toDouble() / measures.size,
            countsByKind = byKind,
            integrityOk = integrity
        )
    }

    /** 完整性复核：派生量非负，原始与派生数值全部有限。 */
    private fun isSound(m: BlankMeasure): Boolean {
        val finite = listOf(
            m.lengthM, m.widthM, m.angleDeg, m.capacityKg,
            m.floorAreaM2, m.pileHeightM
        ).all { !it.isNaN() && !it.isInfinite() }
        return finite && m.floorAreaM2 >= 0.0 && m.pileHeightM >= 0.0
    }

    /** 空态汇总：全零、完整性记为通过（无样本即无违规）。 */
    private fun emptyStats(): BlankStats {
        return BlankStats(
            totalCount = 0,
            recoveredCount = 0,
            clampedCount = 0,
            fallbackCount = 0,
            repairRatio = 0.0,
            countsByKind = emptyMap(),
            integrityOk = true
        )
    }
}
