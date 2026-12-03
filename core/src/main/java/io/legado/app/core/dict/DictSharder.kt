package io.legado.app.core.dict

/**
 * 词库分片切分纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：一批词条条目体量可能很大，上层需要按目标分片字节上限把条目按输入顺序
 * 切成若干分片；本件把「累计字节、超上限起新片、单条目溢出单独成片、片数超上限拒绝」
 * 这套贪心规则收成无平台依赖的纯函数：同输入两次调用结论逐字段一致（幂等），
 * 不联网、不读时钟、不持有可变状态，可并发调用。
 *
 * 〔口径〕
 * 1. 按条目输入顺序累计字节：当前片再加入下一条目会超 [targetBytes] 即闭合当前片、
 *    另起新片；末片可不满，不强制补齐；
 * 2. 单条目自身字节数超 [targetBytes]：先闭合在片，该条目单独成片，并记
 *    [DictShardEvent.EntryOverflow] 留痕，不静默截断条目内容；
 * 3. 实际所需分片数超 [maxShards]：整批拒绝，回报所需分片数（接受本批的最小上限），
 *    不在内核静默合并尾部分片；
 * 4. 条目清单为空 / [targetBytes] 非正 / 条目字节数非正 / 单次条目数超上限：整批拒绝，
 *    逐条带原因，不猜默认值、不降级成空分片；
 * 5. 输出分片按序号升序稳定排列，条目顺序与输入一致；不做按键重排，不依赖 hash 序；
 * 6. 字节守恒：各分片字节合计之和等于输入字节总量；条目数合计等于输入条目总数。
 *
 * 〔分工边界〕本件只做条目批次的分片切分与留痕；查询缓存淘汰在 [DictCachePolicy]，
 * 释义例句抽取在 [DictExampleExtractor]，词库索引构建与倒排分桶在索引构建域；
 * 本件不引用上述既有件的内部符号，不接查词链路与 ui 展示层。
 *
 * 纯函数、确定性：阈值集中在 [DictShardLimits]，起片规则只认输入顺序与字节累计。
 */
object DictSharder {

