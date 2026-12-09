package io.legado.app.core.host.readingchartarium9

/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val DEADBAND: Int = 4
private const val SCORE_BASE: Int = 5000
private const val SCORE_PER_UNIT: Int = 100
private const val SCORE_MIN: Int = 0
private const val SCORE_MAX: Int = 10000

/**
 * 阅读图卷死区差分宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 机制口径：保留上一采样值 prev；首采样无 prev，delta 记 0。
 * |delta| <= 死区宽度则残量 out = 0；正向越带 out = delta - db，负向越带 out = delta + db。
 * scoreMilli = clamp(5000 + out * 100, 0, 10000)，5000 表示持平。
 * 越界入参先钳到 [0, 40]，钳后值再参与差分；Reset 清空 prev，下一采样重新当首采样。
 */
class SheetDeadbandHost {

    private var model: SheetDeadbandModel = SheetDeadbandModel()
    private var prev: Int? = null
    private val stats: SheetDeadbandStats = SheetDeadbandStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，死区宽度与 scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sheets" to model.sheets,
        "lastDelta" to model.lastDelta,
        "deadbandOut" to model.deadbandOut,
        "deadbandWidth" to DEADBAND,
        "scoreMilli" to model.scoreMilli,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "sheetsClampCount" to stats.sheetsClampCount,
        "deadbandEatCount" to stats.deadbandEatCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 归一化分数：scoreMilli / 10000.0，落在 [0.0, 1.0]。 */
    fun score(): Double = model.scoreMilli / 10000.0

    /** 当前不可变状态。 */
    fun state(): SheetDeadbandModel = model

    /** 投递一个事件；eventTotal 先记，路径分类计数在内部累加。 */
    fun dispatch(event: SheetDeadbandEvent) {
        stats.eventTotal++
        when (event) {
            is SheetDeadbandEvent.Push -> onPush(event.value)
            SheetDeadbandEvent.Reset -> onReset()
        }
    }

    private fun onPush(raw: Int) {
        val value = raw.coerceIn(SHEETS_MIN, SHEETS_MAX)
        val clamped = value != raw
        val delta = if (prev == null) 0 else value - prev!!
        val out = deadbandResidual(delta)
        val score = clampScore(SCORE_BASE + out * SCORE_PER_UNIT)
        if (clamped) {
            stats.sheetsClampCount++
        }
        when {
            prev == null -> stats.successCount++
            delta == 0 -> stats.idempotentCount++
            out == 0 -> stats.deadbandEatCount++
            else -> stats.successCount++
        }
        prev = value
        model = SheetDeadbandModel(value, delta, out, score)
    }

    private fun onReset() {
        val wasEmpty = prev == null && model.sheets == 0
        prev = null
        model = SheetDeadbandModel()
        if (wasEmpty) {
            stats.idempotentCount++
        } else {
            stats.successCount++
        }
    }

    private fun deadbandResidual(delta: Int): Int = when {
        delta > DEADBAND -> delta - DEADBAND
        delta < -DEADBAND -> delta + DEADBAND
        else -> 0
    }

    private fun clampScore(raw: Int): Int = raw.coerceIn(SCORE_MIN, SCORE_MAX)

    companion object {
        /** 空基线宿主。 */
        val Empty = SheetDeadbandHost()
    }
}
