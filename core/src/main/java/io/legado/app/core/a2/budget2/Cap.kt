package io.legado.app.core.a2.budget2

/**
 * 在册条目：键、估算字节、淘汰权重。
 * weight 是淘汰优先级：越大越适合最先让出名额，由调用方按重建代价标定。
 */
data class CapEntry(val key: String, val sizeBytes: Long, val weight: Int)

/**
 * 准入回执：是否准入、本次淘汰的键清单、剩余字节余量、剩余条目名额。
 *
 * 为什么把淘汰清单带回执：上层要知道这次准入挤掉了谁，便于回写冷存储或对账；
 * 只回一个布尔值会让被淘汰条目无声丢失。
 */
data class CapResult(
    val admitted: Boolean,
    val trimmed: List<String>,
    val freeBytes: Long,
    val freeEntries: Int,
)

/**
 * 资源上限：内存字节数与条目数双上限，超上限按权重淘汰，标 trimmed。
 *
 * 上限 ≤0 判 invalid：回落默认档位，不放行新条目；配置错误计 invalid 留痕，
 * 不能让上限失效的缓存按无界运行。
 *
 * 为什么双上限都要闸：只看字节会让海量小条目撑爆条目表与遍历成本；
 * 只看条目数会让少数大条目吃满内存；两路任一触顶都要淘汰。
 */
class Cap(
    maxBytes: Long,
    maxEntries: Int,
) {

    /** 上限闸是否失效：字节上限或条目上限非正，都按 invalid 处理。 */
    val invalid: Boolean = maxBytes <= 0 || maxEntries <= 0

    private val effectiveBytes: Long = if (invalid) DEFAULT_MAX_BYTES else maxBytes
    private val effectiveEntries: Int = if (invalid) DEFAULT_MAX_ENTRIES else maxEntries

    private val store = LinkedHashMap<String, CapEntry>()
    private var currentBytes = 0L
    private var trimmed = 0L
    private var invalidAdmits = 0L

    /** 当前在册条目数；invalid 下恒 0。 */
    fun size(): Int = if (invalid) 0 else store.size

    /** 当前在册估算字节总量。 */
    fun currentBytes(): Long = currentBytes

    /**
     * 申请准入一条目。
     * 同键覆写先扣旧账；字节或条目名额任一触顶，按权重从高到低淘汰直到达腾出位置，
     * 腾出后仍放不下（条目本身超过整条上限）则不准入，已淘汰的条目留痕在回执里。
     */
    fun admit(key: String, sizeBytes: Long, weight: Int): CapResult {
        if (invalid) {
            invalidAdmits++
            return CapResult(admitted = false, trimmed = emptyList(), freeBytes = 0L, freeEntries = 0)
        }
        val boundedSize = sizeBytes.coerceAtLeast(0L)
        store.remove(key)?.let { currentBytes -= it.sizeBytes }

        val trimmedNow = mutableListOf<String>()
        while (store.isNotEmpty() &&
            (store.size >= effectiveEntries || currentBytes + boundedSize > effectiveBytes)
        ) {
            val victim = pickVictim()
            store.remove(victim.key)
            currentBytes -= victim.sizeBytes
            trimmedNow.add(victim.key)
            trimmed++
        }

        val fits = store.size < effectiveEntries && currentBytes + boundedSize <= effectiveBytes
        if (fits) {
            store[key] = CapEntry(key, boundedSize, weight)
            currentBytes += boundedSize
        }
        return CapResult(
            admitted = fits,
            trimmed = trimmedNow,
            freeBytes = effectiveBytes - currentBytes,
            freeEntries = effectiveEntries - store.size,
        )
    }

    /**
     * 选下一个淘汰条目：权重最高者先踢。
     * 同权重按插入序先入先出：避免同权条目在反复准入时互相顶替、抖动淘汰序。
     */
    private fun pickVictim(): CapEntry {
        var best: CapEntry? = null
        for (entry in store.values) {
            if (best == null || entry.weight > best.weight) best = entry
        }
        return best!!
    }

    /** 取预算侧计数只读快照；估算与未知计数归 Estimator 侧，此处归零。 */
    fun snapshot(): BudgetStats = BudgetStats(
        estimates = 0L,
        trimmed = trimmed,
        unknown = 0L,
        invalid = if (invalid) invalidAdmits else 0L,
        totalBytes = currentBytes,
    )

    companion object {
        /** invalid 回落默认档位：4 MiB、256 条；默认只兜底配置错误，不代表最优档位。 */
        const val DEFAULT_MAX_BYTES: Long = 4L * 1024 * 1024
        const val DEFAULT_MAX_ENTRIES: Int = 256
    }
}
