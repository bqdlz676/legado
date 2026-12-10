package io.legado.app.core.a2.luojing2

import kotlin.math.abs
import kotlin.math.min

/**
 * 罗经定位画像只读快照。
 *
 * 角度口径：正北 0°、顺时针为正、范围 [0,360)；公差为落角到所属山正中的圆周最短弧。
 *
 * @param locateCount 定位上报总次数
 * @param wrappedCount 角度越界被归一（wrapped）次数
 * @param boundaryCount 落山交界命中（boundary）次数
 * @param edgeCount 扇区交界命中（edge）次数
 * @param invalidCount 扇区分档非法（invalid）次数
 * @param mainSector 出现最多的扇区序号；无记录为 null，平手取序号最小者
 * @param avgTolerance 平均公差（度）；无记录为 0，不做除零
 */
data class LuojingStats(
    val locateCount: Long,
    val wrappedCount: Long,
    val boundaryCount: Long,
    val edgeCount: Long,
    val invalidCount: Long,
    val mainSector: Int?,
    val avgTolerance: Double,
) {

    companion object {
        /** 空基线：计数归零、主扇区空、公差 0，避免下游对 null 快照拆字段。 */
        val Empty: LuojingStats = LuojingStats(0, 0, 0, 0, 0, null, 0.0)
    }
}

/**
 * 罗经定位累加器：山向结果与扇区结果同条到达，就地递增后取快照冻结一帧。
 *
 * 为什么两条结果并成一个 record 入口：山向与扇区是同一角度的两档切分，分开记录
 * 会出现两边次数对不上；同条入账才能保证公差与扇区投票基于同一批观测。
 */
class LuojingStatsRecorder {

    private var locateCount = 0L
    private var wrappedCount = 0L
    private var boundaryCount = 0L
    private var edgeCount = 0L
    private var invalidCount = 0L
    private var toleranceSum = 0.0
    private val sectorVotes = HashMap<Int, Int>()

    /** 上报一对落山 / 分档结果：累计计数、扇区投票与公差。 */
    fun record(mount: MountHit, sector: SectorHit) {
        locateCount++
        if (mount.wrapped) wrappedCount++
        if (mount.boundary) boundaryCount++
        if (sector.edge) edgeCount++
        if (sector.invalid) invalidCount++
        sectorVotes[sector.sector] = sectorVotes.getOrDefault(sector.sector, 0) + 1
        toleranceSum += toleranceToCenter(mount)
    }

    /** 取当前计数只读快照；平均公差按定位次数摊，零记录返 0。 */
    fun snapshot(): LuojingStats {
        val avg = if (locateCount == 0L) 0.0 else toleranceSum / locateCount
        return LuojingStats(
            locateCount = locateCount,
            wrappedCount = wrappedCount,
            boundaryCount = boundaryCount,
            edgeCount = edgeCount,
            invalidCount = invalidCount,
            mainSector = dominantSector(),
            avgTolerance = avg,
        )
    }

    /** 落角到所属山正中的圆周最短弧；山正中即山序 ×15°。 */
    private fun toleranceToCenter(mount: MountHit): Double {
        val center = mount.index * MountTable.MOUNT_SPAN
        val d = abs(mount.angle - center)
        return min(d, 360.0 - d)
    }

    /** 票数最高的扇区；平手取序号最小，保证同输入快照可复现。 */
    private fun dominantSector(): Int? {
        if (sectorVotes.isEmpty()) return null
        return sectorVotes.entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }
                .thenBy { it.key })
            .first().key
    }
}
