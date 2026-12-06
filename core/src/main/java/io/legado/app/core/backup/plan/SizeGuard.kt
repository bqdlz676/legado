package io.legado.app.core.backup.plan

import io.legado.app.core.backup.model.BackupCategory
import io.legado.app.core.backup.model.BackupEntry
import io.legado.app.core.backup.model.BackupPlan

/**
 * 体积超限守卫：计划超出字节上限时，按类别优先级逐条丢弃，而不是让整份备份整体失败。
 *
 * 为什么按类别丢弃而不是整体失败：书本体、阅读进度、书签批注是不可再生内容；封面、
 * 杂项、源规则属于可重建内容。若超限即整包拒绝，可再生内容会连累核心数据一起丢失，
 * 违背备份保住用户数据的初衷。因此先丢可再生类别，丢到预算内为止；核心类别
 * （Books / Progress / Marks / Settings）受保护，任何情况下不清空。
 *
 * 丢弃优先级（先丢在前）：[BackupCategory.Covers] → [BackupCategory.Other] →
 * [BackupCategory.Sources]。同一类别内按体积从大到小丢，尽快腾出预算。
 */
object SizeGuard {

    /** 可丢弃类别顺序：封面最先，杂项次之，源规则最后；受保护类别不在此列。 */
    private val DROP_PRIORITY: List<BackupCategory> = listOf(
        BackupCategory.Covers,
        BackupCategory.Other,
        BackupCategory.Sources,
    )

    /** 最近一次 [guard] 调用被丢弃的路径；供调用方留痕核对。 */
    private var lastDropped: List<String> = emptyList()

    /**
     * 守卫计划：未超限时原样返回；超限时按优先级丢弃条目，返回保留下来的新计划。
     *
     * 体积口径用条目原始字节量求和；压缩估算系数只服务进度展示，不参与超限判定。
     * 即使丢弃完所有可丢弃类别后仍超限，受保护条目也全部保留，绝不清空整份计划。
     *
     * @param plan 待守卫的备份计划。
     * @param limitBytes 字节预算；负数或 0 表示预算为空，可丢弃类别会被全部剔除。
     */
    fun guard(plan: BackupPlan, limitBytes: Long): BackupPlan {
        var kept: List<BackupEntry> = plan.entries
        if (rawBytes(kept) <= limitBytes) {
            lastDropped = emptyList()
            return plan.copy(entries = kept)
        }

        val dropped = mutableListOf<String>()
        for (category in DROP_PRIORITY) {
            if (rawBytes(kept) <= limitBytes) break
            val victims = kept
                .filter { it.category == category }
                .sortedByDescending { it.sizeBytes }
            for (victim in victims) {
                if (rawBytes(kept) <= limitBytes) break
                kept = kept - victim
                dropped += victim.path
            }
        }

        lastDropped = dropped
        return plan.copy(entries = kept.sortedBy { it.path })
    }

    /** 最近一次守卫丢弃的路径列表（按丢弃先后排列）；未发生丢弃时返回空列表。 */
    fun dropped(): List<String> = lastDropped.toList()

    /** 条目原始字节量求和；守卫判定不使用压缩估算值。 */
    private fun rawBytes(entries: List<BackupEntry>): Long = entries.sumOf { it.sizeBytes }
}
