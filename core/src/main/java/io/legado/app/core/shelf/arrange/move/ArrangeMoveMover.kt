package io.legado.app.core.shelf.arrange.move

/**
 * 批量移动分组门面（纯 JVM，零平台 / 协程 / IO / 日志 / 随机 / 系统钟依赖）。
 *
 * 口径顺序：目标组规范化 → 架上建桶与 id 索引 → 按请求逐条判定（找不到 / 本就在目标组 / 跨组移走）
 * → 移空源组壳剔除 → 出计数与留痕。输入列表本身不被改写（纯函数）。
 */
object ArrangeMoveMover {

    /** 文本空白连续段：半角空白与全角空格一并折叠，与归并 / 排序包口径保持一致。 */
    private val WHITESPACE_RUN = Regex("[\\s\\u3000]+")

    /**
     * 规范化分组名：全角空格转半角 → 去首尾空白 → 内部连续空白压单空格；全空回落兜底名。
     * 纯函数：同一原文两次规范化逐位一致，不依赖 Locale / 系统钟。
     */
    fun normalizeGroup(raw: String?): String {
        val halfWidth = raw?.replace('　', ' ').orEmpty()
        val collapsed = halfWidth.trim()
            .split(WHITESPACE_RUN)
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        return collapsed.ifEmpty { ArrangeMoveConstants.FALLBACK_GROUP_NAME }
    }

    /**
     * 批量跨组移动。
     *
     * @param books 架上现有书籍快照；次序即组内原始次序。
     * @param targetGroup 目标组名原文；空白回落兜底名。
     * @param bookIds 请求移动的条目 id 序列；按请求先后逐条判定，重复请求天然幂等。
     * @param nowMs 快照时间戳（毫秒，历元由外层定义）；本件不读 currentTimeMillis。
     * @return 移动报告：全量分组 + 三类计数 + 新建标记 + 逐条留痕 + 快照时间。
     */
    fun move(
        books: List<ArrangeMoveBook>,
        targetGroup: String,
        bookIds: List<String>,
        nowMs: Long,
    ): ArrangeMoveReport {
        val targetNorm = normalizeGroup(targetGroup)

        // 建桶与索引：规范化源组名保首现序；id 索引只记首现条目，重复 id 以后条不覆盖定位。
        val buckets = LinkedHashMap<String, MutableList<ArrangeMoveBook>>()
        val index = mutableMapOf<String, ArrangeMoveBook>()
        val bookGroup = mutableMapOf<String, String>()
        for (book in books) {
            val norm = normalizeGroup(book.currentGroup)
            buckets.getOrPut(norm) { mutableListOf() }.add(book)
            if (!index.containsKey(book.id)) {
                index[book.id] = book
                bookGroup[book.id] = norm
            }
        }

        val targetExisted = buckets.containsKey(targetNorm)
        var targetCreated = false
        val traces = mutableListOf<ArrangeMoveTrace>()
        var movedCount = 0
        var alreadyCount = 0
        var notFoundCount = 0

        for (requestId in bookIds) {
            val book = index[requestId]
            if (book == null) {
                // 落空闸：请求 id 架上找不到，不造空壳条目；留痕便于上层核对错 id。
                notFoundCount++
                traces.add(ArrangeMoveTrace(requestId, ArrangeMoveOutcome.NOT_FOUND, "", targetNorm))
                continue
            }

            val fromNorm = bookGroup.getValue(requestId)
            if (fromNorm == targetNorm) {
                // 幂等命中：本就在目标组，不再摘除追加；重复调用 / 同批重复请求都不重复计 moved。
                alreadyCount++
                traces.add(ArrangeMoveTrace(requestId, ArrangeMoveOutcome.ALREADY_IN_TARGET, fromNorm, targetNorm))
                continue
            }

            // 跨组移走：源组按身份摘除，目标组不存在则懒建；新组只在真有书移入时落桶，不留空壳。
            buckets.getValue(fromNorm).removeAll { it.id == requestId }
            val targetBucket = buckets.getOrPut(targetNorm) {
                targetCreated = true
                mutableListOf()
            }
            targetBucket.add(book)
            bookGroup[requestId] = targetNorm
            movedCount++
            traces.add(ArrangeMoveTrace(requestId, ArrangeMoveOutcome.MOVED, fromNorm, targetNorm))
        }

        // 移空的源组壳剔除；目标组若未真得书（全落空 / 全幂等）也不补空壳。
        val finalBuckets = buckets
            .filterValues { it.isNotEmpty() }
            .map { (name, list) -> ArrangeMoveBucket(name = name, books = list.toList()) }

        // 新建标记与 moved 互校：目标组原先不存在且确有跨组移入，才记 true。
        val created = targetCreated && !targetExisted

        return ArrangeMoveReport(
            buckets = finalBuckets,
            movedCount = movedCount,
            alreadyCount = alreadyCount,
            notFoundCount = notFoundCount,
            targetCreated = created,
            traces = traces.toList(),
            snapshotAt = nowMs,
        )
    }
}
