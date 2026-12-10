package io.legado.app.core.host.readingchartarium10

// 域界与折算系数：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val LOW_MIN: Int = 0
private const val LOW_MAX: Int = 40
private const val HIGH_MIN: Int = 0
private const val HIGH_MAX: Int = 40
private const val COEFF: Int = 250

/**
 * 双通道仲裁宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 仲裁口径：每次 push 两个候选值，各自乘同一系数得 va、vb；
 * va >= vb 时通道 0 胜，否则通道 1 胜；本次胜者与上一次不同则 switchCount +1
 * （首次投递无既往胜者，不计切换）；scoreMilli 取胜方折算值。
 * 越界入参先钳到域内，再用钳制后的值折算。
 */
class SheetArbitrationHost {

    private var model: SheetArbitrationModel = SheetArbitrationModel()
    private val stats: SheetArbitrationStats = SheetArbitrationStats()

    /** 对外只读快照；键序固定为 valueAMilli、valueBMilli、winnerChannel、switchCount、scoreMilli。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "valueAMilli" to model.low * COEFF,
        "valueBMilli" to model.high * COEFF,
        "winnerChannel" to model.winnerChannel,
        "switchCount" to model.switchCount,
        "scoreMilli" to model.scoreMilli,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "successCount" to stats.successCount,
        "idempotentCount" to stats.idempotentCount,
        "clampedCount" to stats.clampedCount,
        "lowClampCount" to stats.lowClampCount,
        "highClampCount" to stats.highClampCount,
        "switchCount" to stats.switchCount,
    )

    /** 当前不可变状态。 */
    fun state(): SheetArbitrationModel = model

    /** 投递一个事件；eventTotal 先记，再分发到对应处理路径。 */
    fun dispatch(event: SheetArbitrationEvent) {
        stats.eventTotal++
        when (event) {
            is SheetArbitrationEvent.Push -> onPush(event.low, event.high)
            SheetArbitrationEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawLow: Int, rawHigh: Int) {
        val newLow = rawLow.coerceIn(LOW_MIN, LOW_MAX)
        val newHigh = rawHigh.coerceIn(HIGH_MIN, HIGH_MAX)
        val lowClamped = newLow != rawLow
        val highClamped = newHigh != rawHigh
        if (lowClamped) {
            stats.lowClampCount++
        }
        if (highClamped) {
            stats.highClampCount++
        }
        val clamped = lowClamped || highClamped
        // 守卫：一律用钳制后的值折算，禁止拿原始越界值参与乘法。
        val valueA = newLow * COEFF
        val valueB = newHigh * COEFF
        val winner = if (valueA >= valueB) 0 else 1
        val previous = model.winnerChannel
        val switched = previous >= 0 && previous != winner
        val nextSwitch = model.switchCount + if (switched) 1 else 0
        val score = if (winner == 0) valueA else valueB
        val next = SheetArbitrationModel(newLow, newHigh, winner, nextSwitch, score)
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (switched) {
            stats.switchCount++
        }
        model = next
    }

    private fun onReset() {
        val next = SheetArbitrationModel()
        val unchanged = next == model
        if (unchanged) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        model = next
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = SheetArbitrationHost()
    }
}
