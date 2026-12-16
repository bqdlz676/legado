package io.legado.app.core.text.layout.dirtyrange

/**
 * 缓存键作废结果：去重后的作废键集与计数；[noKeys] 表示受影响页没有任何缓存键；
 * [mostlyInvalid] 表示作废键超过缓存总量一半。
 */
data class InvalidateResult(
    val keys: Set<String>,
    val invalidatedCount: Int,
    val noKeys: Boolean,
    val mostlyInvalid: Boolean,
)

/**
 * 由受影响区间推作废缓存键：区间内每页挂的缓存键（页码 + 版本）全部列入作废集，
 * 跨段重复出现的键只计一次。
 *
 * 〔口径〕总量 = 分页表全部缓存键去重后计数；作废键 > 总量一半标 [mostlyInvalid]——
 * 这次改动影响面过大，逐页作废不如直接整本重建，交由上层选重建路径。
 * 〔空键口径〕受影响页存在但键表全空，标 [noKeys]；无受影响段时不算空键事故。
 */
object Invalidate {

    /** 作废键占总量比例超此阈值即判影响面过大。 */
    const val MOSTLY_RATIO = 0.5

    /**
     * @param ranges 合并后的受影响区间。
     * @param cacheKeysPerPage 页号 → 该页缓存键集合。
     * @param stats 可选计数句柄；空键 / 过半口径在此记账。
     */
    fun invalidate(
        ranges: List<AffectedRange>,
        cacheKeysPerPage: Map<Int, Set<String>>,
        stats: DirtyStats? = null,
    ): InvalidateResult {
        val touched = mutableSetOf<Int>()
        for (r in ranges) {
            for (p in r.pageIndices) touched += p
        }

        val totalKeys = cacheKeysPerPage.values.flatten().toSet()
        val victim = mutableSetOf<String>()
        for (p in touched) {
            val keys = cacheKeysPerPage[p].orEmpty()
            victim += keys
        }

        val noKeys = touched.isNotEmpty() && victim.isEmpty()
        if (noKeys) stats?.recordNoKeys()

        val mostlyInvalid = totalKeys.isNotEmpty() &&
            victim.size > totalKeys.size * MOSTLY_RATIO
        if (mostlyInvalid) stats?.recordMostlyInvalid()

        stats?.recordInvalidatedKeys(victim.size)
        return InvalidateResult(
            keys = victim,
            invalidatedCount = victim.size,
            noKeys = noKeys,
            mostlyInvalid = mostlyInvalid,
        )
    }
}
