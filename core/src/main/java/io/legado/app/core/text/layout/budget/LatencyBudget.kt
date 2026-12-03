package io.legado.app.core.text.layout.budget

/**
 * 耗时预算裁决结果。
 *
 * 〔回执口径〕[from]/[to] 为裁决前后档位；[changed] 标明是否发生升降；[reason] 给封闭原因码，
 * 供统计与日志回放；[meanMillis]/[peakMillis] 为当前滑窗实测值，未超 / 已超随原因一并带上。
 */
data class Decision(
    val from: Tier,
    val to: Tier,
    val changed: Boolean,
    val reason: String,
    val meanMillis: Double,
    val peakMillis: Double,
) {
    /** 是否本次裁决降档。 */
    val degraded: Boolean get() = to.ordinal > from.ordinal

    /** 是否本次裁决升档。 */
    val restored: Boolean get() = to.ordinal < from.ordinal
}

/**
 * 滑窗耗时预算：按最近 N 页样本的均值与峰值对照预算，超预算降一档，连续若干页低于预算一半升一档。
 *
 * 〔决策口径〕
 * - 降档：滑窗均值 > 预算，或滑窗峰值 > 预算，任一成立即降一档；峰值抓尖刺，均值抓持续偏慢。
 * - 回升：最近 [raiseConsecutive] 个样本全部低于预算一半才升一档；不到连续数不动，避免一页快就回弹。
 * - 同趟两条都成立时降档优先：安全侧压倒恢复侧，先止住掉帧再谈回升。
 * - 空样本不裁决档位，回执 [Decision.changed] 为假，原因 `empty`。
 *
 * 〔注入项〕窗长与回升连续数都可构造注入，默认值只适配一般阅读节奏；真机调校由接线层传参。
 * 本件纯函数式决策：不持有历史样本，样本清单由调用方按页追加后整份传入。
 *
 * @param windowSize 滑窗样本数（只看最近这么多页），≥ 1。
 * @param raiseConsecutive 回升所需连续低样本数，≥ 1。
 */
class LatencyBudget(
    private val windowSize: Int = DEFAULT_WINDOW_SIZE,
    private val raiseConsecutive: Int = DEFAULT_RAISE_CONSECUTIVE,
) {

    init {
        require(windowSize >= 1) { "windowSize 不能小于 1：$windowSize" }
        require(raiseConsecutive >= 1) { "raiseConsecutive 不能小于 1：$raiseConsecutive" }
    }

    /**
     * 对一批样本做一次档位裁决。
     *
     * @param samples 按时间序排列的样本（最末为最新一页）。
     * @param budgetMillis 单页可用毫秒预算；非有限或负值按 0 记账。
     * @param current 当前档位。
     */
    fun decide(samples: List<LatencySample>, budgetMillis: Double, current: Tier): Decision {
        val budget = if (budgetMillis.isFinite() && budgetMillis >= 0.0) budgetMillis else 0.0
        val window = samples.takeLast(windowSize)

        if (window.isEmpty()) {
            return Decision(current, current, changed = false, reason = "empty", meanMillis = 0.0, peakMillis = 0.0)
        }

        val mean = window.map { it.millis }.average()
        val peak = window.maxOf { it.millis }
        val meanOver = mean > budget
        val peakOver = peak > budget

        if (meanOver || peakOver) {
            // 均值超预算在数学上必伴随至少一个样本超预算，故降档原因不拆均值 / 峰值两路；
            // 两路实测值随回执带上，回放时可自行分辨是持续偏慢还是单页尖刺。
            val next = current.lower()
            return Decision(current, next, changed = next != current, reason = "over-budget", mean, peak)
        }

        val half = budget / 2.0
        val lowStreak = samples.size >= raiseConsecutive &&
            samples.takeLast(raiseConsecutive).all { it.millis < half }

        if (lowStreak) {
            val next = current.raise()
            return Decision(current, next, changed = next != current, reason = "raise-streak", mean, peak)
        }

        return Decision(current, current, changed = false, reason = "steady", mean, peak)
    }

    private companion object {
        const val DEFAULT_WINDOW_SIZE = 8
        const val DEFAULT_RAISE_CONSECUTIVE = 3
    }
}
