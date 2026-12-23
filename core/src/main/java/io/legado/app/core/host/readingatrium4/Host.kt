package io.legado.app.core.host.readingatrium4

import kotlin.math.floor

/**
 * 中庭开间宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 *
 * latch 口径：grand 一旦为 true，后续任何事件都保持 true，仅 Reset 清零；
 * airy 不 latch，随净跨可真可假。score 只由数值决定，不受 latch 影响。
 */
class AtriumHost {

    private var model: AtriumModel = AtriumModel()
    private var stats: AtriumStats = AtriumStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "bays" to model.bays,
        "voidSpan" to model.voidSpan,
        "grand" to if (model.grand) 1 else 0,
        "airy" to if (model.airy) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "grandCount" to stats.grandCount,
        "airyCount" to stats.airyCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合开间分：跨数与净跨各占 0.5，不受 latch 影响。 */
    fun score(): Double = 0.5 * (model.bays / 16.0) + 0.5 * (model.voidSpan / 8.0)

    /** 当前不可变状态。 */
    fun state(): AtriumModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: AtriumEvent) {
        stats.eventTotal++
        when (event) {
            is AtriumEvent.Frame -> onFrame(event.bays, event.voidSpan)
            is AtriumEvent.Add -> onAdd(event.delta)
            is AtriumEvent.Breathe -> onBreathe(event.delta)
            AtriumEvent.Reset -> onReset()
        }
    }

    private fun onFrame(rawBays: Int, rawVoid: Int) {
        if (rawBays < 0 || rawVoid < 0) {
            stats.rejectedCount++
            return
        }
        val newBays = rawBays.coerceIn(0, BAYS_MAX)
        val newVoid = rawVoid.coerceIn(0, VOID_MAX)
        val clamped = newBays != rawBays || newVoid != rawVoid
        // 守卫口径：bays/voidSpan 本次都被改写，才各自回读对应派生判定。
        val baysSet = true
        val voidSet = true
        val grandFromBays = if (baysSet) newBays >= GRAND_FLAG else model.grand
        // latch：旧 grand 为真则保持真；否则取本次 bays 派生值。
        val grand = model.grand || grandFromBays
        val airy = if (voidSet) newVoid >= AIRY_FLAG else model.airy
        commit(AtriumModel(newBays, newVoid, grand, airy), clamped, baysSet, voidSet)
    }

    private fun onAdd(delta: Int) {
        if (delta == 0) {
            commit(model, false, false, false)
            return
        }
        val rawBays = model.bays + delta
        val newBays = rawBays.coerceIn(0, BAYS_MAX)
        val clamped = newBays != rawBays
        // voidSpan 本次未改写，airy 保留旧值；bays 改写后走 latch 合并。
        val baysSet = true
        val voidSet = false
        val grandFromBays = if (baysSet) newBays >= GRAND_FLAG else model.grand
        val grand = model.grand || grandFromBays
        val airy = model.airy
        commit(AtriumModel(newBays, model.voidSpan, grand, airy), clamped, baysSet, voidSet)
    }

    private fun onBreathe(delta: Int) {
        if (delta == 0) {
            commit(model, false, false, false)
            return
        }
        val rawVoid = model.voidSpan + delta
        val newVoid = rawVoid.coerceIn(0, VOID_MAX)
        val clamped = newVoid != rawVoid
        // bays 本次未改写，grand 派生值保留旧值再走 latch 合并。
        val baysSet = false
        val voidSet = true
        val grandFromBays = if (baysSet) model.bays >= GRAND_FLAG else model.grand
        val grand = model.grand || grandFromBays
        val airy = if (voidSet) newVoid >= AIRY_FLAG else model.airy
        commit(AtriumModel(model.bays, newVoid, grand, airy), clamped, baysSet, voidSet)
    }

    private fun onReset() {
        commit(AtriumModel(), false, false, false)
    }

    private fun commit(next: AtriumModel, clamped: Boolean, baysSet: Boolean, voidSet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        // grandCount 只记 latch 由 false 转 true 的那一事件；后续保持真不再重复计。
        if (next.grand && !model.grand) {
            stats.grandCount++
        }
        if (voidSet && next.airy) {
            stats.airyCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = AtriumHost()
    }
}

/** 开间跨数上界（含）。 */
private const val BAYS_MAX: Int = 16

/** 净跨上界（含）。 */
private const val VOID_MAX: Int = 8

/** 宏敞阈值：bays >= 12。 */
private const val GRAND_FLAG: Int = 12

/** 通透阈值：voidSpan >= 6。 */
private const val AIRY_FLAG: Int = 6
