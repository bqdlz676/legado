package io.legado.app.core.host.inkchromeoxide4

import kotlin.math.floor

/**
 * 铬绿釉宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class ChromeHost {

    private var model: ChromeModel = ChromeModel()
    private val stats: ChromeStats = ChromeStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "chrome" to model.chrome.toInt(),
        "body" to model.body.toInt(),
        "vivid" to if (model.vivid) 1 else 0,
        "lean" to if (model.lean) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "vividCount" to stats.vividCount,
        "leanCount" to stats.leanCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合釉色分：chrome 权重 0.5，body 权重 0.5。 */
    fun score(): Double = 0.5 * (model.chrome / CHROME_BASE) + 0.5 * (model.body / BODY_BASE)

    /** 当前不可变状态。 */
    fun state(): ChromeModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: ChromeEvent) {
        stats.eventTotal++
        when (event) {
            is ChromeEvent.Mix -> onMix(event.chrome, event.body)
            is ChromeEvent.Add -> onAdd(event.delta)
            is ChromeEvent.Pull -> onPull(event.delta)
            ChromeEvent.Reset -> onReset()
        }
    }

    private fun onMix(rawChrome: Double, rawBody: Double) {
        // 拒绝口径：NaN 与 ±Inf 一律拒绝，不做部分写入。
        if (!rawChrome.isFinite() || !rawBody.isFinite()) {
            stats.rejectedCount++
            return
        }
        val newChrome = rawChrome.coerceIn(CHROME_MIN, CHROME_MAX)
        val newBody = rawBody.coerceIn(BODY_MIN, BODY_MAX)
        val clamped = newChrome != rawChrome || newBody != rawBody
        // 守卫口径：chrome / body 本次都被改写，才各自回读对应 flag；未改写字段保留旧值。
        val chromeSet = true
        val bodySet = true
        val vivid = if (chromeSet) newChrome >= VIVID_GATE else model.vivid
        val lean = if (bodySet) newBody >= LEAN_GATE else model.lean
        commit(ChromeModel(newChrome, newBody, vivid, lean), clamped, chromeSet, bodySet)
    }

    private fun onAdd(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        // 负 delta 合法：先加到当前 chrome 再按区间钳制，不拒绝、也不一律钳到 0。
        val rawChrome = model.chrome + delta
        val newChrome = rawChrome.coerceIn(CHROME_MIN, CHROME_MAX)
        val clamped = newChrome != rawChrome
        // body 本次未改写，lean 必须保留旧值；chrome 改写后才回读 vivid。
        val chromeSet = true
        val bodySet = false
        val vivid = if (chromeSet) newChrome >= VIVID_GATE else model.vivid
        val lean = model.lean
        commit(ChromeModel(newChrome, model.body, vivid, lean), clamped, chromeSet, bodySet)
    }

    private fun onPull(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        // 负 delta 合法：先加到当前 body 再按区间钳制，不拒绝、也不一律钳到 0。
        val rawBody = model.body + delta
        val newBody = rawBody.coerceIn(BODY_MIN, BODY_MAX)
        val clamped = newBody != rawBody
        // chrome 本次未改写，vivid 必须保留旧值；body 改写后才回读 lean。
        val chromeSet = false
        val bodySet = true
        val vivid = model.vivid
        val lean = if (bodySet) newBody >= LEAN_GATE else model.lean
        commit(ChromeModel(model.chrome, newBody, vivid, lean), clamped, chromeSet, bodySet)
    }

    private fun onReset() {
        commit(ChromeModel(0.0, 0.0, false, false), false, chromeSet = false, bodySet = false)
    }

    private fun commit(next: ChromeModel, clamped: Boolean, chromeSet: Boolean, bodySet: Boolean) {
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
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 铬量有效区间下界。 */
        const val CHROME_MIN = 0.0
        /** 铬量有效区间上界。 */
        const val CHROME_MAX = 8.0
        /** 釉底量有效区间下界。 */
        const val BODY_MIN = 0.0
        /** 釉底量有效区间上界。 */
        const val BODY_MAX = 5.0
        /** 浓艳闸门：铬量达到此值置 vivid。 */
        const val VIVID_GATE = 6.5
        /** 薄釉闸门：釉底量达到此值置 lean。 */
        const val LEAN_GATE = 3.5
        /** 铬量归一分母：满浓艳对应铬量上界。 */
        const val CHROME_BASE = 8.0
        /** 釉底量归一分母：满薄釉对应釉底量上界。 */
        const val BODY_BASE = 5.0

        /** 空基线宿主。 */
        val Empty = ChromeHost()
    }
}
