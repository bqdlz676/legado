package io.legado.app.core.host.inkpalegreen11

import kotlin.math.abs

// 域界、采样系数与门限：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val CHALK_MIN: Int = 0
private const val CHALK_MAX: Int = 9
private const val SAMPLE_FACTOR: Int = 1000
private const val GATE_MILLI: Int = 2000

/**
 * 粉笔门限采样保持宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 保持口径：held 记住上一次被接受的值；首次 Push 无条件接受；之后仅当
 * |sample-held| >= gate 才接受新值（acceptCount +1 并更新 held），
 * 不足门限则沿用旧值（holdCount +1）。scoreMilli 即当前 held。
 * 越界 chalk 钳到 [0,9]，并用钳后值计算 sampleMilli。
 */
class ChalkHoldHost {

    private var model: ChalkHoldModel = ChalkHoldModel()
    private val stats: ChalkHoldStats = ChalkHoldStats()
    private var held: Int? = null

    /** 对外只读快照；键序 sampleMilli / heldMilli / 两个计数 / scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to model.sampleMilli,
        "heldMilli" to model.heldMilli,
        "acceptCount" to stats.acceptCount,
        "holdCount" to stats.holdCount,
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "acceptCount" to stats.acceptCount,
        "holdCount" to stats.holdCount,
        "chalkClampCount" to stats.chalkClampCount,
    )

    /** 综合分：当前被保持的毫秒；空态为 0。 */
    fun scoreMilli(): Int = held ?: 0

    /** 当前不可变状态。 */
    fun state(): ChalkHoldModel = model

    /** 投递一个事件。 */
    fun dispatch(event: ChalkHoldEvent) {
        when (event) {
            is ChalkHoldEvent.Push -> onPush(event.chalk)
            ChalkHoldEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawChalk: Int) {
        val clampedChalk = rawChalk.coerceIn(CHALK_MIN, CHALK_MAX)
        if (clampedChalk != rawChalk) {
            stats.chalkClampCount++
        }
        val sample = sampleMilliOf(clampedChalk)
        val previous = held
        if (previous == null) {
            held = sample
            stats.acceptCount++
        } else if (abs(sample - previous) >= GATE_MILLI) {
            held = sample
            stats.acceptCount++
        } else {
            stats.holdCount++
        }
        model = ChalkHoldModel(clampedChalk, sample, held ?: 0)
    }

    private fun onReset() {
        held = null
        stats.acceptCount = 0
        stats.holdCount = 0
        model = ChalkHoldModel()
    }

    private fun sampleMilliOf(chalk: Int): Int = chalk * SAMPLE_FACTOR

    companion object {
        /** 空基线宿主。 */
        val Empty = ChalkHoldHost()
    }
}
