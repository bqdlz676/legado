package io.legado.app.core.annotate

/**
 * 批注讨论线程：一条批注之下挂多条回复，回复引用上一层父标识，按时间排成线程树；
 * 提供折叠合并、按作者过滤、未读定位与线程摘要的纯规则内核（零平台依赖，纯 JVM 可测）。
 *
 * 〔与 W63 批注锚点的分工〕
 * - [AnnotationAnchor]（W63）管「批注锚点重锚」：正文修订 / 换版本之后，靠原片段与前后文
 *   指纹把批注重新钉回新正文区间；它回答「批注落在哪段文字上」。
 * - 本件管「回复线程结构」：一条批注之下的回复谁挂在谁之下、谁先谁后、哪些连发可折叠、
 *   哪些未读、首条批注与末条回复是谁；它不碰正文区间、不做片段指纹匹配。
 * 两件同属 core.annotate 包，互相不引用：锚点层产出批注身份，线程层消费批注与回复纯数据。
 *
 * 〔口径冻结〕
 * - 回复序号按排序后 0 起始；未读定位取「最后已读序号之后（不含）」的条目。
 * - 同时间戳按回复标识升序兜底定序；标识亦重复则无法定序，落 [InsufficientData]。
 * - 父标识为 null 表示直接挂在批注之下；引用不存在的标识 / 自指 / 成环落 [Orphaned]，
 *   原值保留待上层核对，禁静默丢回复、禁猜挂接位置。
 * - 时间为负、时间倒退（子回复早于父回复）、作者为空、回复数 0、标识重复均为显式封闭分支，
 *   禁 null 兜底、禁默认值降级。
 */
object AnnotationThread {

    /**
     * 同作者连发合并的时间窗（毫秒）：相邻两条同作者回复的间隔不超过此值才并入同一段。
     *
     * 依据：阅读场景下作者几分钟内的补充跟帖可视作一段连续发言；跨窗视为新一轮发言另起一段。
     * 阈值集中此处定义，不在分支里散落魔法数。
     */
    const val MERGE_WINDOW_MILLIS: Long = 5 * 60_000L

    /** 线程首条批注（不可变纯数据；作者 / 时间 / 正文均为原始值，失效分支也不丢）。 */
    data class AnnotationPost(
        val author: String,
        val timestamp: Long,
        val text: String,
    )

    /**
     * 线程回复（不可变纯数据）。
     *
     * @param id 回复唯一标识；同时间戳下作为次序兜底键
     * @param parentId 上一层父回复标识；null 表示直接挂在批注之下
     * @param author 发言者；空白为脏数据，由组建入口判拒
     * @param timestamp 发言时刻（毫秒时间戳，非负）
     * @param text 回复正文
     */
    data class ThreadReply(
        val id: String,
        val parentId: String?,
        val author: String,
        val timestamp: Long,
        val text: String,
    )

    /**
     * 折叠合并段：相邻同作者、时间窗内连发的回复折成一段；[members] 保留原始条目不丢，
     * 回显时可展开还原。
     */
    data class MergedSegment(
        val author: String,
        val firstTimestamp: Long,
        val lastTimestamp: Long,
        val members: List<ThreadReply>,
    ) {
        /** 段内原始回复条数。 */
        val memberCount: Int get() = members.size

        /** 段内正文按原始顺序拼接，段间以换行分隔；不改写单条原文。 */
        val combinedText: String get() = members.joinToString("\n") { it.text }
    }

    /** 线程摘要：首条批注 + 末条回复 + 回复条数；供列表卡片一行预览。 */
    data class ThreadSummary(
        val annotation: AnnotationPost,
        val lastReply: ThreadReply,
        val replyCount: Int,
    )

    /**
     * 线程组建封闭结果：已成树 / 已折叠 / 孤儿 / 数据不足 四态互斥，禁 null。
     */
    sealed interface ThreadOutcome {
        /** 本结果持有的全部原始回复（已成树态按时间升序；无效态为空表）。 */
        val allReplies: List<ThreadReply>

