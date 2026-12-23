package io.legado.app.model.contentgate

import io.legado.app.model.ContentGate

/**
 * 复核队列纯集合运算（R62）。
 *
 * 只做 `List<ContentGate.ReviewEntry>` 的不可变变换，不触碰 CacheManager / appDb /
 * Android 运行时，便于纯 JVM 单测；持久化读写由 [ContentGate] 收口。
 */
internal object ReviewQueueOps {

    /**
     * 入账一条复核记录。
     * - 同 recordKey 的待复核条目：刷新为新证据（时刻以新证据为准）；
     * - 同 recordKey 的已处置条目：保留原处置结果，不被新 Review 复活；
     * - 超出 [max] 条时按捕获时刻最旧的先淘汰。
     */
    fun upsert(
        queue: List<ContentGate.ReviewEntry>,
        entry: ContentGate.ReviewEntry,
        max: Int,
    ): List<ContentGate.ReviewEntry> {
        val existing = queue.firstOrNull { it.recordKey == entry.recordKey }
        val base = if (existing != null && existing.disposition != ContentGate.REVIEW_PENDING) {
            queue.filterNot { it.recordKey == entry.recordKey } + existing
        } else {
            queue.filterNot { it.recordKey == entry.recordKey } + entry
        }
        return cap(base, max)
    }

    /** 处置一条记录；recordKey 不存在时原样返回。 */
    fun resolve(
        queue: List<ContentGate.ReviewEntry>,
        recordKey: String,
        disposition: String,
        resolvedAt: Long,
        note: String?,
    ): List<ContentGate.ReviewEntry> = queue.map { entry ->
        if (entry.recordKey != recordKey) {
            entry
        } else {
            entry.copy(
                disposition = disposition,
                resolvedAt = resolvedAt,
                resolvedNote = note,
            )
        }
    }

    /** 保留最近 [max] 条；超出时淘汰捕获时刻最旧的记录。 */
    private fun cap(queue: List<ContentGate.ReviewEntry>, max: Int): List<ContentGate.ReviewEntry> {
        if (queue.size <= max) return queue
        return queue.sortedByDescending { it.capturedAt }.take(max)
    }
}
