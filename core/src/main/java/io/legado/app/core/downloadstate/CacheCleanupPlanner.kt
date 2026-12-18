package io.legado.app.core.downloadstate

/**
 * 缓存条目类别（DL-CACHE-01，P0-D）。
 *
 * 阅读当前书与内置包属于硬保护项：即便条目未显式标 [CacheEntry.isProtected]，
 * 按类别也永不淘汰；其余类别进 LRU 候选。
 */
enum class CacheKind {
    /** 当前正在阅读的书 / 章节缓存。 */
    READING_CURRENT,

    /** 内置最小集数据包（排版引擎 / 默认书 / 兜底资源）。 */
    BUILTIN_PACK,

    /** 文章 / 章节正文缓存。 */
    ARTICLE,

    /** 图片 / 音频等媒体缓存。 */
    CACHE,

    /** 其余杂项缓存。 */
    OTHER,
}

/**
 * 单条缓存条目快照；字段只读，规划层不就地改写入参集合。
 *
 * @param id 条目唯一标识
 * @param sizeBytes 占用字节；负数落 [CleanupVerdict.Failed]
 * @param lastUsedAtEpochMs 最近使用时间戳（毫秒）；越小越久未用，优先淘汰
 * @param isProtected 是否显式保护；与类别保护取并集
 * @param kind 条目类别，见 [CacheKind]
 */
data class CacheEntry(
    val id: String,
    val sizeBytes: Long,
    val lastUsedAtEpochMs: Long,
    val isProtected: Boolean,
    val kind: CacheKind,
)

/** 清理流程四态（DL-CACHE-01：确认 / 进行 / 成功 / 失败）。 */
enum class CleanupPhase {
    /** 待确认：已列出将清理项与保留项，等用户确认。 */
    CONFIRMING,

    /** 清理进行中。 */
    RUNNING,

    /** 清理成功：已按计划释放空间。 */
    SUCCEEDED,

    /** 清理失败：保留原文件，带三要素重试提示。 */
    FAILED,
}

/**
 * 清理规划封闭结论：可执行计划 / 无可清理 / 清理失败。三态互斥，禁 null 兜底、禁空白态。
 */
sealed interface CleanupVerdict {

    /**
     * 可执行清理计划。
     *
     * @param evicted 淘汰顺序（最久未用在前）；每项带释放字节
     * @param retainedIds 保留条目 id（保护项 + 本轮未淘汰项）
     * @param totalEntries 条目总数
     * @param totalBytes 占用合计字节
     * @param protectedBytes 保护项合计字节
     * @param freedBytes 本计划预计释放字节
     * @param note 留痕说明（容量未超 / 全部受保护等）
     */
    data class Planned(
        val evicted: List<CacheEviction>,
        val retainedIds: List<String>,
        val totalEntries: Int,
        val totalBytes: Long,
        val protectedBytes: Long,
        val freedBytes: Long,
        val note: String,
    ) : CleanupVerdict

    /**
     * 无可清理：空缓存或全部受保护；不崩溃，给可读诊断。
     *
     * @param totalBytes 现有占用合计（空缓存为 0）
     * @param note 诊断文案
     */
    data class NothingToClean(val totalBytes: Long, val note: String) : CleanupVerdict

    /**
     * 清理失败：保留原文件，给三要素重试提示。
     *
     * @param notice 失败三要素
     * @param retainedIds 本轮保留条目（失败即一条不删）
     */
    data class Failed(val notice: FailureNotice, val retainedIds: List<String>) : CleanupVerdict
}

/** 淘汰队列中的一条：标识 + 释放字节。 */
data class CacheEviction(val id: String, val sizeBytes: Long)

/**
 * 缓存与清理规划器：条目统计 / 清理计划 / 上限淘汰与保留项，纯函数内核。
 *
 * 判定口径：
 * - 保护项永不淘汰：显式保护，或类别为 READING_CURRENT / BUILTIN_PACK。
 * - 淘汰按 LRU：可淘汰项按最近使用时间升序，同时间按 id 升序兜底，保证同输入两次
 *   规划逐序一致（确定性，不依赖哈希表迭代序）。
 * - 容量未超上限：不出淘汰表，只给统计与留痕。
 * - 空输入 / 全保护：落 [CleanupVerdict.NothingToClean]，不抛穿透。
 * - 清理失败由调用侧把 IO 异常翻译成 [CleanupVerdict.Failed]；本件规划不做真实删除。
 */
