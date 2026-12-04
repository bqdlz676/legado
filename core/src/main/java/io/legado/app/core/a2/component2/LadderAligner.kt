package io.legado.app.core.a2.component2

import kotlin.math.abs

/**
 * 阶梯对齐回执：对齐后档位值、是否被边界夹回、是否落在有效阶梯内。
 *
 * 为什么夹回与对齐分开标记：对齐到最近档是正常换算，越过阶梯两端被夹到端点是边界
 * 处置；两类痕迹分开，上层才能区分「档位换算」与「输入超界」。
 */
data class LadderSnapResult(
    val snapped: Int,
    val clamped: Boolean,
    val aligned: Boolean,
)

/**
 * 阶梯对齐支路：把原始数值吸附到最近档位，越出阶梯两端时夹到端点档。
 *
 * 为什么对齐独立成支路：尺寸/间距/圆角三处都要过同一套阶梯规则，内核负责角色推导，
 * 对齐器只做纯数值吸附，规则改一处即可三路复用。
 */
class LadderAligner(steps: List<Int>) {

    /** 阶梯配置是否失效：空阶梯、含非正数或重复档。 */
    val invalid: Boolean = steps.isEmpty() || steps.any { it <= 0 } || steps.distinct().size != steps.size

    private val effSteps: List<Int> = if (invalid) DEFAULT_STEPS else steps.distinct().sorted()

    private var aligned: Long = 0L
    private var clamped: Long = 0L
    private var invalidRuns: Long = 0L

    /**
     * 把原始值吸附到最近阶梯：低于首档夹回首档，高于末档夹回末档，中间取最近档。
     *
     * 为什么平票取较低档：两档等距时偏小一侧更稳妥，避免组件尺寸被阶梯悄悄放大。
     */
    fun align(raw: Int): LadderSnapResult {
        if (invalid) {
            invalidRuns++
            return LadderSnapResult(snapped = effSteps.first(), clamped = false, aligned = false)
        }

        val minStep = effSteps.first()
        val maxStep = effSteps.last()

        if (raw <= minStep) {
            clamped++
            return LadderSnapResult(snapped = minStep, clamped = true, aligned = false)
        }
        if (raw >= maxStep) {
            clamped++
            return LadderSnapResult(snapped = maxStep, clamped = true, aligned = false)
        }

        var best = minStep
        var bestDistance = abs(raw - best)
        for (step in effSteps) {
            val distance = abs(raw - step)
            if (distance < bestDistance) {
                best = step
                bestDistance = distance
            }
        }
        aligned++
        return LadderSnapResult(snapped = best, clamped = false, aligned = true)
    }

    /** 取对齐侧计数只读快照；角色推导与兜底计数归内核支路，此处归零。 */
    fun snapshot(): ComponentStats = ComponentStats(
        derived = 0L,
        assumed = 0L,
        clamped = clamped,
        invalid = invalidRuns,
        totalRadius = 0,
    )

    companion object {
        /** 配置失效回落默认阶梯：8 dp 间隔。 */
        val DEFAULT_STEPS: List<Int> = listOf(16, 24, 32, 40, 48)
    }
}
