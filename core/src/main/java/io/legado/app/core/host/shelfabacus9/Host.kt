package io.legado.app.core.host.shelfabacus9

import kotlin.math.round

/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val RAIL_MIN: Int = 0
private const val RAIL_MAX: Int = 16
private const val BEAD_MIN: Int = 0
private const val BEAD_MAX: Int = 24
private const val BEAD_SPLIT: Int = 12

/**
 * 算筹轨距宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 轨距按满量程线性归一化；珠位分两段折算：bead<=12 走线性段，12 以上以减半斜率
 * 补到满值。守卫口径：本次被改写的字段按新值参与合成，未改写字段沿用当前值。
 * score 由轨距、珠位两段归一化量各加权合成。
 */
class PieceRailHost {

    private var model: PieceRailModel = PieceRailModel()
    private val stats: PieceRailStats = PieceRailStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "railMilli" to railMilli(),
        "beadPieceMilli" to beadPieceMilli(),
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "railClampCount" to stats.railClampCount,
        "beadClampCount" to stats.beadClampCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 珠位归一化量：bead<=12 线性段，12 以上折半斜率补到满值。 */
    fun piece(bead: Int): Double =
        if (bead <= BEAD_SPLIT) {
            bead / 16.0
        } else {
            0.75 + (bead - BEAD_SPLIT) / 12.0 * 0.25
        }

    /** 综合分（未取整双精度）：轨距、珠位各折半权重换算到万分制前的合成量。 */
    fun score(): Double =
        5000.0 * model.rail / RAIL_MAX.toDouble() + 5000.0 * piece(model.bead)

    /** 当前不可变状态。 */
    fun state(): PieceRailModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: PieceRailEvent) {
        stats.eventTotal++
        when (event) {
            is PieceRailEvent.Fit -> onFit(event.rail, event.bead)
            is PieceRailEvent.ShiftRail -> onShiftRail(event.delta)
            is PieceRailEvent.ShiftBead -> onShiftBead(event.delta)
            PieceRailEvent.Reset -> onReset()
        }
    }

    private fun onFit(rawRail: Int, rawBead: Int) {
        val newRail = rawRail.coerceIn(RAIL_MIN, RAIL_MAX)
        val newBead = rawBead.coerceIn(BEAD_MIN, BEAD_MAX)
        val railClamped = newRail != rawRail
        val beadClamped = newBead != rawBead
        commit(
            PieceRailModel(newRail, newBead),
            railClamped,
            beadClamped,
        )
    }

    private fun onShiftRail(delta: Int) {
        val rawRail = model.rail + delta
        val newRail = rawRail.coerceIn(RAIL_MIN, RAIL_MAX)
        commit(
            PieceRailModel(newRail, model.bead),
            railClamped = newRail != rawRail,
            beadClamped = false,
        )
    }

    private fun onShiftBead(delta: Int) {
        val rawBead = model.bead + delta
        val newBead = rawBead.coerceIn(BEAD_MIN, BEAD_MAX)
        commit(
            PieceRailModel(model.rail, newBead),
            railClamped = false,
            beadClamped = newBead != rawBead,
        )
    }

    private fun onReset() {
        commit(PieceRailModel(), railClamped = false, beadClamped = false)
    }

    private fun commit(next: PieceRailModel, railClamped: Boolean, beadClamped: Boolean) {
        val unchanged = next == model
        if (unchanged && !railClamped && !beadClamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (railClamped) {
            stats.railClampCount++
        }
        if (beadClamped) {
            stats.beadClampCount++
        }
        model = next
    }

    private fun railMilli(): Int = round(model.rail / RAIL_MAX.toDouble() * 10000.0).toInt()

    private fun beadPieceMilli(): Int = round(piece(model.bead) * 10000.0).toInt()

    private fun scoreMilli(): Int = round(score()).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = PieceRailHost()
    }
}
