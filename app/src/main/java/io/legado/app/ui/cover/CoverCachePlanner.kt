package io.legado.app.ui.cover

/**
 * 封面缓存命中与失效判定纯函数规划器（功能内核，零 android / androidx import）。
 *
 * 裁决输入四元组：缓存条目列表 [List]<[CoverCacheEntry]>、容量 [Int]、当前毫秒 [Long]、
 * 请求键 [String]；输出封闭的 [CoverCacheDecision]。不做 IO、不联网、不读系统时钟、
 * 不起线程、不持有界面类型；同输入两次裁决逐项一致，不就地改动入参。
 *
 * 判定顺序（确定序，闸闸相扣，前闸不过不进后闸）：
 * 1. 容量为 0 → 拒绝，一条都容纳不下；
 * 2. 容量为负 → 拒绝，负数不是合法容量口径；
 * 3. 同键重复存入 → 拒绝，快照内一键两现，不静默合并；
 * 4. 逐条校验：键空白 / 过期时间缺失 / 访问次数为负 / 超访问次数上限 → 拒绝；
 * 5. 命中既有条目且未过期 → [CoverCacheDecision.Hit] 直接复用；
 * 6. 未命中或命中已过期 → [CoverCacheDecision.Miss]，先列待清过期项，再按 LRU 序
 *    为回填预留空位。
 *
 * 淘汰口径：过期即失效（带时点且时点 ≤ 当前毫秒）；回填超容时按最久未用序淘汰，时序并列
 * 按键字典序兜底；容量未满不淘汰。边界一律走 sealed 出口，禁 `null`、禁默认值兜底、
 * 禁静默降级。
 */
object CoverCachePlanner {

    /**
     * 条目确定序比较器：先按最近使用时序升序（最久未用在前），时序并列按键字典序兜底；
     * 淘汰与清单排序共用同一比较器，保证两处口径一致。
     */
    private val ENTRY_ORDER: Comparator<CoverCacheEntry> = Comparator { a, b ->
        val byTime = a.lastUsedMs.compareTo(b.lastUsedMs)
        if (byTime != 0) byTime else a.key.compareTo(b.key)
    }

    /**
     * 裁决主入口：条目列表 + 容量 + 当前毫秒 + 请求键 → 封闭结论。
     *
     * @param entries 缓存条目快照（不可变；本件不就地改写）
     * @param capacity 缓存容量（条目数）；0 与负值进拒绝分支
     * @param nowMs 当前毫秒（由接线层注入，本件不读时钟）
     * @param key 请求判定的缓存键
     */
    fun plan(
        entries: List<CoverCacheEntry>,
        capacity: Int,
        nowMs: Long,
        key: String,
    ): CoverCacheDecision {
        if (capacity == 0) {
            return reject(
                reason = CoverCacheRejectReason.ZERO_CAPACITY,
                message = "缓存容量为 0：一条都容纳不下，不按空缓存静默兜底",
                entries = entries,
            )
        }
        if (capacity < 0) {
            return reject(
                reason = CoverCacheRejectReason.NEGATIVE_CAPACITY,
                message = "缓存容量为负（$capacity）：负数不是合法容量口径，不静默钳制到下限",
                entries = entries,
            )
        }

        val seen = HashSet<String>()
        for (entry in entries) {
            if (!seen.add(entry.key)) {
                return reject(
                    reason = CoverCacheRejectReason.DUPLICATE_KEY,
                    message = "缓存条目同键重复存入：键「${entry.key}」出现两次；不静默合并，交上层去重后再判",
                    entries = entries,
                )
            }
        }

        for (entry in entries) {
            if (entry.key.isBlank()) {
                return reject(
                    reason = CoverCacheRejectReason.BLANK_KEY,
                    message = "缓存键为空：去空白后为空串，无法定位封面条目",
                    entries = entries,
                )
            }
            if (entry.expires && entry.expireAtMs <= 0L) {
                return reject(
                    reason = CoverCacheRejectReason.MISSING_EXPIRY,
                    message = "过期时间缺失：条目「${entry.key}」声明带失效时点，但失效时点 ≤ 0；不猜默认时点",
                    entries = entries,
                )
            }
            if (entry.accessCount < 0) {
                return reject(
                    reason = CoverCacheRejectReason.NEGATIVE_ACCESS_COUNT,
                    message = "访问次数为负（${entry.accessCount}）：负数不是合法计数口径，不静默归零",
                    entries = entries,
                )
            }
            if (entry.accessCount > CoverCacheLimits.MAX_ACCESS_COUNT) {
                return reject(
                    reason = CoverCacheRejectReason.ACCESS_COUNT_OVER_CAP,
                    message = "访问次数 ${entry.accessCount} 超上限 ${CoverCacheLimits.MAX_ACCESS_COUNT}；不截断不静默降级",
                    entries = entries,
                )
            }
        }

        val matched = entries.firstOrNull { it.key == key }
        if (matched != null && !isExpired(matched, nowMs)) {
            return CoverCacheDecision.Hit(
                entry = matched,
                reason = "命中未过期：键「$key」在缓存内且未到失效时点，直接复用，不改条目次序与计数",
            )
        }

        val expiredOrdered = entries
            .filter { isExpired(it, nowMs) }
            .sortedWith(ENTRY_ORDER)
            .map { it.key }
        val live = entries.filter { !isExpired(it, nowMs) }
        val victims = lruVictims(live, capacity)
        val eviction = if (expiredOrdered.isEmpty() && victims.isEmpty()) {
            CoverCacheEviction.None
        } else {
            CoverCacheEviction.Plan(expiredKeys = expiredOrdered, lruVictimKeys = victims)
        }
        val reason = if (matched != null) {
            "命中条目已过期：键「$key」到点失效，不复用；按淘汰计划清出过期项并为回填预留空位"
        } else {
            "未命中：键「$key」不在缓存；按淘汰计划清出过期项并按最久未用序预留空位"
        }
        return CoverCacheDecision.Miss(
            requestedKey = key,
            eviction = eviction,
            reason = reason,
        )
    }

    /** 条目是否已失效：声明带时点且失效时点 ≤ 当前毫秒；永久有效条目永不判过期。 */
    private fun isExpired(entry: CoverCacheEntry, nowMs: Long): Boolean =
        entry.expires && entry.expireAtMs <= nowMs

    /**
     * 计算 LRU 待逐键：存活条目未达容量返回空表；超容时按最久未用序取足「腾出一个回填位」
     * 的条目数。时序并列按键字典序兜底，不依赖 hash 迭代序。
     */
    private fun lruVictims(live: List<CoverCacheEntry>, capacity: Int): List<String> {
        if (live.size < capacity) return emptyList()
        val excess = live.size - capacity + 1
        return live.sortedWith(ENTRY_ORDER).take(excess).map { it.key }
    }

    /** 拒绝结论装配：原始条目序列只读回带，裁决层不改写、不去重。 */
    private fun reject(
        reason: CoverCacheRejectReason,
        message: String,
        entries: List<CoverCacheEntry>,
    ): CoverCacheDecision.Rejected = CoverCacheDecision.Rejected(
        reason = reason,
        message = message,
        retainedEntries = entries,
    )
}
