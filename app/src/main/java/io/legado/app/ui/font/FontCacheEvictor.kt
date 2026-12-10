package io.legado.app.ui.font

/**
 * 字体缓存淘汰纯函数内核（WB178，零平台依赖，可纯 JVM 单测）。
 *
 * 两件纯函数：
 *  - [touch]：单项命中——计数 +1、刷新时刻；同刻重复命中可配置为幂等不重复计数；
 *  - [evict]：整表评估——超容量时按双键排序排出淘汰名单，回传淘汰后口径与释放字节。
 *
 * 确定性口径：排序键固定为「使用次数升序 → 最后使用时刻升序 → 键名升序」，同输入两次
 * 评估逐序一致，不依赖哈希表迭代序；入参集合在件内复制后操作，不就地改写调用方原表。
 * 本件不 import `android.*`、`androidx.*` 与 `io.legado.app.ui.book.*`。
 */
object FontCacheEvictor {

    /**
     * 单项命中：计数 +1 并把最后使用时刻刷新为 [atMs]。
     *
     * @param entry 待命中的缓存项快照。
     * @param atMs 命中时刻（毫秒）；负数落 [FontCacheRejectReason.NEGATIVE_TIMESTAMP]。
     * @param idempotentSameMoment 同刻幂等开关：true 时若 [atMs] 与项内时刻相同，视为
     *   同一时刻的重复命中，计数不递增、时刻不刷新；false 时每次调用都递增计数。
     * @return [FontCacheTouchResult]；非法输入不抛异常、不返回 null。
     */
    fun touch(
        entry: FontCacheEntry,
        atMs: Long,
        idempotentSameMoment: Boolean = true,
    ): FontCacheTouchResult {
        when {
            entry.key.isBlank() -> return rejectTouch(
                FontCacheRejectReason.EMPTY_KEY,
                "字体键为空白：无法标识缓存项。",
            )
            entry.bytes < 0 -> return rejectTouch(
                FontCacheRejectReason.NEGATIVE_BYTES,
                "项字节数 ${entry.bytes} 为负：字节计数不可为负。",
            )
            atMs < 0 -> return rejectTouch(
                FontCacheRejectReason.NEGATIVE_TIMESTAMP,
                "命中时刻 $atMs 为负：时间戳不可为负。",
            )
        }

        if (idempotentSameMoment && atMs == entry.lastUsedAtMs) {
            return FontCacheTouchResult.FontCacheTouched(entry)
        }

        val nextCount = entry.usageCount + FontCacheDefaults.MIN_USAGE_COUNT
        return FontCacheTouchResult.FontCacheTouched(
            entry.copy(usageCount = nextCount, lastUsedAtMs = atMs),
        )
    }

    /**
     * 整表淘汰评估：先裁决非法输入，再在超容量时按双键序淘汰直到回到阈值内。
     *
     * @param entries 现有缓存项清单；件内复制后排序，不改调用方原表。
     * @param capacityBytes 缓存字节硬上限；≤0 落 [FontCacheRejectReason.CAPACITY_NON_POSITIVE]。
     * @param maxItems 项数上限；<0 或清单项数超过它落 [FontCacheRejectReason.ITEM_LIMIT_EXCEEDED]。
     * @return [FontCacheState]：未超限落 `Idle`，有淘汰落 `Advanced`，非法落 `Rejected`。
     */
    fun evict(
        entries: List<FontCacheEntry>,
        capacityBytes: Long,
        maxItems: Int,
    ): FontCacheState {
        if (capacityBytes <= 0) {
            return reject(
                FontCacheRejectReason.CAPACITY_NON_POSITIVE,
                "缓存容量 $capacityBytes 非正：占用与水位无从比较。",
                offendingKey = null,
                offendingBytes = null,
            )
        }
        if (maxItems < 0) {
            return reject(
                FontCacheRejectReason.ITEM_LIMIT_EXCEEDED,
                "项数上限 $maxItems 为负：上限必须非负。",
                offendingKey = null,
                offendingBytes = null,
            )
        }

        val items = entries.map { it.copy() }

        val blank = items.firstOrNull { it.key.isBlank() }
        if (blank != null) {
            return reject(
                FontCacheRejectReason.EMPTY_KEY,
                "存在空白字体键：无法标识缓存项。",
                blank.key,
                blank.bytes,
            )
        }

        val seen = mutableSetOf<String>()
        val duplicate = items.firstOrNull { !seen.add(it.key) }
        if (duplicate != null) {
            return reject(
                FontCacheRejectReason.DUPLICATE_KEY,
                "字体键「${duplicate.key}」重复：占用合计口径歧义。",
                duplicate.key,
                duplicate.bytes,
            )
        }

        val negativeBytes = items.firstOrNull { it.bytes < 0 }
        if (negativeBytes != null) {
            return reject(
                FontCacheRejectReason.NEGATIVE_BYTES,
                "项字节数 ${negativeBytes.bytes} 为负：字节计数不可为负。",
                negativeBytes.key,
                negativeBytes.bytes,
            )
        }

        val negativeTime = items.firstOrNull { it.lastUsedAtMs < 0 }
        if (negativeTime != null) {
            return reject(
                FontCacheRejectReason.NEGATIVE_TIMESTAMP,
                "项「${negativeTime.key}」时刻 ${negativeTime.lastUsedAtMs} 为负：时间戳不可为负。",
                negativeTime.key,
                negativeTime.bytes,
            )
        }

        if (items.size > maxItems) {
            return reject(
                FontCacheRejectReason.ITEM_LIMIT_EXCEEDED,
                "项数 ${items.size} 已超过上限 $maxItems。",
                offendingKey = null,
                offendingBytes = null,
            )
        }

        var totalBytes = items.sumOf { it.bytes }
        if (totalBytes <= capacityBytes) {
            return FontCacheState.FontCacheIdle
        }

        // 淘汰队列：频次升序 → 时刻升序 → 键名升序兜底；末键保证同输入逐序一致。
        val queue = items
            .sortedWith(compareBy({ it.usageCount }, { it.lastUsedAtMs }, { it.key }))
            .toMutableList()

        val evicted = mutableListOf<String>()
        var released = 0L

        while (totalBytes > capacityBytes && queue.isNotEmpty()) {
            val victim = queue.removeAt(0)
            totalBytes -= victim.bytes
            released += victim.bytes
            evicted += victim.key
        }

        return FontCacheState.FontCacheAdvanced(
            itemCount = queue.size,
            totalBytesAfter = totalBytes,
            evictedKeys = evicted.toList(),
            releasedBytes = released,
        )
    }

    /** 统一构造 touch 拒绝分支：原因与可读说明随结论带回。 */
    private fun rejectTouch(reason: FontCacheRejectReason, detail: String) =
        FontCacheTouchResult.FontCacheTouchRejected(reason, detail)

    /** 统一构造整表拒绝分支：原值原样带回，便于上层定位数据源问题。 */
    private fun reject(
        reason: FontCacheRejectReason,
        detail: String,
        offendingKey: String?,
        offendingBytes: Long?,
    ) = FontCacheState.FontCacheRejected(reason, detail, offendingKey, offendingBytes)
}
