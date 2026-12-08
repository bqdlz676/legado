package io.legado.app.core.host.inkpalegreen6

import kotlin.math.floor

// 粉痕/洗染域界与滞回阈值：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val CHALK_MIN: Int = 0
private const val CHALK_MAX: Int = 9
private const val WASH_MIN: Int = 0
private const val WASH_MAX: Int = 2
private const val MATTE_ON: Int = 13
private const val MATTE_OFF: Int = 10
private const val RICH_ON: Int = 10
private const val RICH_OFF: Int = 7

/**
 * 粉痕洗染滞回宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 机制为滞回开关：每个 flag 记忆上一状态。当前为真且命中回落条件才转假；
 * 当前为假且命中置真条件才转真；落在两条阈值之间则保持原状态不变。
 * 越界入参钳制到域内并分别累加 chalkClampCount / washClampCount，不抛异常。
 */
class ChalkWashHysteresisHost {

    private var model: ChalkWashHysteresisModel = ChalkWashHysteresisModel()
    private val stats: ChalkWashHysteresisStats = ChalkWashHysteresisStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "chalkMilli" to model.chalk,
        "washMilli" to model.wash,
        "matteFlag" to if (model.matte) 1 else 0,
        "richFlag" to if (model.rich) 1 else 0,
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "chalkClampCount" to stats.chalkClampCount,
        "washClampCount" to stats.washClampCount,
        "matteCount" to stats.matteCount,
        "richCount" to stats.richCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合粉痕洗染分：粉痕 5000、洗染 3000，两个滞回 flag 各 1000。 */
    fun score(): Double =
        5000.0 * (model.chalk / 9.0) + 3000.0 * (model.wash / 2.0) +
            1000.0 * (if (model.matte) 1.0 else 0.0) +
            1000.0 * (if (model.rich) 1.0 else 0.0)

    /** 当前不可变状态。 */
    fun state(): ChalkWashHysteresisModel = model

    /** 投递一组粉痕/洗染读数；先钳制域内，再按滞回规则迁移两个 flag。 */
    fun push(chalk: Int, wash: Int) {
        stats.eventTotal++
        val newChalk = chalk.coerceIn(CHALK_MIN, CHALK_MAX)
        val newWash = wash.coerceIn(WASH_MIN, WASH_MAX)
        if (newChalk != chalk) {
            stats.chalkClampCount++
        }
        if (newWash != wash) {
            stats.washClampCount++
        }
        val matte = nextFlag(
            current = model.matte,
            onHit = 2 * newChalk >= MATTE_ON,
            offHit = 2 * newChalk < MATTE_OFF,
        )
        val richProduct = 2 * newChalk * newWash
        val rich = nextFlag(
            current = model.rich,
            onHit = richProduct >= RICH_ON,
            offHit = richProduct < RICH_OFF,
        )
        commit(
            ChalkWashHysteresisModel(newChalk, newWash, matte, rich),
            clamped = newChalk != chalk || newWash != wash,
        )
    }

    /** 回到全零初始态：两个 flag 一并清零，全部计数归零。 */
    fun reset() {
        model = ChalkWashHysteresisModel()
        stats.eventTotal = 0
        stats.chalkClampCount = 0
        stats.washClampCount = 0
        stats.matteCount = 0
        stats.richCount = 0
        stats.idempotentCount = 0
        stats.successCount = 0
    }

    private fun commit(next: ChalkWashHysteresisModel, clamped: Boolean) {
        val unchanged = next == model && !clamped
        if (unchanged) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (next.matte) {
            stats.matteCount++
        }
        if (next.rich) {
            stats.richCount++
        }
        model = next
    }

    private fun nextFlag(current: Boolean, onHit: Boolean, offHit: Boolean): Boolean =
        when {
            current && offHit -> false
            !current && onHit -> true
            else -> current
        }

    private fun scoreMilli(): Int = floor(score() + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = ChalkWashHysteresisHost()
    }
}
