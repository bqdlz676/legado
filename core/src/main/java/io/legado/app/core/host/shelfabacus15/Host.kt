package io.legado.app.core.host.shelfabacus15

import kotlin.math.abs
import kotlin.math.floor

// 域界、采样系数与门限：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val BEAD_MIN: Int = 0
private const val BEAD_MAX: Int = 24
private const val SAMPLE_FACTOR: Double = 10000.0
private const val BEAD_DOMAIN: Double = 24.0
private const val GATE_MILLI: Int = 1500

/**
 * 算珠门限采样保持宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 保持口径：held 记住上一次被接受的值；首次 Push 无条件接受；之后仅当
 * |sample-held| >= gate 才接受新值（acceptCount +1 并更新 held），
 * 不足门限则沿用旧值（holdCount +1）。scoreMilli 即当前 held。
 * 越界 bead 钳到 [0,24]，并用钳后值计算 sampleMilli。
 */
class BeadHoldHost {

    private var model: BeadHoldModel = BeadHoldModel()
    private val stats: BeadHoldStats = BeadHoldStats()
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
        "beadClampCount" to stats.beadClampCount,
    )

    /** 综合分：当前被保持的毫秒；空态为 0。 */
    fun scoreMilli(): Int = held ?: 0

    /** 当前不可变状态。 */
    fun state(): BeadHoldModel = model

    /** 投递一个事件。 */
    fun dispatch(event: BeadHoldEvent) {
        when (event) {
            is BeadHoldEvent.Push -> onPush(event.bead)
            BeadHoldEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawBead: Int) {
        val clampedBead = rawBead.coerceIn(BEAD_MIN, BEAD_MAX)
        if (clampedBead != rawBead) {
            stats.beadClampCount++
        }
        val sample = sampleMilliOf(clampedBead)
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
        model = BeadHoldModel(clampedBead, sample, held ?: 0)
    }

    private fun onReset() {
        held = null
        stats.acceptCount = 0
        stats.holdCount = 0
        model = BeadHoldModel()
    }

    private fun sampleMilliOf(bead: Int): Int =
        floor(SAMPLE_FACTOR * bead / BEAD_DOMAIN + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = BeadHoldHost()
    }
}
