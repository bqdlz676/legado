package io.legado.app.core.host.ruleblank

/**
 * 竖栏压印·空态判定主机。
 *
 * 覆盖三类空态：栏距为零、线宽非法（为负）、版心为零；每类给出文案键与整数建议值。
 *
 * 判定优先级（先命中先返回，避免多态互相覆盖）：
 * 1. 几何合法性：栏距或版心宽为负 → Failed；
 * 2. 栏距为零 → 建议默认栏距；
 * 3. 线宽为负 → 建议默认线宽；
 * 4. 版心宽为零 → 建议最小版心宽；
 * 5. 其余输入齐备 → Ready，文案键 none，建议值 0。
 *
 * 纯 JVM：整数比较，Long 中间量，无平台依赖、无协程、不读时钟。
 */
class RuleBlankHost {

    /** 默认建议栏距（像素），栏距为零时给出。 */
    private val defaultGutter = 40L

    /** 默认建议线宽（像素），线宽非法时给出。 */
    private val defaultLineWidth = 8L

    /** 建议最小版心宽（像素），版心为零时给出。 */
    private val minPageWidth = 300L

    /** 依据模型输入判定空态，返回四态之一。 */
    fun resolve(model: RuleBlankModel): RuleBlankState {
        val gutter = model.gutter
        val line = model.lineWidth
        val width = model.pageWidth

        if (gutter < 0L) {
            return RuleBlankState.Failed("栏距不能为负：gutter=$gutter")
        }
        if (width < 0L) {
            return RuleBlankState.Failed("版心宽不能为负：pageWidth=$width")
        }

        if (gutter == 0L) {
            val stats = RuleBlankStats(
                copyKey = "rule.blank.gutter.zero",
                suggestedValue = defaultGutter
            )
            return RuleBlankState.Empty(stats, "栏距为零，建议恢复默认栏距 $defaultGutter")
        }

        if (line < 0L) {
            val stats = RuleBlankStats(
                copyKey = "rule.blank.line.illegal",
                suggestedValue = defaultLineWidth
            )
            return RuleBlankState.Empty(
                stats,
                "线宽非法：lineWidth=$line，建议默认线宽 $defaultLineWidth"
            )
        }

        if (width == 0L) {
            val stats = RuleBlankStats(
                copyKey = "rule.blank.page.zero",
                suggestedValue = minPageWidth
            )
            return RuleBlankState.Empty(stats, "版心宽为零，建议最小版心宽 $minPageWidth")
        }

        val stats = RuleBlankStats(
            copyKey = "rule.blank.none",
            suggestedValue = 0L
        )
        return RuleBlankState.Ready(stats)
    }
}
