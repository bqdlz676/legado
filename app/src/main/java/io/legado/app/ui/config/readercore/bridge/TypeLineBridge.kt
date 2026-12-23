package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.typeline2.Typeline2Event
import io.legado.app.core.host.typeline2.Typeline2Host
import io.legado.app.core.host.typeline2.Typeline2HostState
import io.legado.app.core.host.typeline2.Typeline2Mark
import io.legado.app.core.host.typeline2.Typeline2Result
import io.legado.app.core.host.typeline2.Typeline2Stats
import io.legado.app.core.host.typeline2.Typeline2State
import kotlin.math.roundToInt

/**
 * 字号 × 行距分行 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把 app 字号（sp）、行距倍率（浮点）、视口高（px）翻译成 core [Typeline2Host]
 * 分行事件；行高、段间距、每页行数与四态迁移收口在 core，本桥不抄第二份。
 *
 * 口径适配（桥层裁决，不改 core、不改 app 既有断言）：
 * - 单位：app 字号为 sp、行距倍率为浮点；core 为 px 字号、千分比整数倍率。
 *   桥层 [evaluate] 接收 sp 与密度，先 `fontPx = round(fontSp * density)`；
 *   `ratioPerMille = round(lineHeightMultiplier * 1000)`，再夹到 core 合法区间 [800, 2000]。
 * - 行高 = 字号 × 倍率 / 1000（整除截断）；段间距 = 行高 / 3；每页行数 = 视口高 / 行高，
 *   全部整数算术收口在 core，桥层不重复实现。
 * - app 行距倍率下限 1f；core 贴边降级区 ≤900 / ≥1801 由 core 判 Degraded，桥层不改判定。
 */
class TypeLineBridge(
    private val host: Typeline2Host = Typeline2Host(),
) {

    /** 浮点倍率 → core 千分比整数，夹到 core 合法区间。 */
    fun ratioPerMille(lineHeightMultiplier: Float): Int =
        (lineHeightMultiplier.coerceIn(0.8f, 2.0f) * 1000f).roundToInt().coerceIn(800, 2000)

    /**
     * 发起一次分行评估。
     *
     * @param fontSp 正文基准字号（sp）。
     * @param lineHeightMultiplier 行距倍率（浮点，≥1 为 app 现值口径）。
     * @param viewportHeightPx 视口高 px。
     * @param density 屏幕密度（sp→px 换算）。
     * @param nowMs 事件时间戳。
     */
    fun evaluate(
        fontSp: Float,
        lineHeightMultiplier: Float,
        viewportHeightPx: Int,
        density: Float,
        nowMs: Long = 0L,
    ): Typeline2State {
        val fontPx = (fontSp.coerceAtLeast(0f) * density).roundToInt()
        return host.dispatch(
            Typeline2Event.Evaluate(
                fontPx = fontPx,
                ratioPerMille = ratioPerMille(lineHeightMultiplier),
                viewportHeightPx = viewportHeightPx,
                nowMs = nowMs,
            ),
        )
    }

    /** 复位到初始快照；累计统计不清零。 */
    fun reset(): Typeline2State = host.dispatch(Typeline2Event.Reset)

    /** 最近一次分行结论；未评估时为全零占位。 */
    fun latest(): Typeline2Result = host.state.latest

    /** 当前分行快照（最近结论 + 历史）。 */
    fun state(): Typeline2State = host.state

    /** 宿主显式状态枚举。 */
    fun hostState(): Typeline2HostState = host.hostState

    /** 最近一次处置标记。 */
    fun lastMark(): Typeline2Mark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): Typeline2Stats = host.stats
}
