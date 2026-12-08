package io.legado.app.core.host.inkpalegreen16

import kotlin.math.round

// 域内边界与参考量：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val FIELD_MIN: Int = 0
private const val FIELD_MAX: Int = 9
private const val REF: Int = 5

/**
 * 淡青粉笔饱和曲线宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 得分按 Michaelis-Menten 式饱和曲线：scoreMilli = round(10000.0 * v / (v + ref))，
 * v 为钳到域内后的整数字段值；v = ref 正好 5000，v 越大越趋近 10000 但永远达不到，
 * v = 0 得 0。越界入参钳到域内并累加 clampCount，得分一律用钳后值计算。
 */
class ChalkSaturateCurveHost {

    private var model: ChalkSaturateCurveModel = ChalkSaturateCurveModel()
    private val stats: ChalkSaturateCurveStats = ChalkSaturateCurveStats()

    /** 对外只读快照；键序为 value、scoreMilli、pushCount、clampCount。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "value" to model.chalk,
        "scoreMilli" to scoreMilli(),
        "pushCount" to stats.pushCount,
        "clampCount" to stats.clampCount,
    )

    /** 当前不可变状态。 */
    fun state(): ChalkSaturateCurveModel = model

    /** 饱和曲线分（千分比口径，half-up 取整）。 */
    fun scoreMilli(): Int {
        val v = model.chalk.toDouble()
        val ref = REF.toDouble()
        return round(10000.0 * v / (v + ref)).toInt()
    }

    /** 投递一个事件；pushCount 先记，钳制路径只再加 clampCount。 */
    fun dispatch(event: ChalkSaturateCurveEvent) {
        when (event) {
            is ChalkSaturateCurveEvent.Push -> onPush(event.chalk)
            ChalkSaturateCurveEvent.Reset -> reset()
        }
    }

    /** 回到全零初始态：字段、pushCount、clampCount 一并清零。 */
    fun reset() {
        model = ChalkSaturateCurveModel()
        stats.pushCount = 0
        stats.clampCount = 0
    }

    private fun onPush(raw: Int) {
        val clamped = raw.coerceIn(FIELD_MIN, FIELD_MAX)
        if (clamped != raw) {
            stats.clampCount++
        }
        stats.pushCount++
        model = ChalkSaturateCurveModel(clamped)
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = ChalkSaturateCurveHost()
    }
}
