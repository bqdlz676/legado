package io.legado.app.core.text.layout.plateref

/**
 * 图版引用全链路只读快照：图版数、引用数、各标记次数、平均与最大每图版引用数、悬空 id 数。
 *
 * 〔口径〕计数随登记、绑定、互跳现场同步累加，事后不回扫绑定表反推；快照只读，不回写索引。
 *
 * @property plateCount 登记图版条数（含 invalid / assumed，去重前口径）。
 * @property refCount 登记引用条数（含 invalid / dangling）。
 * @property invalidCount 坏图版 + 坏引用条数。
 * @property assumedCount 种类兜底图版条数。
 * @property clampedCount 偏移被钳引用条数。
 * @property danglingCount 悬空绑定条数。
 * @property orphanPlateCount 无引用图版条数。
 * @property duplicateCount 重复绑定条数。
 * @property missCount jump 未命中次数。
 * @property nearestCount back 就近命中次数。
 * @property futureOnlyCount back 全晚兜底次数。
 * @property avgRefsPerPlate 平均每图版引用数；无图版记 0.0。
 * @property maxRefsPerPlate 单图版最大引用数。
 * @property danglingPlateIdCount 悬空引用涉及的不同 plateId 数。
 */
data class PlateRefStats(
    val plateCount: Int,
    val refCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val danglingCount: Int,
    val orphanPlateCount: Int,
    val duplicateCount: Int,
    val missCount: Int,
    val nearestCount: Int,
    val futureOnlyCount: Int,
    val avgRefsPerPlate: Double,
    val maxRefsPerPlate: Int,
    val danglingPlateIdCount: Int,
) {

    companion object {
        /** 空统计：全零、平均 0.0，不抛空指针。 */
        val Empty: PlateRefStats = PlateRefStats(
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0.0, 0, 0,
        )
    }
}

/**
 * 统计累加器：建图版、登引用、出绑定、记互跳各记一笔，收尾一次 [build] 出快照。
 *
 * 为什么单独成器：降级标记必须随现场落账，事后再扫结果串反推会漏掉
 * 未命中的 miss 与全晚兜底的 futureOnly 分支。
 */
class PlateRefStatsBuilder {

    private var plateCount = 0
    private var refCount = 0
    private var invalidCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var danglingCount = 0
    private var orphanPlateCount = 0
    private var duplicateCount = 0
    private var missCount = 0
    private var nearestCount = 0
    private var futureOnlyCount = 0
    private val danglingIds = HashSet<String>()
    private val refsPerPlate = HashMap<String, Int>()

    /** 登记一条图版：记总数与 invalid / assumed 分类。 */
    fun record(plate: Plate) {
        plateCount += 1
        if (plate.invalid) invalidCount += 1
        if (plate.assumed) assumedCount += 1
    }

    /** 登记一条引用：记总数与 invalid / clamped 分类。 */
    fun record(ref: Ref) {
        refCount += 1
        if (ref.invalid) invalidCount += 1
        if (ref.clamped) clampedCount += 1
    }

    /** 登记一批绑定：记悬空、孤儿、重复与各图版引用分布。 */
    fun recordBind(result: BindResult) {
        for (binding in result.bindings) {
            if (binding.dangling) {
                danglingCount += 1
                danglingIds.add(binding.ref.plateId)
            } else {
                val id = binding.ref.plateId
                refsPerPlate[id] = (refsPerPlate[id] ?: 0) + 1
            }
            if (binding.duplicate) duplicateCount += 1
        }
        orphanPlateCount += result.orphanPlates.size
    }

    /** 记一次 jump 结果：未命中即 miss。 */
    fun recordJump(miss: Boolean) {
        if (miss) missCount += 1
    }

    /** 记一次 back 结果：就近命中与全晚兜底分别落账。 */
    fun recordBack(nearest: Boolean, futureOnly: Boolean) {
        if (nearest) nearestCount += 1
        if (futureOnly) futureOnlyCount += 1
    }

    /** 出只读快照；平均引用数 = 引用数 / 图版数，无图版记 0.0。 */
    fun build(): PlateRefStats {
        val maxRefs = refsPerPlate.values.maxOrNull() ?: 0
        val avg = if (plateCount == 0) 0.0 else refCount.toDouble() / plateCount
        return PlateRefStats(
            plateCount = plateCount,
            refCount = refCount,
            invalidCount = invalidCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            danglingCount = danglingCount,
            orphanPlateCount = orphanPlateCount,
            duplicateCount = duplicateCount,
            missCount = missCount,
            nearestCount = nearestCount,
            futureOnlyCount = futureOnlyCount,
            avgRefsPerPlate = avg,
            maxRefsPerPlate = maxRefs,
            danglingPlateIdCount = danglingIds.size,
        )
    }
}
