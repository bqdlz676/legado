package io.legado.app.core.host.shelfabacus13

/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val BEAD_MIN: Int = 0
private const val BEAD_MAX: Int = 24
private const val COEFFICIENT: Int = 250
private const val OVERFLOW: Int = 10000

/**
 * 算珠累加宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 积分器口径：每次 Push 取 v = bead * COEFFICIENT，acc += v；
 * 只要 acc >= OVERFLOW 就循环扣减 10000 并让 spillCount 加一（一次 push 可能连溢多次）。
 * scoreMilli 直接等于结转后的剩余 acc（0..9999）。
 */
class BeadAccumulateHost {

    private var model: BeadAccumulateModel = BeadAccumulateModel()
    private val stats: BeadAccumulateStats = BeadAccumulateStats()
    private var lastValueMilli: Int = 0

    /** 对外只读快照；键序：lastValueMilli、accMilli、spillCount、scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "lastValueMilli" to lastValueMilli,
        "accMilli" to model.accMilli,
        "spillCount" to model.spillCount,
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "beadClampCount" to stats.beadClampCount,
        "successCount" to stats.successCount,
    )

    /** 当前不可变状态。 */
    fun state(): BeadAccumulateModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: BeadAccumulateEvent) {
        stats.eventTotal++
        when (event) {
            is BeadAccumulateEvent.Push -> onPush(event.bead)
            BeadAccumulateEvent.Reset -> onReset()
        }
    }

    private fun onPush(raw: Int) {
        val clamped = raw.coerceIn(BEAD_MIN, BEAD_MAX)
        if (clamped != raw) {
            stats.beadClampCount++
        }
        val valueMilli = raw * COEFFICIENT
        var acc = model.accMilli + valueMilli
        var spill = model.spillCount
        while (acc >= OVERFLOW) {
            acc -= OVERFLOW
            spill++
        }
        lastValueMilli = valueMilli
        commit(BeadAccumulateModel(clamped, acc, spill))
    }

    private fun onReset() {
        lastValueMilli = 0
        commit(BeadAccumulateModel(), reset = true)
    }

    private fun commit(next: BeadAccumulateModel, reset: Boolean = false) {
        val unchanged = next == model
        if (unchanged && !reset) {
            return
        }
        stats.successCount++
        model = next
    }

    private fun scoreMilli(): Int = model.accMilli

    companion object {
        /** 空基线宿主。 */
        val Empty = BeadAccumulateHost()
    }
}
