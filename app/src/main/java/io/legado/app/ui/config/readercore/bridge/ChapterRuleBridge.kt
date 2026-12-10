package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.chapterrule.ChapterRuleState
import io.legado.app.core.host.chapterrule.ChapterRuleStyle
import io.legado.app.core.host.chapterrule.ChapterruleEvent
import io.legado.app.core.host.chapterrule.ChapterruleHost
import io.legado.app.core.host.chapterrule.ChapterruleStats
import io.legado.app.core.host.chapterrule.RuleRole
import io.legado.app.core.host.chapterrule.RuleStage

/**
 * 章节分隔线 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把样式序列 / 层级选中翻译成 core [ChapterruleHost] 事件；层级钳制、高层级强制虚线、
 * 同层去重规则收口在 core，本桥只回读样式序列与当前层级。
 */
class ChapterRuleBridge(
    private val host: ChapterruleHost = ChapterruleHost(),
) {

    /** 载入归一后的样式序列；level / weight 钳制与去重由 core 收口。 */
    fun dataReady(styles: List<ChapterRuleStyle>): ChapterRuleState =
        host.dispatch(ChapterruleEvent.DataReady(styles))

    /** 选中层级；无样式时被拒，越界钳到 [1,4]。 */
    fun setLevel(level: Int): ChapterRuleState = host.dispatch(ChapterruleEvent.SetLevel(level))

    /** 清空样式序列。 */
    fun reset(): ChapterRuleState = host.dispatch(ChapterruleEvent.Reset)

    /** 当前分隔线快照只读视图。 */
    fun state(): ChapterRuleState = host.state

    /** 当前层级命中的样式；无匹配为 null。 */
    fun activeStyle(): ChapterRuleStyle? = host.activeStyle

    /** 宿主显式状态枚举。 */
    fun stage(): RuleStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): RuleRole = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): ChapterruleStats = host.stats
}
