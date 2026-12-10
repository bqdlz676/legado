package io.legado.app.core.host.readingpinax10

/**
 * 笺签累加宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 积分器口径：每次 Push 取 v = slips * COEFFICIENT，acc += v；
 * 只要 acc >= OVERFLOW 就循环扣减 10000 并让 spillCount 加一（一次 push 可能连溢多次）。
 * scoreMilli 直接等于结转后的剩余 acc（0..9999）。
 */
class SlipAccumulateHost {

    private var model: SlipAccumulateModel = SlipAccumulateModel()
    private val stats: SlipAccumulateStats = SlipAccumulateStats()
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
        "slipsClampCount" to stats.slipsClampCount,
        "successCount" to stats.successCount,
    )

    /** 当前不可变状态。 */
    fun state(): SlipAccumulateModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: SlipAccumulateEvent) {
        stats.eventTotal++
        when (event) {
            is SlipAccumulateEvent.Push -> onPush(event.slips)
            SlipAccumulateEvent.Reset -> onReset()
        }
    }

    private fun onPush(raw: Int) {
        val clamped = raw.coerceIn(SLIPS_MIN, SLIPS_MAX)
        if (clamped != raw) {
            stats.slipsClampCount++
        }
        val valueMilli = raw * COEFFICIENT
        var acc = model.accMilli + valueMilli
        var spill = model.spillCount
        while (acc >= OVERFLOW) {
            acc -= OVERFLOW
            spill++
        }
        lastValueMilli = valueMilli
        commit(SlipAccumulateModel(clamped, acc, spill))
    }

    private fun onReset() {
        if (model == SlipAccumulateModel()) return
        lastValueMilli = 0
        commit(SlipAccumulateModel(), reset = true)
    }

    private fun commit(next: SlipAccumulateModel, reset: Boolean = false) {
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
        val Empty = SlipAccumulateHost()
    }

    private val SLIPS_MIN: Int = 0
    private val SLIPS_MAX: Int = 36
    private val COEFFICIENT: Int = 150
    private val OVERFLOW: Int = 10000
}
