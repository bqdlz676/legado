package io.legado.app.core.cache.budget.hits

/**
 * 命中统计累加器（纯函数内核，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：「一次访问记命中还是未命中、窗口内哪几桶还留着、命中率多少」是由
 * 访问事件 + 入参时刻推出的规则判定；本件只出统计快照，不持有缓存实例、不读网络、
 * 不读文件。件内不 import `android.*`、`androidx.*`、`java.io.*`、`java.time.*`、
 * `kotlinx.coroutines.*`，不记日志、不取随机数、不调系统钟。
 *
 * 〔统计口径〕
 * - 累加：命中 / 未命中分别计入累计总数；总数为 0 时命中率返 0.0，不做除零。
 * - 滑动窗口分桶：桶起点由 nowMs 对齐到 bucketMs 整数倍；记录时先剪除起点早于
 *  nowMs - windowMs 的过期桶，再并入当前桶。窗口过期判断只依据入参 nowMs，不读系统钟。
 * - 不可变：每次记录返回新快照，调用方原快照不被改写；同输入两次结果逐序一致。
 */
object HitStatTracker {

    /**
     * 建一份空统计快照；窗口 / 桶长非法时走 [HitVerdict.Rejected]。
     */
    fun create(windowMs: Long, bucketMs: Long): HitVerdict {
        val invalid = validateConfig(windowMs, bucketMs)
        if (invalid != null) return HitVerdict.Rejected(invalid)
        return HitVerdict.Recorded(
            HitSnapshot(
                totalHits = 0L,
                totalMisses = 0L,
                buckets = emptyList(),
                windowMs = windowMs,
                bucketMs = bucketMs,
            ),
        )
    }

    /**
     * 记录一次访问：isHit=true 记命中，false 记未命中；nowMs 为本次访问时刻（毫秒）。
     */
    fun record(prev: HitSnapshot, isHit: Boolean, nowMs: Long): HitVerdict {
        // ① 配置口径：窗口 / 桶长必须为正，桶长不得超窗口。
        val configInvalid = validateConfig(prev.windowMs, prev.bucketMs)
        if (configInvalid != null) return HitVerdict.Rejected(configInvalid)
        // ② 时刻不可为负：负时刻无法对齐分桶，也无法判断窗口过期。
        if (nowMs < 0L) return HitVerdict.Rejected("访问时刻为负：$nowMs")
        // ③ 既有累计数 / 桶内计数不可为负：快照口径失真。
        if (prev.totalHits < 0L || prev.totalMisses < 0L) {
            return HitVerdict.Rejected("既有累计计数为负")
        }
        val badBucket = prev.buckets.firstOrNull { it.hits < 0L || it.misses < 0L }
        if (badBucket != null) {
            return HitVerdict.Rejected("桶 ${badBucket.bucketStartMs} 内计数为负")
        }

        // 窗口下界：起点早于下界的桶整桶过期，剪除时只按 nowMs 推算，不读时钟。
        val windowFloor = nowMs - prev.windowMs
        val kept = prev.buckets.filter { it.bucketStartMs >= windowFloor }

        val bucketStart = (nowMs / prev.bucketMs) * prev.bucketMs
        val nextBuckets = mutableListOf<HitBucket>()
        var matched = false
        for (bucket in kept) {
            if (bucket.bucketStartMs == bucketStart) {
                matched = true
                nextBuckets += if (isHit) {
                    bucket.copy(hits = bucket.hits + 1L)
                } else {
                    bucket.copy(misses = bucket.misses + 1L)
                }
            } else {
                nextBuckets += bucket
            }
        }
        if (!matched) {
            nextBuckets += if (isHit) {
                HitBucket(bucketStartMs = bucketStart, hits = 1L, misses = 0L)
            } else {
                HitBucket(bucketStartMs = bucketStart, hits = 0L, misses = 1L)
            }
        }
        // 桶列表按起点升序回传，保证确定性与可读。
        nextBuckets.sortBy { it.bucketStartMs }

        val nextSnapshot = prev.copy(
            totalHits = prev.totalHits + if (isHit) 1L else 0L,
            totalMisses = prev.totalMisses + if (isHit) 0L else 1L,
            buckets = nextBuckets.toList(),
        )
        return HitVerdict.Recorded(nextSnapshot)
    }

    /**
     * 累计命中率：总数为 0 返 0.0；否则 hits / (hits + misses)。
     */
    fun hitRate(snapshot: HitSnapshot): Double {
        val total = snapshot.totalHits + snapshot.totalMisses
        return if (total == 0L) 0.0 else snapshot.totalHits.toDouble() / total.toDouble()
    }

    /**
     * 窗口内命中率：只看未过期分桶；窗口内总数为 0 返 0.0。过期判断按传入 nowMs。
     */
    fun windowHitRate(snapshot: HitSnapshot, nowMs: Long): Double {
        val windowFloor = nowMs - snapshot.windowMs
        val kept = snapshot.buckets.filter { it.bucketStartMs >= windowFloor }
        val hits = kept.sumOf { it.hits }
        val misses = kept.sumOf { it.misses }
        val total = hits + misses
        return if (total == 0L) 0.0 else hits.toDouble() / total.toDouble()
    }

    /** 配置校验：返回非法原因字符串；合法返 null。单独抽出供 create 与 record 共用。 */
    private fun validateConfig(windowMs: Long, bucketMs: Long): String? {
        if (windowMs <= 0L) return "窗口长度非正：$windowMs"
        if (bucketMs <= 0L) return "桶长非正：$bucketMs"
        if (bucketMs > windowMs) return "桶长 $bucketMs 超窗口 $windowMs"
        return null
    }
}
