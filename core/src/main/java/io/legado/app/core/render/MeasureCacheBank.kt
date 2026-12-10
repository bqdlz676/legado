package io.legado.app.core.render

/**
 * 排版度量结果缓存银行（内存态、非线程安全；零 Android / ui 依赖）。
 *
 * 〔职责〕按 [MeasureKey] 寄存 / 取回逐字落点，维护命中 / 未命中 / LRU 淘汰 / 显式失效
 * 计数；规格哈希与文本版本号装订进键，旧键天然失效，同章同页新版本入库时修剪旧版本条目。
 * 本件不读平台时钟（访问次序用单调序号加盖）、不碰磁盘、不持有 Bitmap；稀疏数组与位图
 * 寄存归接线层。线程并发由调用方串行化，本件内部不加锁。
 *
 * 〔失效口径〕
 * - 规格变更：键内 [MeasureKey.fontSpecHash] / [MeasureKey.layoutSpecHash] 不一致即不同键，
 *   查询自然落 [CacheQueryResult.Miss]，不改写旧条目。
 * - 文本版本抬升：入库同章同页新条目时，旧版本 / 旧规格条目逐条修剪，计入 stalePruned。
 * - 章节失效：[invalidateChapter] 整章移除，计入 invalidated。
 * - 容量回收：条目数超容量按访问序号最旧优先淘汰，计入 evictedLru。
 *
 * 〔与既有件边界·不并存两套实现〕
 * - 章级「留哪几章、先丢哪章」的 LRU + 保护窗口决策归 `core/cache/ChapterCacheEvictor`；
 *   本件只在单章页粒度上寄存度量条目，不裁决章节去留。
 * - 单字宽度度量值缓存归 `core/compute/GlyphMetricsCache`（键 = 字体 + 字号 + 字符）；本件
 *   寄存分页后的逐字落点坐标（列 / x / y），不重复算单字宽度。
 * - 整页排版结果的键构造 / 命中原因 / 淘汰次序规则归 `core/compute/LayoutCacheContract`；
 *   本件是该规则之下的页级条目寄存与计数落地，不重复出指纹与淘汰次序裁决。
 */