    /**
     * 切分入口：把条目批次转为 [DictShardResult] 三态结论。
     *
     * @param entries 待分片条目清单；顺序即起片顺序；空清单走拒绝态
     * @param targetBytes 单个分片目标字节上限；默认取 [DictShardLimits.TARGET_SHARD_BYTES]，
     *        非正走拒绝态
     * @param maxShards 允许产出的分片数上限；默认取 [DictShardLimits.MAX_SHARD_COUNT]，
     *        超出走拒绝态并回报所需片数
     * @return 三态之一：[DictShardResult.Split] / [DictShardResult.SingleShard] /
     *         [DictShardResult.Rejected]
     */
    fun shard(
        entries: List<DictShardEntry>,
        targetBytes: Int = DictShardLimits.TARGET_SHARD_BYTES,
        maxShards: Int = DictShardLimits.MAX_SHARD_COUNT,
    ): DictShardResult {
        // 闸一：条目为空。无条目可切，不猜默认分片。
        if (entries.isEmpty()) {
            return DictShardResult.Rejected(
                reason = "条目清单为空：无条目可切分",
                offenses = listOf(
                    ShardOffense(
                        kind = ShardOffense.Kind.EMPTY_ENTRIES,
                        index = null,
                        key = null,
                        reason = "条目数为 0",
                        requiredShards = null,
                    ),
                ),
            )
        }

        // 闸二：目标上限非正。无合法起片口径，整批拒绝。
        if (targetBytes <= 0) {
            return DictShardResult.Rejected(
                reason = "目标分片字节上限非正：$targetBytes，无合法起片口径",
                offenses = listOf(
                    ShardOffense(
                        kind = ShardOffense.Kind.TARGET_LIMIT_NON_POSITIVE,
                        index = null,
                        key = null,
                        reason = "目标上限 $targetBytes ≤ 0",
                        requiredShards = null,
                    ),
                ),
            )
        }

        // 闸三：单次条目数超上限。挡住整库直灌，交上游分批喂入。
        if (entries.size > DictShardLimits.MAX_ENTRY_COUNT) {
            return DictShardResult.Rejected(
                reason = "条目数超上限：${entries.size} 条 > ${DictShardLimits.MAX_ENTRY_COUNT} 条",
                offenses = listOf(
                    ShardOffense(
                        kind = ShardOffense.Kind.ENTRY_COUNT_EXCEEDED,
                        index = null,
                        key = null,
                        reason = "条目数 ${entries.size}，超上限 ${DictShardLimits.MAX_ENTRY_COUNT}",
                        requiredShards = null,
                    ),
                ),
            )
        }

        // 闸四：条目字节非正。逐条留痕序号与键，不猜默认字节数。
        val badEntries = entries.mapIndexedNotNull { position, entry ->
            if (entry.byteCount <= 0) {
                ShardOffense(
                    kind = ShardOffense.Kind.ENTRY_BYTES_NON_POSITIVE,
                    index = position + 1,
                    key = entry.key,
                    reason = "条目字节数 ${entry.byteCount} 非正",
                    requiredShards = null,
                )
            } else {
                null
            }
        }
        if (badEntries.isNotEmpty()) {
            return DictShardResult.Rejected(
                reason = "存在字节数非正条目：${badEntries.size} 条，整批拒绝",
                offenses = badEntries,
            )
        }

        val totalBytes = entries.sumOf { it.byteCount }
        val events = mutableListOf<DictShardEvent>(
            DictShardEvent.Submitted(entryCount = entries.size, totalBytes = totalBytes),
        )

        // 贪心累计：在片加不下就闭合另起；单条目溢出单独成片。
        val shards = mutableListOf<MutableShard>()
        var current = MutableShard()
        for ((position, entry) in entries.withIndex()) {
            when {
                entry.byteCount > targetBytes -> {
                    // 先闭合在片；条目单独成片并记溢出，不截断条目。
                    if (!current.isEmpty()) {
                        shards += current
                        events += current.closedEvent(shards.size)
                        current = MutableShard()
                    }
                    val alone = MutableShard().apply { add(entry) }
                    shards += alone
                    events += DictShardEvent.EntryOverflow(
                        index = position + 1,
                        key = entry.key,
                        byteCount = entry.byteCount,
                        targetBytes = targetBytes,
                    )
                    events += alone.closedEvent(shards.size)
                }
                current.isEmpty() -> current.add(entry)
                current.byteTotal + entry.byteCount > targetBytes -> {
                    shards += current
                    events += current.closedEvent(shards.size)
                    current = MutableShard().apply { add(entry) }
                }
                else -> current.add(entry)
            }
        }
        if (!current.isEmpty()) {
            shards += current
            events += current.closedEvent(shards.size)
        }

        val immutable = shards.mapIndexed { index, shard -> shard.toShard(index + 1) }

        // 闸五：分片数超上限。回报所需片数（接受本批的最小上限），不静默合并尾片。
        if (immutable.size > maxShards) {
            return DictShardResult.Rejected(
                reason = "分片数超上限：${immutable.size} 片 > 上限 $maxShards 片",
                offenses = listOf(
                    ShardOffense(
                        kind = ShardOffense.Kind.SHARD_COUNT_EXCEEDED,
                        index = null,
                        key = null,
                        reason = "所需分片 ${immutable.size} 片，超上限 $maxShards 片；最小上限 ≥ ${immutable.size}",
                        requiredShards = immutable.size,
                    ),
                ),
            )
        }

        // 单片态：总量未超上限（含恰好等于上限）。溢出条目自身字节已超上限，不可能落此态。
        if (totalBytes <= targetBytes) {
            val shard = immutable.single()
            return DictShardResult.SingleShard(
                shard = shard,
                totalEntries = entries.size,
                totalBytes = totalBytes,
                events = events.toList(),
            )
        }

        return DictShardResult.Split(
            shards = immutable,
            shardCount = immutable.size,
            maxShardBytes = immutable.maxOf { it.byteTotal },
            totalEntries = entries.size,
            totalBytes = totalBytes,
            events = events.toList(),
        )
    }

    /** 切分过程中的可变在片累计器；仅本件内部使用，落定后转不可变 [DictShard]。 */
    private class MutableShard {

        private val items = mutableListOf<DictShardEntry>()

        /** 本分片条目字节合计；随加入条目累加。 */
        var byteTotal: Int = 0
            private set

        /** 在片是否还没有条目。 */
        fun isEmpty(): Boolean = items.isEmpty()

        /** 向在片追加一条目，累加字节合计。 */
        fun add(entry: DictShardEntry) {
            items += entry
            byteTotal += entry.byteCount
        }

        /** 转为不可变分片；序号由外层按起片次序编号。 */
        fun toShard(index: Int): DictShard = DictShard(
            index = index,
            entries = items.toList(),
            entryCount = items.size,
            byteTotal = byteTotal,
        )

        /** 生成分片闭合事件；序号由外层按落定次序给出。 */
        fun closedEvent(index: Int): DictShardEvent.ShardClosed = DictShardEvent.ShardClosed(
            index = index,
            entryCount = items.size,
            byteTotal = byteTotal,
        )
    }
}
