package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.fontrule.FontruleEvent
import io.legado.app.core.host.fontrule.FontruleHost
import io.legado.app.core.host.fontrule.FontruleMark
import io.legado.app.core.host.fontrule.FontruleStage
import io.legado.app.core.host.fontrule.FontruleState
import io.legado.app.core.host.fontrule.FontruleStats

/**
 * 字号行距规则 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把字号 / 行距设定与推荐请求翻译成 core [FontruleHost] 事件；
 * 推荐行距按字号反推并收在上下限，规则收口在 core，本桥只回读规则快照。
 */
class FontRuleBridge(
    private val host: FontruleHost = FontruleHost(),
) {

    /** 直设字号与行距倍数；越界由 core 兜底回退。 */
    fun setRule(sizeX10: Int, ratioX100: Int): FontruleState =
        host.dispatch(FontruleEvent.SetRule(sizeX10 = sizeX10, ratioX100 = ratioX100))

    /** 按字号请求推荐行距倍数。 */
    fun recommend(sizeX10: Int): FontruleState =
        host.dispatch(FontruleEvent.Recommend(sizeX10))

    /** 复位到初始快照。 */
    fun reset(): FontruleState = host.dispatch(FontruleEvent.Reset)

    /** 当前规则快照只读视图。 */
    fun state(): FontruleState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): FontruleStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): FontruleMark = host.lastMark

    /** 最近一次可读提示码；无则 null。 */
    fun lastHint(): String? = host.lastHint

    /** 累计统计只读快照。 */
    fun stats(): FontruleStats = host.stats
}