        /**
         * 按作者过滤；作者空白视为无有效查询条件，返回空表（不把空作者当通配匹配脏数据）。
         */
        fun filterByAuthor(author: String): List<ThreadReply> =
            if (author.isBlank()) emptyList() else allReplies.filter { it.author == author }

        /**
         * 未读定位：返回最后已读序号 [readSerial] 之后（不含）的条目；序号按排序后 0 起始。
         * 序号越界按边界截断：负值视为全部未读，超过条数视为无未读。
         */
        fun unreadAfter(readSerial: Int): List<ThreadReply> {
            if (readSerial < 0) return allReplies
            return allReplies.drop(readSerial + 1)
        }
    }

    /** 线程已成树：回复按时间升序，roots 为直接挂在批注之下的回复标识。 */
    data class Threaded(
        val annotation: AnnotationPost,
        val nodes: List<ThreadReply>,
        val roots: List<String>,
    ) : ThreadOutcome {
        override val allReplies: List<ThreadReply> get() = nodes

        /** 摘要：首条批注 + 末条回复 + 条数。 */
        val summary: ThreadSummary
            get() = ThreadSummary(
                annotation = annotation,
                lastReply = nodes.last(),
                replyCount = nodes.size,
            )
    }

    /** 线程已折叠：在 [Threaded] 基础上多出同作者连发合并段；原始回复仍在 [nodes] 保留。 */
    data class Merged(
        val annotation: AnnotationPost,
        val nodes: List<ThreadReply>,
        val roots: List<String>,
        val merged: List<MergedSegment>,
    ) : ThreadOutcome {
        override val allReplies: List<ThreadReply> get() = nodes

        /** 摘要口径与 [Threaded.summary] 一致，折叠不改变首末条目。 */
        val summary: ThreadSummary
            get() = ThreadSummary(
                annotation = annotation,
                lastReply = nodes.last(),
                replyCount = nodes.size,
            )
    }

    /**
     * 孤儿态：父标识悬空 / 自指 / 成环，回复无法挂进树；原值保留待上层核对，不猜挂接位置。
     */
    data class Orphaned(
        val replies: List<ThreadReply>,
        val reason: String,
    ) : ThreadOutcome {
        override val allReplies: List<ThreadReply> get() = replies
    }

    /**
     * 数据不足：回复数 0、作者为空、时间为负 / 倒退、标识重复无法定序；待数据补齐后可重试，
     * 不解释为「线程已组建」。
     */
    data class InsufficientData(
        val reason: String,
    ) : ThreadOutcome {
        override val allReplies: List<ThreadReply> get() = emptyList()
    }

    /**
     * 线程组建入口：校验拓扑与口径 → 时间升序定序 → 挂树根 → 按需折叠合并。
     *
     * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表。
     *
     * @param annotation 首条批注
     * @param replies 回复原始列表（顺序任意，入口内重排）
     * @param merge true = 出 [Merged] 折叠态；false = 出 [Threaded] 原始树态
     */
    fun build(
        annotation: AnnotationPost,
        replies: List<ThreadReply>,
        merge: Boolean = true,
    ): ThreadOutcome {
        validateReplies(replies)?.let { return it }
        validateAnnotation(annotation)?.let { return it }

        val byId = replies.associateBy { it.id }
        validateParent(replies, byId)?.let { return it }
        validateChronology(replies, byId)?.let { return it }

        val nodes = replies.sortedWith(compareBy({ it.timestamp }, { it.id }))
        val roots = nodes.filter { it.parentId == null }.map { it.id }

        return if (merge) {
            Merged(
                annotation = annotation,
                nodes = nodes,
                roots = roots,
                merged = foldSegments(nodes),
            )
        } else {
            Threaded(annotation = annotation, nodes = nodes, roots = roots)
        }
    }

