package io.legado.app.core.host.shelfabacus17

import kotlin.math.roundToInt

// 域内边界与统计系数：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val BEAD_MIN: Int = 0
private const val BEAD_MAX: Int = 24
private const val LOW_BOUNDARY: Int = 5000
private const val SCALE: Int = 10000

/**
 * 算珠双峰宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 双峰口径：每次 Push 先用钳后算珠算样本毫秒，样本 < 5000 计 lowCount，
 * 否则计 highCount（等于 5000 算高）；dominanceMilli 由两侧计数的较多者占比决定，
 * scoreMilli 与 dominanceMilli 同值。
 */
class BeadBimodalHost {

    private var model: BeadBimodalModel = BeadBimodalModel()
    private val stats: BeadBimodalStats = BeadBimodalStats()

    /** 对外只读快照；键序固定为样本、两侧计数、优势度、得分。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to sampleMilli(),
        "lowCount" to stats.lowCount,
        "highCount" to stats.highCount,
        "dominanceMilli" to dominanceMilli(),
        "scoreMilli" to dominanceMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "lowCount" to stats.lowCount,
        "highCount" to stats.highCount,
        "beadClampCount" to stats.beadClampCount,
        "successCount" to stats.successCount,
    )

    /** 当前不可变状态。 */
    fun state(): BeadBimodalModel = model

    /** 投递一个事件；eventTotal 先记，再按事件族分派。 */
    fun dispatch(event: BeadBimodalEvent) {
        stats.eventTotal++
        when (event) {
            is BeadBimodalEvent.Push -> onPush(event.bead)
            BeadBimodalEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawBead: Int) {
        val newBead = rawBead.coerceIn(BEAD_MIN, BEAD_MAX)
        val clamped = newBead != rawBead
        if (clamped) {
            stats.beadClampCount++
        }
        // 守卫：一律用钳后的值算样本毫秒，再落侧。
        val sample = sampleMilli(newBead)
        if (sample < LOW_BOUNDARY) {
            stats.lowCount++
        } else {
            stats.highCount++
        }
        val unchanged = newBead == model.bead
        if (!unchanged || clamped) {
            stats.successCount++
        }
        model = BeadBimodalModel(newBead)
    }

    private fun onReset() {
        val unchanged = model.bead == BEAD_MIN && stats.lowCount == 0 && stats.highCount == 0
        stats.lowCount = 0
        stats.highCount = 0
        model = BeadBimodalModel()
        if (!unchanged) {
            stats.successCount++
        }
    }

    private fun sampleMilli(bead: Int): Int =
        (SCALE.toDouble() * bead.toDouble() / BEAD_MAX.toDouble()).roundToInt()

    private fun sampleMilli(): Int = sampleMilli(model.bead)

    private fun dominanceMilli(): Int {
        val total = stats.lowCount + stats.highCount
        if (total == 0) {
            return 0
        }
        val dominant = if (stats.lowCount >= stats.highCount) stats.lowCount else stats.highCount
        return (SCALE.toDouble() * dominant.toDouble() / total.toDouble()).roundToInt()
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = BeadBimodalHost()
    }
}
