package io.legado.app.core.host.inkchromeoxide5

import kotlin.math.floor

/**
 * 铬绿釉宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class ChromeGlazeHost {

    private var model: ChromeGlazeModel = ChromeGlazeModel()
    private val stats: ChromeGlazeStats = ChromeGlazeStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "chrome" to model.chrome.toInt(),
        "body" to model.body.toInt(),
        "vivid" to if (model.vivid) 1 else 0,
        "lean" to if (model.lean) 1 else 0,
        "balanced" to if (model.balanced) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "vividCount" to stats.vividCount,
        "leanCount" to stats.leanCount,
        "balancedCount" to stats.balancedCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合釉色分：chrome 权重 0.6，body 权重 0.4。 */
    fun score(): Double = CHROME_WEIGHT * (model.chrome / CHROME_MAX) + BODY_WEIGHT * (model.body / BODY_MAX)

    /** 当前不可变状态。 */
    fun state(): ChromeGlazeModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: ChromeGlazeEvent) {
        stats.eventTotal++
        when (event) {
            is ChromeGlazeEvent.Mix -> onMix(event.chrome, event.body)
            is ChromeGlazeEvent.Add -> onAdd(event.delta)
            is ChromeGlazeEvent.Pull -> onPull(event.delta)
            ChromeGlazeEvent.Reset -> onReset()
        }
    }

    private fun onMix(rawChrome: Double, rawBody: Double) {
        // 拒绝口径：NaN 与 ±Inf 一律拒绝，不做部分写入。
        if (!rawChrome.isFinite() || !rawBody.isFinite()) {
            stats.rejectedCount++
            return
        }
        val newChrome = rawChrome.coerceIn(0.0, CHROME_MAX)
        val newBody = rawBody.coerceIn(0.0, BODY_MAX)
        val clamped = newChrome != rawChrome || newBody != rawBody
        // 守卫口径：chrome / body 本次都被改写，才各自回读对应 flag；未改写字段保留旧值。
        val chromeSet = true
        val bodySet = true
        val vivid = newChrome >= VIVID_CHROME_MIN
        val lean = newBody >= LEAN_BODY_MIN
        // balanced 为组合条件：本次改写过任一相关字段即按新值回读 chrome<=3.0 且 body<=1.5。
        val balanced = newChrome <= BALANCED_CHROME_MAX && newBody <= BALANCED_BODY_MAX
        commit(ChromeGlazeModel(newChrome, newBody, vivid, lean, balanced), clamped, chromeSet, bodySet)
    }

    private fun onAdd(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        // 负 delta 合法：先加到当前 chrome 再按区间钳制，不拒绝、也不一律钳到 0。
        val rawChrome = model.chrome + delta
        val newChrome = rawChrome.coerceIn(0.0, CHROME_MAX)
        val clamped = newChrome != rawChrome
        // body 本次未改写，lean 必须保留旧值；chrome 改写后才回读 vivid。
        val chromeSet = true
        val bodySet = false
        val vivid = newChrome >= VIVID_CHROME_MIN
        val lean = model.lean
        // 组合 balanced：chrome 被改写，按新 chrome 与旧 body 共同回读。
        val balanced = newChrome <= BALANCED_CHROME_MAX && model.body <= BALANCED_BODY_MAX
        commit(ChromeGlazeModel(newChrome, model.body, vivid, lean, balanced), clamped, chromeSet, bodySet)
    }

    private fun onPull(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        // 负 delta 合法：先加到当前 body 再按区间钳制，不拒绝、也不一律钳到 0。
        val rawBody = model.body + delta
        val newBody = rawBody.coerceIn(0.0, BODY_MAX)
        val clamped = newBody != rawBody
        // chrome 本次未改写，vivid 必须保留旧值；body 改写后才回读 lean。
        val chromeSet = false
        val bodySet = true
        val vivid = model.vivid
        val lean = newBody >= LEAN_BODY_MIN
        // 组合 balanced：body 被改写，按旧 chrome 与新 body 共同回读。
        val balanced = model.chrome <= BALANCED_CHROME_MAX && newBody <= BALANCED_BODY_MAX
        commit(ChromeGlazeModel(model.chrome, newBody, vivid, lean, balanced), clamped, chromeSet, bodySet)
    }

    private fun onReset() {
        commit(ChromeGlazeModel(0.0, 0.0, false, false, false), false, chromeSet = false, bodySet = false)
    }

    private fun commit(next: ChromeGlazeModel, clamped: Boolean, chromeSet: Boolean, bodySet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (chromeSet && next.vivid) {
            stats.vividCount++
        }
        if (bodySet && next.lean) {
            stats.leanCount++
        }
        if ((chromeSet || bodySet) && next.balanced) {
            stats.balancedCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = ChromeGlazeHost()
    }
}
