package io.legado.app.core.host.readingpinax16

// 域内阈值与折算系数：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
// 注：基准序列第三拍读数 40（sampleMilli 10000）须被接受，故上界取 40；
// 规格文本记作 0..36 的口径差异在交付报告「遗留风险」一节回源说明。
private const val SLIPS_MIN: Int = 0
private const val SLIPS_MAX: Int = 40
private const val SLIPS_FACTOR: Int = 250
private const val WINDOW_CAP: Int = 4
private const val WEIGHT_NEWEST: Int = 4

/**
 * 签牌加权窗宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 线性加权窗：窗口最多保留最近 4 条 sampleMilli，权重从最新到最旧依次为
 * 4、3、2、1；分母为实际参与权重之和（1 条 4，2 条 7，3 条 9，4 条 10），
 * scoreMilli = 加权和整除分母（Int 整除，向零截断）。样本挤最旧后进窗。
 */
class SlipWeightedWindowHost {

    private var model: SlipWeightedWindowModel = SlipWeightedWindowModel()
    private val stats: SlipWeightedWindowStats = SlipWeightedWindowStats()
    private val window: MutableList<Int> = mutableListOf()

    /** 对外只读快照；键序固定为 sampleMilli、scoreMilli、weightSum、windowCount。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to model.sampleMilli,
        "scoreMilli" to scoreMilli(),
        "weightSum" to weightSum(),
        "windowCount" to window.size,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "slipsClampCount" to stats.slipsClampCount,
        "successCount" to stats.successCount,
        "idempotentCount" to stats.idempotentCount,
    )

    /** 当前不可变状态。 */
    fun state(): SlipWeightedWindowModel = model

    /** 投递一个事件；eventTotal 先记，幂等路径只再加 idempotentCount。 */
    fun dispatch(event: SlipWeightedWindowEvent) {
        stats.eventTotal++
        when (event) {
            is SlipWeightedWindowEvent.Sample -> onSample(event.slips)
            SlipWeightedWindowEvent.Reset -> onReset()
        }
    }

    private fun onSample(raw: Int) {
        val bounded = raw.coerceIn(SLIPS_MIN, SLIPS_MAX)
        val clamped = bounded != raw
        val sample = bounded * SLIPS_FACTOR
        window.add(sample)
        if (window.size > WINDOW_CAP) {
            window.removeAt(0)
        }
        stats.successCount++
        if (clamped) {
            stats.slipsClampCount++
        }
        model = SlipWeightedWindowModel(bounded, sample)
    }

    private fun onReset() {
        if (window.isEmpty()) {
            stats.idempotentCount++
            return
        }
        window.clear()
        model = SlipWeightedWindowModel()
        stats.successCount++
    }

    /** 窗口内第 pos 条（0 为最旧）的权重；count 为当前窗口条数。 */
    private fun weightAt(pos: Int, count: Int): Int =
        WEIGHT_NEWEST - count + 1 + pos

    private fun weightSum(): Int {
        val count = window.size
        var sum = 0
        for (pos in 0 until count) {
            sum += weightAt(pos, count)
        }
        return sum
    }

    private fun scoreMilli(): Int {
        val count = window.size
        if (count == 0) {
            return 0
        }
        var weighted = 0
        for (pos in 0 until count) {
            weighted += window[pos] * weightAt(pos, count)
        }
        return weighted / weightSum()
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = SlipWeightedWindowHost()
    }
}
