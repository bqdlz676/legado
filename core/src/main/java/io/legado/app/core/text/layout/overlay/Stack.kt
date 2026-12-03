package io.legado.app.core.text.layout.overlay

/**
 * 叠放裁决后的单盒记录：几何原样保留，冲突 / 被压 / 被包含标记逐条留痕。
 *
 * @property box 原盒；空盒不进本序列。
 * @property z 整数层号（[ZOrder.of]）。
 * @property sameLayerClash 同层与另一盒交叠：同层互盖属真冲突，需上层排队或拆开。
 * @property occluded 跨层被更高层压住；被压方留痕，便于回查哪条标注看不清。
 * @property contained 被另一盒完整包含。
 */
data class StackedBox(
    val box: Box,
    val z: Int,
    val sameLayerClash: Boolean,
    val occluded: Boolean,
    val contained: Boolean,
)

/**
 * 叠放结果：有序盒序列 + 各类冲突计数 + 交叠面积快照。
 *
 * @property ordered 按层号升序稳定排列的有效盒；空盒已剔除，不计入本序列。
 * @property clashCount 同层交叠关系条数（一条交叠计一次，双向不双计）。
 * @property occludedCount 跨层被压关系条数。
 * @property occludedBoxCount 至少被压过一次的去重盒数。
 * @property containedCount 被完整包含的盒数。
 * @property maxOverlapArea 单对盒最大交叠面积。
 * @property totalOverlapArea 全部交叠对面积合计。
 * @property dense 交叠总面积超可注入上限：版面过密，需上层减注 / 缩注。
 */
data class StackResult(
    val ordered: List<StackedBox>,
    val clashCount: Int,
    val occludedCount: Int,
    val occludedBoxCount: Int,
    val containedCount: Int,
    val maxOverlapArea: Float,
    val totalOverlapArea: Float,
    val dense: Boolean,
) {

    companion object {

        /** 空结果：序列与计数全零；空输入直返，避免 0 被误读成有标注。 */
        val Empty: StackResult = StackResult(
            ordered = emptyList(),
            clashCount = 0,
            occludedCount = 0,
            occludedBoxCount = 0,
            containedCount = 0,
            maxOverlapArea = 0f,
            totalOverlapArea = 0f,
            dense = false,
        )
    }
}

/**
 * 叠放器：按层号升序稳定排队，逐对判交叠、上下、包含与密度；不绘制、不改坐标。
 *
 * 〔上下口径〕跨层交叠以层号为准：号小者在下被压，号大者在上压住对方；同层交叠不判
 * 上下，直接标真冲突。〔稳定口径〕同层同序保持入参先后，裁决不随集合遍历序漂移。
 */
object Stack {

    /** 默认可注入交叠面积上限（平方格）；上层可按版心大小覆盖。 */
    const val DEFAULT_MAX_OVERLAP_AREA: Float = 10_000f

    /**
     * 批量叠放裁决。
     *
     * @param boxes 输入盒序列；空盒不参与叠放，仅留待统计层计数。
     * @param maxOverlapArea 交叠总面积上限；合计超过即标 [StackResult.dense]。
     */
    fun stack(boxes: List<Box>, maxOverlapArea: Float = DEFAULT_MAX_OVERLAP_AREA): StackResult {
        val valid = boxes.filterNot { it.isEmpty }
        if (valid.isEmpty()) return StackResult.Empty

        // 层号升序；同层保持入参次序（sortedWith 稳定）。
        val ordered = valid.sortedWith(compareBy { ZOrder.of(it.layer) })
        val flags = ordered.map {
            Acc(
                box = it,
                z = ZOrder.of(it.layer),
                clash = false,
                occluded = false,
                contained = false,
            )
        }

        var clashCount = 0
        var occludedCount = 0
        var containedCount = 0
        var maxArea = 0f
        var totalArea = 0f

        for (i in flags.indices) {
            val a = flags[i]
            for (j in i + 1 until flags.size) {
                val b = flags[j]
                val area = a.box.intersectArea(b.box)
                if (area <= 0f) continue

                totalArea += area
                if (area > maxArea) maxArea = area

                if (a.box.layer == b.box.layer) {
                    // 同层互盖：真冲突，双方都留 clash 痕，交叠关系计一条。
                    a.clash = true
                    b.clash = true
                    clashCount += 1
                } else {
                    // 已按层号升序：a 在下被压，b 在上。
                    a.occluded = true
                    occludedCount += 1
                }

                when {
                    a.box.contains(b.box) -> { b.contained = true; containedCount += 1 }
                    b.box.contains(a.box) -> { a.contained = true; containedCount += 1 }
                }
            }
        }

        val orderedRecords = flags.map {
            StackedBox(
                box = it.box,
                z = it.z,
                sameLayerClash = it.clash,
                occluded = it.occluded,
                contained = it.contained,
            )
        }
        return StackResult(
            ordered = orderedRecords,
            clashCount = clashCount,
            occludedCount = occludedCount,
            occludedBoxCount = orderedRecords.count { it.occluded },
            containedCount = containedCount,
            maxOverlapArea = maxArea,
            totalOverlapArea = totalArea,
            dense = totalArea > maxOverlapArea,
        )
    }

    /** 裁决过程中的可变标记；产出后落成只读 [StackedBox]。 */
    private class Acc(
        val box: Box,
        val z: Int,
        var clash: Boolean,
        var occluded: Boolean,
        var contained: Boolean,
    )
}
