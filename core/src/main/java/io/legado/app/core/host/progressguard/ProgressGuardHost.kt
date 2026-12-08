package io.legado.app.core.host.progressguard

/**
 * 阅读进度守卫状态机（纯 JVM，可单测；参考时钟由构造器 [nowMs] 注入，不读系统钟）。
 *
 * 判定口径（对应派单判据，按拦截优先级从上到下）：
 * - ① bookId 空白（trim 后为空）→ [GuardReason.NoBook] 拒绝，表内记录不动；
 * - ② updatedAtMs > nowMs + [FUTURE_TOLERANCE_MS] → [GuardReason.FutureStamped] 拒绝；
 * - ③ 同书已存在且新时刻早于上次 → [GuardReason.Stale] 拒绝；
 * - ④ 同书同位置（章、页均相等）幂等接受，刷新时刻与记录内容；
 * - ⑤ 位置倒退：回到更早章节，或同章页退步 ≥2 页 → [GuardReason.Regress] 拒绝；
 *    同章回读 1 页在容差内放过；
 * - ⑥ 其余（首次落表 / 正常前进 / 容差内回读）→ [GuardReason.Ok] 接受。
 *
 * 收口取舍：拦截优先级自上而下——空白 bookId 先拒，再未来时刻、再旧时刻、再同位置幂等、再倒退，其余接受；未来时刻按 nowMs + 容差闭边界，等号内接受、超出才拒；同章回读 1 页在容差内放过，退步 ≥2 页或跨章回退才 Regress；同书同位置幂等刷新时刻与内容；被拒记录保持原样；参考时钟由构造器注入，不读系统钟。
 */
class ProgressGuardHost(
    private val nowMs: Long,
) {

    /** 在册进度表：键为 trim 后的 bookId；内部可变，对外只出不可变快照。 */
    private val records: MutableMap<String, ReadingProgress> = LinkedHashMap()

    /** 只读累计统计，不参与判定。 */
    var stats: ProgressGuardStats = ProgressGuardStats.Empty
        private set

    /** 投递一条进度提交，返回守卫回执；被拒时表内记录保持原样。 */
    fun submit(p: ReadingProgress): GuardDecision {
        val id = p.bookId.trim()
        if (id.isEmpty()) {
            return reject(GuardReason.NoBook)
        }
        if (p.updatedAtMs > nowMs + FUTURE_TOLERANCE_MS) {
            return reject(GuardReason.FutureStamped)
        }
        val existing = records[id]
        if (existing != null && p.updatedAtMs < existing.updatedAtMs) {
            return reject(GuardReason.Stale)
        }
        if (existing != null && sameSpot(existing, p)) {
            // 同书同位置：幂等接受，刷新时刻；percent 以新记录为准。
            records[id] = p
            return accept()
        }
        if (existing != null && isRegress(existing, p)) {
            return reject(GuardReason.Regress)
        }
        records[id] = p
        return accept()
    }

    /** 取某书当前在册进度；未登记或 bookId 空白返回 null，不抛异常。 */
    fun current(bookId: String): ReadingProgress? = records[bookId.trim()]

    /**
     * 恢复场景专用：绕过守卫判定直接覆写 / 落表；空白 bookId 不动作。
     * 供本地存档回填、跨设备恢复等已知可信数据路径使用。
     */
    fun force(p: ReadingProgress) {
        val id = p.bookId.trim()
        if (id.isEmpty()) return
        records[id] = p
    }

    /** 全部在册进度的不可变副本；外部改返回值不回写内部表。 */
    fun snapshot(): Map<String, ReadingProgress> = records.mapValues { it.value }.toMap()

    private fun sameSpot(old: ReadingProgress, p: ReadingProgress): Boolean =
        old.chapter == p.chapter && old.pageInChapter == p.pageInChapter

    /** 倒退判定：跨章回到更早章节记 Regress；同章退步 >1 页记 Regress，回读 1 页放过。 */
    private fun isRegress(old: ReadingProgress, p: ReadingProgress): Boolean {
        val chapterBack = old.chapter - p.chapter
        val pageBack = old.pageInChapter - p.pageInChapter
        return when {
            chapterBack > 0 -> true
            chapterBack == 0 -> pageBack > 1
            else -> false
        }
    }

    private fun accept(): GuardDecision {
        stats = stats.bump(GuardDecision(true, GuardReason.Ok))
        return GuardDecision(true, GuardReason.Ok)
    }

    private fun reject(reason: GuardReason): GuardDecision {
        stats = stats.bump(GuardDecision(false, reason))
        return GuardDecision(false, reason)
    }

    companion object {
        /** 未来时刻容差：5 分钟。 */
        const val FUTURE_TOLERANCE_MS: Long = 5L * 60L * 1000L
    }
}