    /** 回复数 0 / 作者为空 / 时间为负 / 标识重复：逐条给出可展示原因，返回 null 表示通过。 */
    private fun validateReplies(replies: List<ThreadReply>): InsufficientData? {
        if (replies.isEmpty()) {
            return InsufficientData("回复数为 0，无线程可组建")
        }
        replies.firstOrNull { it.author.isBlank() }?.let {
            return InsufficientData("回复「${it.id}」作者为空，发言者身份缺失")
        }
        replies.firstOrNull { it.timestamp < 0 }?.let {
            return InsufficientData("回复「${it.id}」时间戳为负（${it.timestamp}），时间口径非法")
        }
        val duplicate = replies.groupingBy { it.id }.eachCount()
            .entries.firstOrNull { it.value > 1 }?.key
        if (duplicate != null) {
            return InsufficientData("回复标识「${duplicate}」重复，同时间戳下无法确定先后次序")
        }
        return null
    }

    /** 批注自身作者为空 / 时间为负：首条批注身份与时间同样是线程口径的一部分。 */
    private fun validateAnnotation(annotation: AnnotationPost): InsufficientData? {
        if (annotation.author.isBlank()) {
            return InsufficientData("批注作者为空，首条批注身份缺失")
        }
        if (annotation.timestamp < 0) {
            return InsufficientData("批注时间戳为负（${annotation.timestamp}），时间口径非法")
        }
        return null
    }

    /** 父标识悬空 / 自指 / 成环：拓扑无法挂树，落孤儿态保留原值。 */
    private fun validateParent(
        replies: List<ThreadReply>,
        byId: Map<String, ThreadReply>,
    ): Orphaned? {
        replies.firstOrNull { it.parentId != null && it.parentId !in byId }?.let {
            return Orphaned(
                replies,
                "回复「${it.id}」的父标识「${it.parentId}」在回复列表中不存在，成孤儿",
            )
        }
        replies.firstOrNull { it.parentId == it.id }?.let {
            return Orphaned(replies, "回复「${it.id}」引用自身为父，挂接成环")
        }
        if (hasCycle(replies, byId)) {
            return Orphaned(replies, "回复父标识链存在环路，无法排成线程树")
        }
        return null
    }

    /** 时间倒退：子回复早于父回复，因果时间不成立，落数据不足。 */
    private fun validateChronology(
        replies: List<ThreadReply>,
        byId: Map<String, ThreadReply>,
    ): InsufficientData? {
        replies.firstOrNull { reply ->
            val parent = reply.parentId?.let { byId[it] } ?: return@firstOrNull false
            reply.timestamp < parent.timestamp
        }?.let {
            return InsufficientData("回复「${it.id}」时间早于其父回复，因果时间倒退")
        }
        return null
    }

    /** 环路探测：沿父链走，再次遇到访问过的标识即成环。 */
    private fun hasCycle(replies: List<ThreadReply>, byId: Map<String, ThreadReply>): Boolean {
        for (start in replies) {
            val seen = mutableSetOf<String>()
            var cursor: ThreadReply? = start
            while (cursor != null) {
                if (!seen.add(cursor.id)) return true
                cursor = cursor.parentId?.let { byId[it] }
            }
        }
        return false
    }

    /** 折叠合并：时间升序序列里，同作者且相邻间隔在窗内的连续回复并入同一段。 */
    private fun foldSegments(replies: List<ThreadReply>): List<MergedSegment> {
        val segments = mutableListOf<MergedSegment>()
        val buffer = mutableListOf<ThreadReply>()
        for (reply in replies) {
            val last = buffer.lastOrNull()
            val adjacent = last != null &&
                last.author == reply.author &&
                reply.timestamp - last.timestamp <= MERGE_WINDOW_MILLIS
            if (adjacent) {
                buffer += reply
            } else {
                if (buffer.isNotEmpty()) {
                    segments += flushSegment(buffer)
                    buffer.clear()
                }
                buffer += reply
            }
        }
        if (buffer.isNotEmpty()) segments += flushSegment(buffer)
        return segments
    }

    /** 收尾一段：取首末时间戳，成员原样入段。 */
    private fun flushSegment(buffer: MutableList<ThreadReply>): MergedSegment =
        MergedSegment(
            author = buffer.first().author,
            firstTimestamp = buffer.first().timestamp,
            lastTimestamp = buffer.last().timestamp,
            members = buffer.toList(),
        )
}