object CacheCleanupPlanner {

    /**
     * 规划一次清理。
     *
     * @param entries 现有缓存条目（件内复制后排序筛选，不就地改原表）
     * @param capacityBytes 容量上限字节；≤ 0 落失败结论
     */
    fun plan(entries: List<CacheEntry>, capacityBytes: Long): CleanupVerdict {
        if (entries.isEmpty()) {
            return CleanupVerdict.NothingToClean(totalBytes = 0L, note = "无可清理：缓存为空")
        }

        if (capacityBytes <= 0L) {
            return CleanupVerdict.Failed(
                notice = FailureNotice(
                    reason = "缓存容量上限非法",
                    nextAction = "检查存储设置后重试清理",
                    alternative = "先手动清理占用最大的条目",
                ),
                retainedIds = entries.map { it.id },
            )
        }

        val bad = entries.firstOrNull { it.sizeBytes < 0L }
        if (bad != null) {
            return CleanupVerdict.Failed(
                notice = FailureNotice(
                    reason = "条目 ${bad.id} 占用字节数异常",
                    nextAction = "重试清理",
                    alternative = "保留该条目，先清理其他缓存",
                ),
                retainedIds = entries.map { it.id },
            )
        }

        val totalBytes = entries.sumOf { it.sizeBytes }
        val protectedEntries = entries.filter { isRetained(it) }
        val protectedBytes = protectedEntries.sumOf { it.sizeBytes }

        val unprotected = entries
            .filter { !isRetained(it) }
            .sortedWith(compareBy({ it.lastUsedAtEpochMs }, { it.id }))

        if (unprotected.isEmpty()) {
            return CleanupVerdict.NothingToClean(
                totalBytes = totalBytes,
                note = "无可清理：全部条目受保护（当前阅读 / 内置包 / 显式保护）",
            )
        }

        // 容量未超：不出淘汰表，留痕统计。
        if (totalBytes <= capacityBytes) {
            return CleanupVerdict.Planned(
                evicted = emptyList(),
                retainedIds = entries.map { it.id },
                totalEntries = entries.size,
                totalBytes = totalBytes,
                protectedBytes = protectedBytes,
                freedBytes = 0L,
                note = "容量未超上限，暂无需淘汰",
            )
        }

        var occupied = totalBytes
        val evicted = mutableListOf<CacheEviction>()
        val survivors = mutableListOf<CacheEntry>()
        for (entry in unprotected) {
            if (occupied <= capacityBytes) {
                survivors.add(entry)
                continue
            }
            occupied -= entry.sizeBytes
            evicted += CacheEviction(entry.id, entry.sizeBytes)
        }

        val retainedIds = (protectedEntries + survivors).map { it.id }
        return CleanupVerdict.Planned(
            evicted = evicted,
            retainedIds = retainedIds,
            totalEntries = entries.size,
            totalBytes = totalBytes,
            protectedBytes = protectedBytes,
            freedBytes = evicted.sumOf { it.sizeBytes },
            note = if (evicted.isEmpty()) "保护项之外无可淘汰条目" else "已按最久未用顺序规划淘汰",
        )
    }

    /** 保护判定：显式保护，或当前阅读 / 内置包类别。 */
    private fun isRetained(entry: CacheEntry): Boolean =
        entry.isProtected || entry.kind == CacheKind.READING_CURRENT || entry.kind == CacheKind.BUILTIN_PACK

    /**
     * 清理失败结论工厂：调用侧把真实 IO / 删除异常翻成三要素重试提示。
     *
     * @param reason 失败原因
     * @param retainedIds 失败时保留条目（一条不删）
     */
    fun cleanupFailed(reason: String, retainedIds: List<String>): CleanupVerdict.Failed =
        CleanupVerdict.Failed(
            notice = FailureNotice(
                reason = reason,
                nextAction = "点击重试重新清理",
                alternative = "保留现有缓存，稍后再清理",
            ),
            retainedIds = retainedIds,
        )
}
