package io.legado.app.core.host.chapterprefetch

/**
 * 章节预取调度 Host（W565 · 纯 JVM，可单测）。
 *
 * 职责：根据当前章与总章数，按窗口产出确定性预取候选清单；不持有在飞 / 已加载状态，
 * 不去重、不发请求、不记时钟，全部输入由调用方携带的下标驱动。
 *
 * 口径：
 * - [next] 只给前瞻（Forward），优先级由近及远 1..n；
 * - [around] 前后窗都给，前方 Forward、后方 Backward；
 * - [onJump] 跳章后在目标章周围重建窗口，reason 一律 Jump，priority 归 0；
 * - 越界章节一律剔除；total≤0 或 current 越界时返回空表，不崩；
 * - 窗口负值夹到 0，前瞻上限 [MAX_AHEAD]，防止窗口失控拉爆并发。
 */
class PrefetchHost(window: PrefetchWindow) {

    private var behind: Int
    private var ahead: Int

    init {
        val clamped = clampWindow(window)
        behind = clamped.behind
        ahead = clamped.ahead
    }

    /**
     * 前瞻候选：当前章之后 1..ahead 章，越界截断；priority 1,2,... 由近及远。
     * @param current 当前章全量下标。
     * @param total 总章数；≤0 视为无书，返回空表。
     */
    fun next(current: Int, total: Int): List<PrefetchRequest> {
        if (!inRange(current, total)) return emptyList()
        val out = ArrayList<PrefetchRequest>()
        for (step in 1..ahead) {
            val index = current + step
            if (index >= total) break // 末章之后越界，截断即可
            out.add(PrefetchRequest(chapterIndex = index, priority = step, reason = PrefetchReason.Forward))
        }
        return out
    }

    /**
     * 环绕候选：前方 Forward、后方 Backward 都给；后方按由近及远排列，优先级取距离步数。
     * @param current 当前章全量下标。
     * @param total 总章数；≤0 或下标越界返回空表。
     */
    fun around(current: Int, total: Int): List<PrefetchRequest> {
        if (!inRange(current, total)) return emptyList()
        val out = ArrayList<PrefetchRequest>()
        for (step in 1..ahead) {
            val index = current + step
            if (index >= total) break
            out.add(PrefetchRequest(chapterIndex = index, priority = step, reason = PrefetchReason.Forward))
        }
        for (step in 1..behind) {
            val index = current - step
            if (index < 0) break // 首章之前越界，截断即可
            out.add(PrefetchRequest(chapterIndex = index, priority = step, reason = PrefetchReason.Backward))
        }
        return out
    }

    /**
     * 跳章后重建窗口：以目标章 [to] 为中心重排前后窗；reason 一律 [PrefetchReason.Jump]，
     * priority 统一归 0（跳跃打断了原阅读节奏，旧近远优先级不再适用，重排后再由调度侧定级）。
     * @param from 跳转来源章下标；仅记录来源，不参与窗口生成（保留入参供观测接线）。
     * @param to 跳转目标章下标。
     * @param total 总章数；≤0 或目标越界返回空表。
     */
    fun onJump(from: Int, to: Int, total: Int): List<PrefetchRequest> {
        if (!inRange(to, total)) return emptyList()
        val out = ArrayList<PrefetchRequest>()
        for (step in 1..ahead) {
            val index = to + step
            if (index >= total) break
            out.add(PrefetchRequest(chapterIndex = index, priority = 0, reason = PrefetchReason.Jump))
        }
        for (step in 1..behind) {
            val index = to - step
            if (index < 0) break
            out.add(PrefetchRequest(chapterIndex = index, priority = 0, reason = PrefetchReason.Jump))
        }
        return out
    }

    /**
     * 更换窗口：behind 负值夹 0；ahead 负值夹 0 且超过 [MAX_AHEAD] 封顶。
     * 立即对后续 next / around / onJump 生效。
     */
    fun setWindow(w: PrefetchWindow) {
        val clamped = clampWindow(w)
        behind = clamped.behind
        ahead = clamped.ahead
    }

    /** 窗口规范化：负值夹 0，前瞻封顶；纯函数便于在 init 与 setWindow 复用同一口径。 */
    private fun clampWindow(w: PrefetchWindow): PrefetchWindow = PrefetchWindow(
        behind = w.behind.coerceAtLeast(0),
        ahead = w.ahead.coerceIn(0, MAX_AHEAD),
    )

    /** 下标有效性：total 必须为正，current 落在 [0, total)。 */
    private fun inRange(current: Int, total: Int): Boolean = total > 0 && current >= 0 && current < total

    companion object {
        /** 前瞻窗口硬上限：防止外部传入超大 ahead 一次性铺出海量候选。 */
        const val MAX_AHEAD: Int = 10
    }
}
