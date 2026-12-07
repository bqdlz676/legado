package io.legado.app.core.notifyqueue.queueitem

/**
 * 队列准备入口：校验 → 同键去重保最新 → 剔出取消标记条目 → 复合排序。纯函数，不改入参。
 *
 * 〔口径〕
 * 1. 去重按 [QueueItem.key] 保最新：issuedMs 大者覆盖；issuedMs 相同保后到者（到达次序即表序）；
 * 2. 取消标记不参与去重覆盖：先按键合并出最新态，最新态若已取消则剔出活动队列并计数；
 * 3. 空白 key 整版拒绝；空表出空输入边界态；
 * 4. 排序口径见 [QueueOrder]；纯函数：不联网、不读时钟、不持随机源。
 */
object QueueDedupe {

    /** 空输入留痕占位键；与真实 key 命名空间隔离，避免空态留痕撞真实标识。 */
    internal const val EMPTY_KEY: String = "__empty__"

    /**
     * 跑一轮队列准备。
     *
     * @param items 条目清单；顺序即到达顺序
     * @return 封闭结果：[QueueResult.Prepared] 正常态，[QueueResult.InvalidKey] / [QueueResult.EmptyInput] 边界态
     */
    fun prepare(items: List<QueueItem>): QueueResult {
        if (items.isEmpty()) {
            return QueueResult.EmptyInput(
                trace = listOf(
                    QueueTraceEntry(EMPTY_KEY, QueueReason.EMPTY_INPUT, "条目为空，提醒队列无内容可排"),
                ),
            )
        }

        val badKeys = items.filter { it.key.isBlank() }.map { it.key }
        if (badKeys.isNotEmpty()) {
            return QueueResult.InvalidKey(
                badKeys = badKeys,
                reason = "存在空白条目 key，无法去重与回源；请接线层补齐标识后再入队",
            )
        }

        // LinkedHashMap 保到达次序；平票保后到者由覆盖方向自然带出。
        val latest = LinkedHashMap<String, QueueItem>()
        val duplicateKeys = mutableSetOf<String>()
        for (item in items) {
            val prev = latest[item.key]
            if (prev != null) duplicateKeys += item.key
            latest[item.key] = when {
                prev == null -> item
                item.issuedMs > prev.issuedMs -> item // 新入队时间更新，覆盖旧态
                item.issuedMs == prev.issuedMs -> item // 同刻平票：保后到者（表序靠后者）
                else -> prev
            }
        }

        val trace = mutableListOf<QueueTraceEntry>()
        val active = mutableListOf<QueueItem>()
        var canceledCount = 0
        for ((key, item) in latest) {
            if (item.canceled) {
                canceledCount += 1
                trace.add(QueueTraceEntry(key, QueueReason.CANCELED, "条目已取消标记，剔出活动队列"))
            } else {
                active += item
                trace.add(QueueTraceEntry(key, QueueReason.KEPT, "条目保留入活动队列"))
            }
        }

        // 去重留痕只落在真有重复的键上；计数 = 原始条数 - 合并后键数。
        val dedupedCount = items.size - latest.size
        for (key in duplicateKeys) {
            trace.add(QueueTraceEntry(key, QueueReason.DEDUPED, "同键重复条目去重，保留最新一条"))
        }

        return QueueResult.Prepared(
            items = QueueOrder.sort(active),
            dedupedCount = dedupedCount,
            canceledCount = canceledCount,
            trace = trace.toList(),
        )
    }
}