class MeasureCacheBank(
    private val capacity: Int = MeasureCacheBankThresholds.DEFAULT_CAPACITY,
) {
    private val entries = LinkedHashMap<MeasureKey, MeasureEntry>()
    private var accessSeq: Long = 0L
    private var hits: Long = 0L
    private var misses: Long = 0L
    private var evictedLru: Long = 0L
    private var invalidated: Long = 0L

    /** 容量合法性：构造期不抛裸异常，非法容量在取 / 存入口落 [CacheRejectReason.CAPACITY_INVALID]。 */
    private val capacityValid: Boolean =
        capacity in 1..MeasureCacheBankThresholds.MAX_CAPACITY

    /**
     * 查询一条度量结果；命中加盖访问序号并回条目，未命中计 miss。
     */
    fun obtain(key: MeasureKey): CacheQueryResult {
        if (!capacityValid) {
            return CacheQueryResult.Rejected(
                "容量=$capacity 越出 1..${MeasureCacheBankThresholds.MAX_CAPACITY} 区间；" +
                    "须上层回传合法容量",
                CacheRejectReason.CAPACITY_INVALID,
            )
        }
        keyViolation(key)?.let { (reason, code) ->
            return CacheQueryResult.Rejected(reason, code)
        }
        val existing = entries[key]
        return if (existing == null) {
            misses += 1
            CacheQueryResult.Miss(key, snapshot())
        } else {
            hits += 1
            accessSeq += 1
            val refreshed = existing.copy(accessSeq = accessSeq)
            entries[key] = refreshed
            CacheQueryResult.Hit(refreshed, snapshot())
        }
    }

    /**
     * 入库一条度量结果；先修剪同章同页旧版本 / 旧规格条目，再按容量 LRU 淘汰。
     */
    fun store(key: MeasureKey, placements: List<CharPlacement>): CacheStoreResult {
        if (!capacityValid) {
            return CacheStoreResult.Rejected(
                "容量=$capacity 越出 1..${MeasureCacheBankThresholds.MAX_CAPACITY} 区间；" +
                    "须上层回传合法容量",
                CacheRejectReason.CAPACITY_INVALID,
            )
        }
        keyViolation(key)?.let { (reason, code) ->
            return CacheStoreResult.Rejected(reason, code)
        }
        validatePlacements(placements)?.let { return it }

        val stalePruned = pruneStale(key)

        accessSeq += 1
        val entry = MeasureEntry(key, placements, accessSeq)
        entries[key] = entry

        val evicted = evictLruIfNeeded()
        return CacheStoreResult.Stored(
            entry = entry,
            evictedLru = evicted,
            stalePruned = stalePruned,
            stats = snapshot(),
        )
    }

    /**
     * 整章失效：移除该章全部条目，返回移除条数。
     */
    fun invalidateChapter(chapterId: String): Int {
        if (chapterId.isBlank()) return 0
        val removed = entries.keys.count { it.chapterId == chapterId }
        entries.keys.removeAll { it.chapterId == chapterId }
        invalidated += removed.toLong()
        return removed
    }

    /**
     * 规格失效：移除字号 / 版面规格哈希与当前口径不一致的条目，返回移除条数。
     */
    fun invalidateSpec(fontSpecHash: Int, layoutSpecHash: Int): Int {
        val removed = entries.keys.count {
            it.fontSpecHash != fontSpecHash || it.layoutSpecHash != layoutSpecHash
        }
        entries.keys.removeAll {
            it.fontSpecHash != fontSpecHash || it.layoutSpecHash != layoutSpecHash
        }
        invalidated += removed.toLong()
        return removed
    }

    /** 当前统计快照。 */
    fun snapshot(): CacheStats = CacheStats(
        hits = hits,
        misses = misses,
        evictedLru = evictedLru,
        invalidated = invalidated,
        storedSize = entries.size,
        capacity = capacity,
    )

    /** 修剪同章同页、文本版本或规格哈希不一致的旧条目。 */
    private fun pruneStale(key: MeasureKey): Int {
        val stale = entries.keys.filter {
            it.chapterId == key.chapterId &&
                it.pageIndex == key.pageIndex &&
                (it.textVersion != key.textVersion ||
                    it.fontSpecHash != key.fontSpecHash ||
                    it.layoutSpecHash != key.layoutSpecHash)
        }
        stale.forEach { entries.remove(it) }
        invalidated += stale.size.toLong()
        return stale.size
    }

    /** 超容量按访问序号最旧优先淘汰，返回本批淘汰条数。 */
    private fun evictLruIfNeeded(): Int {
        var evicted = 0
        while (entries.size > capacity) {
            val victim = entries.values.minByOrNull { it.accessSeq } ?: break
            entries.remove(victim.key)
            evicted += 1
        }
        evictedLru += evicted.toLong()
        return evicted
    }

    private fun keyViolation(key: MeasureKey): Pair<String, CacheRejectReason>? {
        if (key.chapterId.trim().length < MeasureCacheBankThresholds.CHAPTER_ID_MIN_LENGTH) {
            return "章节 id 为空白：键缺归属，须上层回传归一后的章节标识" to
                CacheRejectReason.KEY_BLANK_CHAPTER
        }
        if (key.pageIndex < 0) {
            return "页序号为 ${key.pageIndex}（负）：页序非法，须上层回传 ≥ 0 的页序号" to
                CacheRejectReason.KEY_NEGATIVE_PAGE
        }
        if (key.textVersion < 0) {
            return "文本版本号为 ${key.textVersion}（负）：版本口径倒挂，须上层回传 ≥ 0 的版本号" to
                CacheRejectReason.KEY_NEGATIVE_VERSION
        }
        return null
    }

    private fun validatePlacements(placements: List<CharPlacement>): CacheStoreResult.Rejected? {
        if (placements.size > MeasureCacheBankThresholds.MAX_PLACEMENTS) {
            return CacheStoreResult.Rejected(
                "单页落点 ${placements.size} 超上限 " +
                    "${MeasureCacheBankThresholds.MAX_PLACEMENTS}；须上层拆页后再寄存",
                CacheRejectReason.PLACEMENT_LIMIT_EXCEEDED,
            )
        }
        for (placement in placements) {
            if (placement.column < 0 ||
                !placement.xCells.isFinite() ||
                !placement.yCells.isFinite()
            ) {
                return CacheStoreResult.Rejected(
                    "落点列=${placement.column}, x=${placement.xCells}, y=${placement.yCells} " +
                        "非法：列序号须 ≥ 0，坐标须为有限值",
                    CacheRejectReason.PLACEMENT_COORD_INVALID,
                )
            }
        }
        return null
    }
}
