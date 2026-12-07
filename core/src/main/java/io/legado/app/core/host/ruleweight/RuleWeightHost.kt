package io.legado.app.core.host.ruleweight

/**
 * 竖栏压印·线压分量主机。
 *
 * 由线宽与压深近似立体感，按线宽是否超过栏距六分之一判定是否压断栏距，并给出建议线宽。
 *
 * 排版约定：
 * 1. 立体感 = 线宽 × 压深 / 20，整数整除，结果截断到 0..100。
 * 2. 压深档位超出 100 时降级，按满档 100 参与测算。
 * 3. 压断判定：线宽 × 6 > 栏距，即线宽严格大于栏距六分之一；避免直接除栏距。
 * 4. 压断时建议线宽 = 栏距 / 6 整除；未压断沿用原线宽。
 * 5. 纯 JVM：整数运算，Long 中间量，无平台依赖与协程，不读系统时钟。
 */
class RuleWeightHost {

    /** 压深满档上限。 */
    private val maxDepth = 100

    /** 立体感缩放分母。 */
    private val reliefDivisor = 20L

    /** 压断阈值分母：栏距的六分之一。 */
    private val brokenDivisor = 6L

    /** 依据模型输入测算线压分量，返回四态之一。 */
    fun resolve(model: RuleWeightModel): RuleWeightState {
        val line = model.lineWidth
        val depth = model.pressDepth
        val gutter = model.gutter

        if (line < 0L) {
            return RuleWeightState.Failed("线宽不能为负：lineWidth=$line")
        }
        if (depth < 0) {
            return RuleWeightState.Failed("压深不能为负：pressDepth=$depth")
        }
        if (gutter < 0L) {
            return RuleWeightState.Failed("栏距不能为负：gutter=$gutter")
        }

        if (line == 0L) {
            return RuleWeightState.Empty("线宽为零，无线可压：lineWidth=$line")
        }

        val degraded = depth > maxDepth
        val depthUsed = if (degraded) maxDepth else depth

        val reliefRaw = line * depthUsed.toLong() / reliefDivisor
        val relief = when {
            reliefRaw > maxDepth.toLong() -> maxDepth
            reliefRaw < 0L -> 0
            else -> reliefRaw.toInt()
        }

        val broken = line * brokenDivisor > gutter
        val suggested = if (broken) gutter / brokenDivisor else line

        val stats = RuleWeightStats(
            relief = relief,
            broken = broken,
            suggestedLineWidth = suggested,
            pressDepth = depthUsed,
            lineWidth = line
        )

        return if (degraded) {
            RuleWeightState.Degraded(stats, "压深档位 $depth 超出满档，按 $maxDepth 截断")
        } else {
            RuleWeightState.Ready(stats)
        }
    }
}
